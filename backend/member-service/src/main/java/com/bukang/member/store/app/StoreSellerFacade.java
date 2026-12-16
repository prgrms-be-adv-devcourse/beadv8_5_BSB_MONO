package com.bukang.member.store.app;

import java.time.Clock;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.bukang.member.app.AdminVerifyUseCase;
import com.bukang.member.app.ClockTimes;
import com.bukang.member.domain.exception.MemberNotFoundException;
import com.bukang.member.out.MemberRepository;
import com.bukang.member.store.domain.BusinessStatus;
import com.bukang.member.store.domain.BusinessStatusLookup;
import com.bukang.member.store.domain.PayoutAccountStatus;
import com.bukang.member.store.domain.StoreSellerApplication;
import com.bukang.member.store.domain.StoreSellerApplicationStatus;
import com.bukang.member.store.domain.exception.StoreSellerApplicationNotFoundException;
import com.bukang.member.store.domain.exception.StoreSellerBusinessRecheckNotAllowedException;
import com.bukang.member.store.domain.exception.StoreSellerPayoutAccountChangeNotAllowedException;
import com.bukang.member.store.domain.exception.StoreSellerPayoutAccountRecheckNotAllowedException;
import com.bukang.member.store.dto.StoreSellerApplicationDto;
import com.bukang.member.store.dto.StoreSellerApplyRequestDto;
import com.bukang.member.store.dto.StoreSellerPayoutAccountChangeRequestDto;
import com.bukang.member.store.dto.StoreSellerStatusDto;
import com.bukang.member.store.out.StoreSellerApplicationRepository;
import com.bukang.member.store.out.business.BusinessStatusChecker;

import lombok.RequiredArgsConstructor;

