package com.bukang.cash.app.charge;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.willReturn;
import static org.mockito.BDDMockito.willThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.sql.Timestamp;
import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import com.bukang.cash.app.charge.CashChargeReconcileUseCase;
import com.bukang.cash.domain.charge.ChargeStatus;
import com.bukang.cash.domain.charge.WalletCharge;
import com.bukang.cash.domain.exception.charge.PaymentLookupFailedException;
import com.bukang.cash.domain.member.CashMember;
import com.bukang.cash.domain.wallet.LedgerRefType;
import com.bukang.cash.domain.wallet.LedgerType;
import com.bukang.cash.domain.wallet.Wallet;
import com.bukang.cash.out.charge.WalletChargeRepository;
import com.bukang.cash.out.member.CashMemberRepository;
import com.bukang.cash.out.pg.FakePaymentClient;
import com.bukang.cash.out.pg.PaymentApprovalResult;
import com.bukang.cash.out.pg.PaymentClient;
import com.bukang.cash.out.pg.PaymentLookupResult;
import com.bukang.cash.out.wallet.WalletLedgerRepository;
import com.bukang.cash.out.wallet.WalletRepository;
import com.bukang.common.global.notify.SlackNotifier;

// FakePaymentClient(mode=fake)는 항상 성공해서 조회 분기를 확인할 수 없으므로, PaymentClient를 Mockito 목으로 바꾼다
@SpringBootTest
@ActiveProfiles("test")
class CashChargeReconcileUseCaseTest {
	private static final long CUSTOMER_ID = 3;
	// application-test.yaml의 cash.charge.reconcile.stale-in-progress-minutes와 맞춘다
	private static final long STALE_MINUTES = 5;

	@Autowired
	private CashChargeReconcileUseCase cashChargeReconcileUseCase;
	@Autowired
	private CashMemberRepository cashMemberRepository;
	@Autowired
	private WalletRepository walletRepository;
	@Autowired
	private WalletChargeRepository walletChargeRepository;
	@Autowired
	private WalletLedgerRepository walletLedgerRepository;
	@Autowired
	private TransactionTemplate transactionTemplate;
	@Autowired
	private JdbcTemplate jdbcTemplate;

	@MockitoBean
	private PaymentClient paymentClient;
	@MockitoBean
	private SlackNotifier slackNotifier;

	@AfterEach
	void tearDown() {
		walletChargeRepository.deleteAll();
		walletLedgerRepository.deleteAll();
		walletRepository.deleteAll();
		cashMemberRepository.deleteAll();
	}

	@Test
	@DisplayName("UNCERTAIN 건을 재조회해서 PG가 승인했다고 하면 COMPLETED로 맞추고 지갑에 반영한다")
	void uncertainChargeResolvedToCompletedWhenPgNowConfirms() {
		createCustomerWallet(0);
		createCharge("order_1", ChargeStatus.UNCERTAIN, null);
		given(paymentClient.lookupByOrderId("order_1"))
			.willReturn(PaymentLookupResult.completed(new PaymentApprovalResult(10_000, "toss_key_1", null)));

		cashChargeReconcileUseCase.reconcile(LocalDateTime.now());

		WalletCharge charge = walletChargeRepository.findByIdempotencyKey("order_1").orElseThrow();
		assertThat(charge.getStatus()).isEqualTo(ChargeStatus.COMPLETED);
		assertThat(charge.getPgPaymentKey()).isEqualTo("toss_key_1");
		assertBalance(CUSTOMER_ID, 10_000);
		assertThat(walletLedgerRepository.findAll()).hasSize(1);
	}

	@Test
	@DisplayName("재조회로 COMPLETED로 맞출 때 PG가 준 승인 시각을 충전 건에 남긴다 (재조회한 시각이 아니다)")
	void reconciledChargeKeepsApprovedAtFromPg() {
		createCustomerWallet(0);
		createCharge("order_1", ChargeStatus.UNCERTAIN, null);
		given(paymentClient.lookupByOrderId("order_1")).willReturn(PaymentLookupResult.completed(
			new PaymentApprovalResult(10_000, "toss_key_1", LocalDateTime.of(2026, 10, 15, 23, 59))));

		cashChargeReconcileUseCase.reconcile(LocalDateTime.now());

		WalletCharge charge = walletChargeRepository.findByIdempotencyKey("order_1").orElseThrow();
		assertThat(charge.getApprovedAt()).isEqualTo(LocalDateTime.of(2026, 10, 15, 23, 59));
	}

