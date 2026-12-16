package com.bukang.member.store.app;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bukang.member.out.MemberRepository;
import com.bukang.member.store.domain.BusinessStatusLookup;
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
	private final MemberRepository memberRepository;
	private final StoreSellerApplicationRepository applicationRepository;

	public StoreSellerApplication apply(long memberId, StoreSellerApplyRequestDto request, BusinessStatusLookup lookup,
		LocalDateTime now) {
		// 회원 줄을 잠가 같은 회원의 동시 신청 두 개가 모두 저장되지 않게 한다. 탈퇴한 회원이면 404
		memberRepository.getActiveForUpdate(memberId);
		requireNoActive(memberId);
		return applicationRepository.save(new StoreSellerApplication(
			memberId,
			request.getBusinessNumber(),
			request.getMailOrderNumber(),
			request.getBusinessName(),
			request.getRepresentativeName(),
			request.getBankCode(),
			request.getAccountNumber(),
			lookup,
			now
		));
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
