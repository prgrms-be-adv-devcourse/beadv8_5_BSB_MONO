package com.bukang.member.store.app;

import java.time.LocalDateTime;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bukang.common.shared.notification.NotificationKind;
import com.bukang.common.shared.notification.event.NotificationRequestedEvent;
import com.bukang.member.out.MemberRepository;
import com.bukang.member.store.domain.BusinessStatusLookup;
import com.bukang.member.store.domain.PayoutAccountStatus;
import com.bukang.member.store.domain.StoreSellerApplication;
import com.bukang.member.store.domain.StoreSellerApplicationStatus;
import com.bukang.member.store.domain.exception.StoreSellerAlreadyAppliedException;
import com.bukang.member.store.domain.exception.StoreSellerApplicationNotFoundException;
import com.bukang.member.store.dto.StoreSellerApplyRequestDto;
import com.bukang.member.store.out.StoreSellerApplicationRepository;

import lombok.RequiredArgsConstructor;

// 스토어 입점 신청과 사업자 재조회의 저장 (CRC-34 M01). 국세청 조회는 Facade가 트랜잭션 밖에서 끝내고 결과만 받는다
@Service
@Transactional
@RequiredArgsConstructor
public class StoreSellerApplyUseCase {
	// 알림을 누르면 가는 판매자 스토어 센터의 입점 신청 화면 (추천값(미확정), 프론트 경로가 정해지면 맞춘다)
	static final String STORE_APPLICATION_PATH = "/seller/store/application";

	private final MemberRepository memberRepository;
	private final StoreSellerApplicationRepository applicationRepository;
	private final ApplicationEventPublisher eventPublisher;

	public StoreSellerApplication apply(long memberId, StoreSellerApplyRequestDto request, BusinessStatusLookup lookup,
		PayoutAccountStatus payoutAccountStatus, LocalDateTime now) {
		// 회원 줄을 잠가 같은 회원의 동시 신청 두 개가 모두 저장되지 않게 한다. 탈퇴한 회원이면 404
		memberRepository.getActiveForUpdate(memberId);
		requireNoActive(memberId);
		StoreSellerApplication application = applicationRepository.save(new StoreSellerApplication(
			memberId,
			request.getBusinessNumber(),
			request.getMailOrderNumber(),
			request.getBusinessName(),
			request.getRepresentativeName(),
			request.getBankCode(),
			request.getAccountNumber(),
			lookup,
			payoutAccountStatus,
			now
		));
		notifyIfPayoutHeld(application);
		return application;
	}

	// 같은 신청을 동시에 다시 확인하면 뒤 요청은 바뀐 상태를 읽고 그대로 돌려준다(두 번째 결과는 버림)
	public StoreSellerApplication recheckPayoutAccount(long applicationId, PayoutAccountStatus result,
		LocalDateTime now) {
		StoreSellerApplication application = applicationRepository.findByIdForUpdate(applicationId)
			.orElseThrow(StoreSellerApplicationNotFoundException::new);
		if (application.isPayoutAccountRecheckable()) {
			application.recheckPayoutAccount(result, now);
			notifyIfPayoutHeld(application);
		}
		return application;
	}

	// 탈퇴와 같은 순서(회원 → 신청)로 잠그고 다시 본다. 은행에 묻는 사이 탈퇴했으면 404, 반려됐으면 409로 끝난다 (CRC-101)
	public StoreSellerApplication changePayoutAccount(long memberId, long applicationId, String bankCode,
		String accountNumber, PayoutAccountStatus result, LocalDateTime now) {
		memberRepository.getActiveForUpdate(memberId);
		StoreSellerApplication application = applicationRepository.findByIdForUpdate(applicationId)
			.orElseThrow(StoreSellerApplicationNotFoundException::new);
		application.changePayoutAccount(bankCode, accountNumber, result, now);
		notifyIfPayoutHeld(application);
		return application;
	}

	// 계좌가 불일치·조회 실패면 정산이 보류된다고 신청자에게 알린다. 커밋된 뒤에만 보낸다(NotificationKafkaSender)
	// 부적격으로 끝난 신청은 정산할 일이 없어 알리지 않는다
	private void notifyIfPayoutHeld(StoreSellerApplication application) {
		if (!application.isPayoutHeld() || application.getStatus() == StoreSellerApplicationStatus.INELIGIBLE) {
			return;
		}
		String body = application.getPayoutAccountStatus() == PayoutAccountStatus.MISMATCH
			? "정산 계좌의 예금주가 대표자나 상호와 달라 정산금 지급이 보류됩니다. 사업자 명의 계좌인지 확인해 주세요."
			: "은행에 정산 계좌를 확인하지 못해 정산금 지급이 보류됩니다. 입점 신청 화면에서 다시 확인해 주세요.";
		eventPublisher.publishEvent(NotificationRequestedEvent.of(application.getMemberId(),
			NotificationKind.PAYOUT_HELD, "스토어 정산 계좌 확인 필요", body, STORE_APPLICATION_PATH));
	}

	// 같은 신청을 동시에 재조회하면 뒤 요청은 이미 바뀐 상태를 읽고 그대로 돌려준다(두 번째 조회 결과는 버림)
	public StoreSellerApplication recheck(long applicationId, BusinessStatusLookup lookup, LocalDateTime now) {
		StoreSellerApplication application = applicationRepository.findByIdForUpdate(applicationId)
			.orElseThrow(StoreSellerApplicationNotFoundException::new);
		if (application.isRecheckable()) {
			application.recheckBusiness(lookup, now);
		}
		return application;
	}

	// Facade가 국세청에 묻기 전에도 부른다. 프록시를 거쳐야 하므로 public이다
	public void requireNoActive(long memberId) {
		if (applicationRepository.existsByMemberIdAndStatusIn(memberId, StoreSellerApplicationStatus.ACTIVE)) {
			throw new StoreSellerAlreadyAppliedException();
		}
	}
}