	@Test
	@DisplayName("UNCERTAIN 건을 재조회해서 PG가 승인 안 됐다고 확인되면 FAILED로 맞춘다")
	void uncertainChargeResolvedToFailedWhenPgConfirmsNotCompleted() {
		createCustomerWallet(0);
		createCharge("order_1", ChargeStatus.UNCERTAIN, null);
		given(paymentClient.lookupByOrderId("order_1")).willReturn(PaymentLookupResult.notCompleted());

		cashChargeReconcileUseCase.reconcile(LocalDateTime.now());

		WalletCharge charge = walletChargeRepository.findByIdempotencyKey("order_1").orElseThrow();
		assertThat(charge.getStatus()).isEqualTo(ChargeStatus.FAILED);
		assertBalance(CUSTOMER_ID, 0);
	}

	@Test
	@DisplayName("UNCERTAIN 건을 재조회했는데 PG가 아직 처리 중이면 FAILED로 단정하지 않고 다음 실행으로 미룬다")
	void uncertainChargeStaysUncertainWhenPgStillPending() {
		createCustomerWallet(0);
		createCharge("order_1", ChargeStatus.UNCERTAIN, null);
		given(paymentClient.lookupByOrderId("order_1")).willReturn(PaymentLookupResult.pending());

		cashChargeReconcileUseCase.reconcile(LocalDateTime.now());

		WalletCharge charge = walletChargeRepository.findByIdempotencyKey("order_1").orElseThrow();
		assertThat(charge.getStatus()).isEqualTo(ChargeStatus.UNCERTAIN);
		assertBalance(CUSTOMER_ID, 0);
	}

	@Test
	@DisplayName("UNCERTAIN 건을 재조회했는데 그마저 또 실패하면 상태를 바꾸지 않고 다음 실행으로 미룬다")
	void uncertainChargeStaysUncertainWhenPgLookupFailsAgain() {
		createCustomerWallet(0);
		createCharge("order_1", ChargeStatus.UNCERTAIN, null);
		willThrow(new PaymentLookupFailedException("조회 실패", new RuntimeException("timeout")))
			.given(paymentClient).lookupByOrderId("order_1");

		cashChargeReconcileUseCase.reconcile(LocalDateTime.now());

		WalletCharge charge = walletChargeRepository.findByIdempotencyKey("order_1").orElseThrow();
		assertThat(charge.getStatus()).isEqualTo(ChargeStatus.UNCERTAIN);
		assertBalance(CUSTOMER_ID, 0);
	}

	@Test
	@DisplayName("PG 조회가 3번 연달아 실패하면 PG가 내려간 것으로 보고 남은 건은 조회하지 않고 이번 실행을 멈춘다")
	void stopsRunAfterConsecutiveLookupFailures() {
		createCustomerWallet(0);
		for (int i = 1; i <= 5; i++) {
			createCharge("order_" + i, ChargeStatus.UNCERTAIN, null);
		}
		willThrow(new PaymentLookupFailedException("조회 실패", new RuntimeException("timeout")))
			.given(paymentClient).lookupByOrderId(anyString());

		cashChargeReconcileUseCase.reconcile(LocalDateTime.now());

		verify(paymentClient, times(3)).lookupByOrderId(anyString());
	}

	@Test
	@DisplayName("한 건을 처리하다 우리 서버 오류가 나도 다음 건으로 넘어가고, 그 오류는 PG 조회 실패로 세지 않는다")
	void unexpectedErrorSkipsOnlyThatCharge() {
		createCustomerWallet(0);
		LocalDateTime now = LocalDateTime.now();
		createCharge("order_1", ChargeStatus.UNCERTAIN, now.minusMinutes(4));
		createCharge("order_2", ChargeStatus.UNCERTAIN, now.minusMinutes(3));
		createCharge("order_3", ChargeStatus.UNCERTAIN, now.minusMinutes(2));
		createCharge("order_4", ChargeStatus.UNCERTAIN, now.minusMinutes(1));
		willThrow(new IllegalStateException("예상 못 한 오류")).given(paymentClient).lookupByOrderId(anyString());
		willReturn(PaymentLookupResult.completed(new PaymentApprovalResult(10_000, "toss_key_4", null)))
			.given(paymentClient).lookupByOrderId("order_4");

		cashChargeReconcileUseCase.reconcile(now);

		assertThat(walletChargeRepository.findByIdempotencyKey("order_1").orElseThrow().getStatus())
			.isEqualTo(ChargeStatus.UNCERTAIN);
		assertThat(walletChargeRepository.findByIdempotencyKey("order_4").orElseThrow().getStatus())
			.isEqualTo(ChargeStatus.COMPLETED);
		assertBalance(CUSTOMER_ID, 10_000);
	}