/**
 * 스토어 입점 신청 (CRC-34 M01). 대회 판매자 신청(SellerFacade)과 따로 간다
 * 국세청 조회는 트랜잭션 밖에서 부르고, 저장만 StoreSellerApplyUseCase의 트랜잭션에서 한다 (계좌 확인과 같은 이유: 기다리는 동안 락을 쥐지 않음)
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class StoreSellerFacade {
	private final Clock clock;
	private final MemberRepository memberRepository;
	private final StoreSellerApplicationRepository applicationRepository;
	private final StoreSellerApplyUseCase applyUseCase;
	private final BusinessStatusChecker businessStatusChecker;
	private final AdminVerifyUseCase adminVerifyUseCase;
	private final StoreSellerReviewUseCase reviewUseCase;
	private final StoreSellerPayoutAccountChecker payoutAccountChecker;

	// 신청할 수 없는 회원은 국세청에 묻기 전에 막는다. 저장할 때 락을 잡고 한 번 더 확인한다
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	public StoreSellerApplicationDto apply(long memberId, StoreSellerApplyRequestDto request) {
		memberRepository.findActiveById(memberId).orElseThrow(MemberNotFoundException::new);
		applyUseCase.requireNoActive(memberId);
		// 은행 확인이 하루 횟수를 넘으면 429로 끝나므로 국세청보다 먼저 묻는다
		PayoutAccountStatus accountStatus = payoutAccountChecker.check(memberId, request.getBankCode(),
			request.getAccountNumber(), request.getBusinessNumber(), request.getBusinessName(),
			request.getRepresentativeName());
		BusinessStatusLookup lookup = businessStatusChecker.check(request.getBusinessNumber().replace("-", ""));
		return StoreSellerApplicationDto.from(
			applyUseCase.apply(memberId, request, lookup, accountStatus, ClockTimes.now(clock)));
	}

	// 은행에 닿지 못했거나 확인 전인 내 정산 계좌를 다시 확인한다 (CRC-36 M03). 남의 신청은 404다
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	public StoreSellerApplicationDto recheckPayoutAccount(long memberId, long applicationId) {
		memberRepository.findActiveById(memberId).orElseThrow(MemberNotFoundException::new);
		StoreSellerApplication application = applicationRepository.findByIdAndMemberId(applicationId, memberId)
			.orElseThrow(StoreSellerApplicationNotFoundException::new);
		if (!application.isPayoutAccountRecheckable()) {
			throw new StoreSellerPayoutAccountRecheckNotAllowedException();
		}
		String bankCode = application.getPayoutBankCode();
		String accountNumber = application.getPayoutAccountNumber();
		PayoutAccountStatus result = payoutAccountChecker.check(memberId, bankCode, accountNumber,
			application.getBusinessNumber(), application.getBusinessName(), application.getRepresentativeName());
		return StoreSellerApplicationDto.from(applyUseCase.recheckPayoutAccount(memberId, applicationId, bankCode,
			accountNumber, result, ClockTimes.now(clock)));
	}

	// 조회 실패로 남은 내 대기 신청을 다시 조회한다. 남의 신청은 없는 신청처럼 404다
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	public StoreSellerApplicationDto recheckBusiness(long memberId, long applicationId) {
		memberRepository.findActiveById(memberId).orElseThrow(MemberNotFoundException::new);
		StoreSellerApplication application = applicationRepository.findByIdAndMemberId(applicationId, memberId)
			.orElseThrow(StoreSellerApplicationNotFoundException::new);
		if (!application.isRecheckable()) {
			throw new StoreSellerBusinessRecheckNotAllowedException();
		}
		BusinessStatusLookup lookup = businessStatusChecker.check(application.businessNumberDigits());
		return StoreSellerApplicationDto.from(
			applyUseCase.recheck(memberId, applicationId, lookup, ClockTimes.now(clock)));
	}

	// 내 진행 중 신청의 정산 계좌를 바꾸고 예금주를 다시 확인한다 (CRC-101). 남의 신청은 404다
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	public StoreSellerApplicationDto changePayoutAccount(long memberId, long applicationId,
		StoreSellerPayoutAccountChangeRequestDto request) {
		memberRepository.findActiveById(memberId).orElseThrow(MemberNotFoundException::new);
		StoreSellerApplication application = applicationRepository.findByIdAndMemberId(applicationId, memberId)
			.orElseThrow(StoreSellerApplicationNotFoundException::new);
		if (!application.isOpen()) {
			throw new StoreSellerPayoutAccountChangeNotAllowedException();
		}
		PayoutAccountStatus result = payoutAccountChecker.check(memberId, request.bankCode(), request.accountNumber(),
			application.getBusinessNumber(), application.getBusinessName(), application.getRepresentativeName());
		return StoreSellerApplicationDto.from(applyUseCase.changePayoutAccount(memberId, applicationId,
			request.bankCode(), request.accountNumber(), result, ClockTimes.now(clock)));
	}

	public StoreSellerApplicationDto findMine(long memberId) {
		memberRepository.findActiveById(memberId).orElseThrow(MemberNotFoundException::new);
		return applicationRepository.findFirstByMemberIdOrderByIdDesc(memberId)
			.map(StoreSellerApplicationDto::from)
			.orElseThrow(StoreSellerApplicationNotFoundException::new);
	}

	// 관리자 승인 대상. 국세청 조회에 실패했거나 부적격인 신청은 나오지 않는다
	public List<StoreSellerApplicationDto> findReviewTargets(long adminId) {
		adminVerifyUseCase.verify(adminId);
		return applicationRepository.findAllByStatusAndBusinessStatusOrderByIdAsc(
				StoreSellerApplicationStatus.PENDING, BusinessStatus.NORMAL).stream()
			.map(StoreSellerApplicationDto::from)
			.toList();
	}

	// 관리자 확인과 승인·반려 저장의 트랜잭션을 나눠, 자기 신청 승인 시 1차 캐시로 탈퇴 재확인이 가려지지 않게 한다
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	public StoreSellerApplicationDto approve(long adminId, long applicationId) {
		adminVerifyUseCase.verify(adminId);
		return StoreSellerApplicationDto.from(reviewUseCase.approve(adminId, applicationId, ClockTimes.now(clock)));
	}

	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	public StoreSellerApplicationDto reject(long adminId, long applicationId, String reason) {
		adminVerifyUseCase.verify(adminId);
		return StoreSellerApplicationDto.from(
			reviewUseCase.reject(adminId, applicationId, reason, ClockTimes.now(clock)));
	}

	// 내부 호출용. 탈퇴했거나 없는 회원은 404다
	public StoreSellerStatusDto findSellerStatus(long memberId) {
		memberRepository.findActiveById(memberId).orElseThrow(MemberNotFoundException::new);
		return applicationRepository.findFirstByMemberIdOrderByIdDesc(memberId)
			.map(application -> StoreSellerStatusDto.of(memberId, application))
			.orElseGet(() -> StoreSellerStatusDto.none(memberId));
	}
}
