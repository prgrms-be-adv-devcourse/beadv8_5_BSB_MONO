package com.bukang.member.store.app;

import java.time.LocalDateTime;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bukang.member.out.MemberRepository;
import com.bukang.member.store.domain.StoreSellerApplication;
import com.bukang.member.store.domain.exception.StoreSellerApplicationNotFoundException;
import com.bukang.member.store.out.StoreSellerApplicationRepository;

import lombok.RequiredArgsConstructor;

// 스토어 입점 신청 승인·반려 (CRC-35 M02)
@Service
@Transactional
@RequiredArgsConstructor
public class StoreSellerReviewUseCase {
	private final MemberRepository memberRepository;
	private final StoreSellerApplicationRepository applicationRepository;

	// 탈퇴와 같은 순서(회원 → 신청)로 잠근다. 탈퇴한 회원의 신청은 승인하지 않고 404로 답한다
	public StoreSellerApplication approve(long adminId, long applicationId, LocalDateTime now) {
		long memberId = applicationRepository.findMemberIdById(applicationId)
			.orElseThrow(StoreSellerApplicationNotFoundException::new);
		memberRepository.getActiveForUpdate(memberId);
		StoreSellerApplication application = findForUpdate(applicationId);
		application.approve(adminId, now);
		return application;
	}

	public StoreSellerApplication reject(long adminId, long applicationId, String reason, LocalDateTime now) {
		StoreSellerApplication application = findForUpdate(applicationId);
		application.reject(adminId, reason, now);
		return application;
	}

	// 줄을 잠그고 읽어 동시 심사·재조회·탈퇴 반려와 겹치면 뒤 요청이 바뀐 상태를 보고 409가 되게 한다
	private StoreSellerApplication findForUpdate(long applicationId) {
		return applicationRepository.findByIdForUpdate(applicationId)
			.orElseThrow(StoreSellerApplicationNotFoundException::new);
	}
}