	@Test
	@DisplayName("PG가 처리 중이라고 답한 건은 조회 실패로 세지 않아, 실행을 멈추지 않고 다음 건까지 맞춘다")
	void pendingAnswersDoNotStopRun() {
		createCustomerWallet(0);
		LocalDateTime now = LocalDateTime.now();
		createCharge("order_1", ChargeStatus.UNCERTAIN, now.minusMinutes(4));
		createCharge("order_2", ChargeStatus.UNCERTAIN, now.minusMinutes(3));
		createCharge("order_3", ChargeStatus.UNCERTAIN, now.minusMinutes(2));
		createCharge("order_4", ChargeStatus.UNCERTAIN, now.minusMinutes(1));
		given(paymentClient.lookupByOrderId(anyString())).willReturn(PaymentLookupResult.pending());
		given(paymentClient.lookupByOrderId("order_4"))
			.willReturn(PaymentLookupResult.completed(new PaymentApprovalResult(10_000, "toss_key_4", null)));

		cashChargeReconcileUseCase.reconcile(now);

		assertThat(walletChargeRepository.findByIdempotencyKey("order_4").orElseThrow().getStatus())
			.isEqualTo(ChargeStatus.COMPLETED);
		assertBalance(CUSTOMER_ID, 10_000);
	}

	@Test
	@DisplayName("IN_PROGRESS로 멈춘 지 오래된 건은 대상에 넣어 재조회로 맞춘다")
	void staleInProgressChargeIsPickedUpAndResolved() {
		createCustomerWallet(0);
		createCharge("order_1", ChargeStatus.IN_PROGRESS, LocalDateTime.now().minusMinutes(STALE_MINUTES + 5));
		given(paymentClient.lookupByOrderId("order_1"))
			.willReturn(PaymentLookupResult.completed(new PaymentApprovalResult(10_000, "toss_key_1", null)));

		cashChargeReconcileUseCase.reconcile(LocalDateTime.now());

		WalletCharge charge = walletChargeRepository.findByIdempotencyKey("order_1").orElseThrow();
		assertThat(charge.getStatus()).isEqualTo(ChargeStatus.COMPLETED);
		assertBalance(CUSTOMER_ID, 10_000);
	}

	@Test
	@DisplayName("IN_PROGRESS로 멈춘 지 얼마 안 된 건(정상 처리 중일 수 있음)은 건드리지 않는다")
	void recentInProgressChargeIsNotTouched() {
		createCustomerWallet(0);
		createCharge("order_1", ChargeStatus.IN_PROGRESS, null);

		cashChargeReconcileUseCase.reconcile(LocalDateTime.now());

		WalletCharge charge = walletChargeRepository.findByIdempotencyKey("order_1").orElseThrow();
		assertThat(charge.getStatus()).isEqualTo(ChargeStatus.IN_PROGRESS);
		assertBalance(CUSTOMER_ID, 0);
		verify(paymentClient, never()).lookupByOrderId(anyString());
	}

	@Test
	@DisplayName("30분 넘게 결과를 모르는 충전은 슬랙으로 알린다")
	void alertsSlackWhenUnresolvedOverAlertMinutes() {
		createCustomerWallet(0);
		LocalDateTime now = LocalDateTime.now();
		createCharge("order_1", ChargeStatus.UNCERTAIN, now.minusMinutes(31));
		given(paymentClient.lookupByOrderId("order_1")).willReturn(PaymentLookupResult.pending());

		cashChargeReconcileUseCase.reconcile(now);

		verify(slackNotifier).sendAfterCommit(contains("order_1"));
	}

	@Test
	@DisplayName("알림이 간 충전은 다음 재확인에서 다시 알리지 않는다")
	void alertsOnlyOncePerCharge() {
		createCustomerWallet(0);
		LocalDateTime now = LocalDateTime.now();
		createCharge("order_1", ChargeStatus.UNCERTAIN, now.minusMinutes(31));
		given(paymentClient.lookupByOrderId("order_1")).willReturn(PaymentLookupResult.pending());

		cashChargeReconcileUseCase.reconcile(now);
		cashChargeReconcileUseCase.reconcile(now.plusMinutes(1));

		verify(slackNotifier, times(1)).sendAfterCommit(contains("order_1"));
	}

