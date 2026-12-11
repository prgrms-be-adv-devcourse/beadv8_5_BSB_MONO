package com.bukang.cash.app.charge;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.bukang.cash.app.CashSupport;
import com.bukang.cash.config.ChargeReconcileProperties;
import com.bukang.cash.domain.charge.ChargeResolution;
import com.bukang.cash.domain.charge.ChargeStatus;
import com.bukang.cash.domain.charge.WalletCharge;
import com.bukang.cash.domain.exception.charge.ChargeNotAlertedException;
import com.bukang.cash.domain.exception.charge.ChargeNotFoundException;
import com.bukang.cash.domain.exception.charge.ChargePaymentKeyRequiredException;
import com.bukang.cash.domain.exception.charge.PaymentLookupFailedException;
import com.bukang.cash.domain.wallet.LedgerType;
import com.bukang.cash.domain.wallet.Wallet;
import com.bukang.cash.dto.charge.UnresolvedChargeDto;
import com.bukang.cash.dto.charge.UnresolvedChargeResolveResponseDto;
import com.bukang.cash.out.charge.WalletChargeRepository;
import com.bukang.cash.out.pg.PaymentApprovalResult;
import com.bukang.cash.out.pg.PaymentClient;
import com.bukang.cash.out.pg.PaymentLookupResult;
import com.bukang.cash.out.wallet.WalletLedgerRepository;
import com.bukang.common.global.notify.SlackNotifier;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 충전 승인 결과를 끝내 확인 못 한 건을 PG 재조회로 맞춘다
 * 대상: UNCERTAIN(재조회까지 실패했던 건), IN_PROGRESS로 너무 오래 멈춘 건(처리 중 서버가 죽는 등으로 끝맺지 못함)
 * CashChargeConfirmUseCase와 같은 이유로 건마다 짧은 트랜잭션을 쓴다 — PG 호출을 트랜잭션 밖에서 하기 위해서다
 * 아직 모르는 건(PG 처리 중, 조회 실패)은 FAILED로 단정하지 않고 다음 실행으로 미룬다.
 * 정책 4장 2차 2-1 "충전 결과를 모를 때": 30분 넘게 못 맞춘 건은 슬랙으로 한 번 알리고(알린 시각을 남김),
 * 알린 건이 나중에 정해지면 정리됐다고 한 번 더 알린다. 담당자는 관리자 API로 결론을 반영한다(resolveAlerted)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CashChargeReconcileUseCase {
	// 연달아 이만큼 조회에 실패하면 PG가 내려간 것으로 보고 이번 실행을 멈춘다. 남은 건마다 응답 제한까지 기다리지 않기 위해서다
	private static final int MAX_CONSECUTIVE_LOOKUP_FAILURES = 3;

	// 결과를 아직 모르는 충전 상태. 재확인 대상이고, 알림이 갔으면 사람이 정리할 수 있다
	private static final List<ChargeStatus> UNRESOLVED = List.of(ChargeStatus.IN_PROGRESS, ChargeStatus.UNCERTAIN);

	private final ChargeReconcileProperties chargeReconcileProperties;
	private final CashSupport cashSupport;
	private final WalletChargeRepository walletChargeRepository;
	private final WalletLedgerRepository walletLedgerRepository;
	private final PaymentClient paymentClient;
	private final TransactionTemplate transactionTemplate;
	private final NewAccountChargeReviewGuard newAccountChargeReviewGuard;
	private final SlackNotifier slackNotifier;

	public void reconcile(LocalDateTime now) {
		LocalDateTime staleBefore = now.minusMinutes(chargeReconcileProperties.staleInProgressMinutes());
		LocalDateTime alertBefore = now.minusMinutes(chargeReconcileProperties.alertAfterMinutes());

		List<ChargeTarget> targets = transactionTemplate.execute(status -> collectTargets(staleBefore));

		int consecutiveLookupFailures = 0;
		for (int i = 0; i < targets.size(); i++) {
			ChargeTarget target = targets.get(i);
			boolean pgAnswered;
			try {
				pgAnswered = reconcileOne(target, now, alertBefore);
			} catch (RuntimeException unexpected) {
				// 한 건의 우리 서버 오류로 뒤의 건이 막히지 않게 넘어간다. PG 무응답이 아니라 연달아 실패 횟수에는 세지 않는다.
				// 상태를 그대로 두므로 다음 실행에서 다시 본다
				log.error("충전 대사: 한 건을 처리하다 오류가 나 다음 실행으로 미룹니다. orderId={}", target.orderId(), unexpected);
				// 30분 안에 풀리지 않는 오류는 사람이 고쳐야 풀리므로 알린다
				alertOnServerError(target, now, alertBefore, unexpected);
				continue;
			}
			consecutiveLookupFailures = pgAnswered ? 0 : consecutiveLookupFailures + 1;
			if (consecutiveLookupFailures >= MAX_CONSECUTIVE_LOOKUP_FAILURES) {
				log.warn("충전 대사: PG 조회가 {}번 연달아 실패해 이번 실행을 멈춥니다. 남은 건={}",
					consecutiveLookupFailures, targets.size() - i - 1);
				return;
			}
		}
	}

	// 알림이 갔고 아직 결과를 모르는 충전. 먼저 알린 것부터
	public List<UnresolvedChargeDto> findAlertedUnresolved() {
		return transactionTemplate.execute(status -> walletChargeRepository
			.findByStatusInAndUnresolvedAlertedAtIsNotNullOrderByUnresolvedAlertedAtAsc(UNRESOLVED).stream()
			.map(charge -> new UnresolvedChargeDto(charge.getIdempotencyKey(), charge.getWallet().getId(),
				charge.getAmount(), charge.getStatus(), charge.getModifyDate(), charge.getUnresolvedAlertedAt()))
			.toList());
	}

	/**
	 * 담당자가 토스 관리 화면을 보고 내린 결론을 반영한다. 재확인처럼 지갑을 잠근 뒤 아직 알림이 간 미확정 충전인지 다시 본다.
	 * 승인됨이면 금액은 담당자가 넣지 않고 신청 금액을 쓴다(잘못 쳐서 예치금이 틀어지지 않게)
	 */
	public UnresolvedChargeResolveResponseDto resolveAlerted(
		String orderId, ChargeResolution resolution, String pgPaymentKey, LocalDateTime now
	) {
		if (resolution == ChargeResolution.COMPLETED && (pgPaymentKey == null || pgPaymentKey.isBlank())) {
			throw new ChargePaymentKeyRequiredException();
		}
		long customerId = transactionTemplate.execute(status -> walletChargeRepository.findByIdempotencyKey(orderId)
			.orElseThrow(() -> new ChargeNotFoundException(orderId)).getWallet().getId());
		return transactionTemplate.execute(status -> {
			Wallet customerWallet = cashSupport.lockWallet(customerId);
			WalletCharge charge = walletChargeRepository.findByIdempotencyKey(orderId).orElseThrow();
			if (!UNRESOLVED.contains(charge.getStatus()) || charge.getUnresolvedAlertedAt() == null) {
				throw new ChargeNotAlertedException("알림이 갔고 아직 결과를 모르는 충전만 정리할 수 있습니다. orderId=%s, status=%s"
					.formatted(orderId, charge.getStatus()));
			}
			if (resolution == ChargeResolution.COMPLETED) {
				charge.markCompleted(pgPaymentKey, now, null);
				walletLedgerRepository.save(customerWallet.credit(
					charge.getAmount(), LedgerType.충전__PG결제_토스페이먼츠, charge));
				newAccountChargeReviewGuard.checkAndFlag(charge, customerWallet.getHolder());
			} else {
				charge.markFailed();
			}
			// 사람이 내린 결론으로 돈이 움직여, 나중에 어떤 결론으로 정리했는지 확인할 수 있게 남긴다
			log.warn("충전 수동 정리: orderId={}, result={}, amount={}", orderId, resolution, charge.getAmount());
			slackNotifier.sendAfterCommit(UnresolvedChargeAlert.resolvedText(charge, "관리자"));
			return new UnresolvedChargeResolveResponseDto(orderId, charge.getStatus());
		});
	}

	// 오래된 건부터 본다. 중간에 멈춰도 같은 건이 계속 뒤로 밀리지 않게 하기 위해서다
	private List<ChargeTarget> collectTargets(LocalDateTime staleBefore) {
		List<WalletCharge> charges = new ArrayList<>(walletChargeRepository.findByStatus(ChargeStatus.UNCERTAIN));
		charges.addAll(walletChargeRepository.findByStatusAndModifyDateBefore(ChargeStatus.IN_PROGRESS, staleBefore));

		return charges.stream()
			.sorted(Comparator.comparing(WalletCharge::getModifyDate))
			.map(charge -> new ChargeTarget(charge.getId(), charge.getWallet().getId(), charge.getIdempotencyKey(),
				charge.getAmount(), charge.getStatus(), charge.getModifyDate()))
			.toList();
	}

	// PG가 답했으면 true (결과가 아직 정해지지 않았어도), 조회 자체가 실패했으면 false
	private boolean reconcileOne(ChargeTarget target, LocalDateTime now, LocalDateTime alertBefore) {
		PaymentLookupResult lookup;
		try {
			lookup = paymentClient.lookupByOrderId(target.orderId());
		} catch (PaymentLookupFailedException lookupFailure) {
			logUnresolved(target, now, alertBefore, "PG 재조회에 실패했습니다");
			return false;
		}
		switch (lookup.status()) {
			case COMPLETED -> transactionTemplate.executeWithoutResult(
				status -> recordCompletedLocked(target.customerId(), target.orderId(), lookup.approval()));
			case NOT_COMPLETED -> transactionTemplate.executeWithoutResult(
				status -> recordFailedLocked(target.customerId(), target.orderId()));
			case PENDING -> logUnresolved(target, now, alertBefore, "PG에서 아직 승인 결과가 정해지지 않았습니다");
		}
		return true;
	}

	private void logUnresolved(ChargeTarget target, LocalDateTime now, LocalDateTime alertBefore, String reason) {
		if (target.since().isBefore(alertBefore)) {
			alertOnce(target, now, reason);
			return;
		}
		log.warn("충전 대사: {}. 다음 실행으로 미룹니다. orderId={}", reason, target.orderId());
	}

	private void alertOnServerError(
		ChargeTarget target, LocalDateTime now, LocalDateTime alertBefore, RuntimeException unexpected
	) {
		if (!target.since().isBefore(alertBefore)) {
			return;
		}
		try {
			alertOnce(target, now, "처리하다 우리 서버 오류가 났습니다(" + unexpected.getClass().getSimpleName() + ")");
		} catch (RuntimeException again) {
			log.error("충전 대사: 알린 시각을 적지 못해 다음 실행에서 다시 봅니다. orderId={}", target.orderId(), again);
		}
	}

	// 처음 넘을 때만 error 로그와 슬랙으로 알리고, 그 뒤 회차는 warn 로그만 남긴다
	private void alertOnce(ChargeTarget target, LocalDateTime now, String reason) {
		transactionTemplate.executeWithoutResult(status -> {
			if (walletChargeRepository.markUnresolvedAlerted(target.chargeId(), now) == 0) {
				log.warn("충전 대사: 이미 알린 충전의 결과를 아직 모릅니다. 사유={}, orderId={}", reason, target.orderId());
				return;
			}
			log.error("충전 대사: {}분 넘게 결과를 확인하지 못했습니다. 수동 확인 필요. 사유={}, orderId={}",
				chargeReconcileProperties.alertAfterMinutes(), reason, target.orderId());
			slackNotifier.sendAfterCommit(UnresolvedChargeAlert.text(chargeReconcileProperties.alertAfterMinutes(),
				target.orderId(), target.amount(), target.customerId(), target.status(), target.since(), reason));
		});
	}

	private void recordCompletedLocked(long customerId, String orderId, PaymentApprovalResult result) {
		Wallet customerWallet = cashSupport.lockWallet(customerId);
		WalletCharge existing = walletChargeRepository.findByIdempotencyKey(orderId).orElse(null);
		if (existing == null || existing.getStatus() == ChargeStatus.COMPLETED) {
			return;
		}
		existing.markCompleted(result.pgPaymentKey(), LocalDateTime.now(), result.approvedAt());
		walletLedgerRepository.save(customerWallet.credit(
			result.approvedAmount(), LedgerType.충전__PG결제_토스페이먼츠, existing));
		newAccountChargeReviewGuard.checkAndFlag(existing, customerWallet.getHolder());
		log.info("충전 대사: 확인 못 했던 충전을 완료로 맞췄습니다. orderId={}", orderId);
		notifyResolvedIfAlerted(existing);
	}

	private void recordFailedLocked(long customerId, String orderId) {
		// 잔액은 안 바꾸지만, 같은 건을 CashChargeConfirmUseCase(확인 요청·대기)와 동시에 건드리지 않도록 지갑을 잠근다
		cashSupport.lockWallet(customerId);
		WalletCharge existing = walletChargeRepository.findByIdempotencyKey(orderId).orElse(null);
		boolean stillOpen = existing != null
			&& (existing.getStatus() == ChargeStatus.IN_PROGRESS || existing.getStatus() == ChargeStatus.UNCERTAIN);
		if (!stillOpen) {
			return;
		}
		existing.markFailed();
		log.info("충전 대사: 확인 못 했던 충전을 실패로 맞췄습니다. orderId={}", orderId);
		notifyResolvedIfAlerted(existing);
	}

	private void notifyResolvedIfAlerted(WalletCharge charge) {
		if (charge.getUnresolvedAlertedAt() != null) {
			slackNotifier.sendAfterCommit(UnresolvedChargeAlert.resolvedText(charge, "재확인"));
		}
	}

	// since: UNCERTAIN·IN_PROGRESS가 된 시각. 배치는 결과를 못 맞추면 행을 고치지 않으므로 그대로 유지된다
	private record ChargeTarget(
		long chargeId, long customerId, String orderId, long amount, ChargeStatus status, LocalDateTime since
	) {
	}
}