	@Test
	@DisplayName("결과를 모른 지 30분이 안 된 충전은 알리지 않는다 (토스 미정, 우리 서버 오류 모두)")
	void doesNotAlertBeforeAlertMinutes() {
		createCustomerWallet(0);
		LocalDateTime now = LocalDateTime.now();
		createCharge("order_1", ChargeStatus.UNCERTAIN, now.minusMinutes(29));
		createCharge("order_2", ChargeStatus.UNCERTAIN, now.minusMinutes(28));
		given(paymentClient.lookupByOrderId("order_1")).willReturn(PaymentLookupResult.pending());
		willThrow(new IllegalStateException("예상 못 한 오류")).given(paymentClient).lookupByOrderId("order_2");

		cashChargeReconcileUseCase.reconcile(now);

		verify(slackNotifier, never()).sendAfterCommit(anyString());
	}

	@Test
	@DisplayName("재확인하다 우리 서버 오류가 난 충전도 30분이 넘었으면 한 번 알린다")
	void alertsOnceWhenServerErrorPersistsOverAlertMinutes() {
		createCustomerWallet(0);
		LocalDateTime now = LocalDateTime.now();
		createCharge("order_1", ChargeStatus.UNCERTAIN, now.minusMinutes(31));
		willThrow(new IllegalStateException("예상 못 한 오류")).given(paymentClient).lookupByOrderId("order_1");

		cashChargeReconcileUseCase.reconcile(now);
		cashChargeReconcileUseCase.reconcile(now.plusMinutes(1));

		verify(slackNotifier, times(1)).sendAfterCommit(contains("order_1"));
	}

	@Test
	@DisplayName("알림이 갔던 충전이 재확인으로 정리되면 슬랙에 정리됐다고 한 번 더 알린다")
	void notifiesResolvedWhenAlertedChargeIsReconciled() {
		createCustomerWallet(0);
		LocalDateTime now = LocalDateTime.now();
		createCharge("order_1", ChargeStatus.UNCERTAIN, now.minusMinutes(31));
		given(paymentClient.lookupByOrderId("order_1")).willReturn(PaymentLookupResult.pending());
		cashChargeReconcileUseCase.reconcile(now);
		given(paymentClient.lookupByOrderId("order_1"))
			.willReturn(PaymentLookupResult.completed(new PaymentApprovalResult(10_000, "toss_key_1", null)));

		cashChargeReconcileUseCase.reconcile(now.plusMinutes(1));

		verify(slackNotifier).sendAfterCommit(argThat(text -> text.contains("[충전 정리됨]") && text.contains("order_1")));
		assertBalance(CUSTOMER_ID, 10_000);
	}

	@Test
	@DisplayName("알림이 가지 않았던 충전은 재확인으로 정리돼도 슬랙을 보내지 않는다")
	void doesNotNotifyResolvedWhenNotAlerted() {
		createCustomerWallet(0);
		createCharge("order_1", ChargeStatus.UNCERTAIN, null);
		given(paymentClient.lookupByOrderId("order_1")).willReturn(PaymentLookupResult.notCompleted());

		cashChargeReconcileUseCase.reconcile(LocalDateTime.now());

		verify(slackNotifier, never()).sendAfterCommit(anyString());
	}

	// modifyDateOverride가 있으면 저장 뒤 DB 칸을 직접 고쳐 @LastModifiedDate가 "방금"으로 되돌리지 못하게 한다
	private void createCharge(String orderId, ChargeStatus status, LocalDateTime modifyDateOverride) {
		transactionTemplate.executeWithoutResult(txStatus -> {
			Wallet wallet = walletRepository.findById(CUSTOMER_ID).orElseThrow();
			WalletCharge charge = walletChargeRepository.save(new WalletCharge(wallet, 10_000, "TOSS", orderId));
			ReflectionTestUtils.setField(charge, "status", status);
			walletChargeRepository.saveAndFlush(charge);
			if (modifyDateOverride != null) {
				jdbcTemplate.update(
					"UPDATE cash_wallet_charge SET modify_date = ? WHERE idempotency_key = ?",
					Timestamp.valueOf(modifyDateOverride), orderId);
			}
		});
	}

	private Wallet createCustomerWallet(long initialBalance) {
		return transactionTemplate.execute(status -> {
			LocalDateTime now = LocalDateTime.of(2026, 10, 15, 10, 0);
			CashMember member = cashMemberRepository.save(new CashMember(CUSTOMER_ID, now, now, "러너" + CUSTOMER_ID));
			Wallet wallet = walletRepository.save(new Wallet(member));
			if (initialBalance != 0) {
				walletLedgerRepository.save(wallet.credit(
					initialBalance, LedgerType.충전__PG결제_토스페이먼츠, LedgerRefType.WalletCharge, CUSTOMER_ID));
			}
			return wallet;
		});
	}

	private void assertBalance(long holderId, long expected) {
		assertThat(walletRepository.findById(holderId).orElseThrow().getBalance()).isEqualTo(expected);
	}
}
