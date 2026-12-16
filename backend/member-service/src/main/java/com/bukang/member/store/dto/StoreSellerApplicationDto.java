package com.bukang.member.store.dto;

import java.time.LocalDateTime;

import com.bukang.member.store.domain.BusinessStatus;
import com.bukang.member.store.domain.PayoutAccountStatus;
import com.bukang.member.store.domain.StoreSellerApplication;
import com.bukang.member.store.domain.StoreSellerApplicationStatus;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 스토어 입점 신청 (CRC-34 M01). 신청자 본인과 관리자만 보는 응답이라 반려 사유를 담는다
 * 계좌번호는 끝 4자리만 담는다
 */
@Schema(description = "스토어 입점 신청")
public record StoreSellerApplicationDto(
	@Schema(description = "신청 ID", example = "1")
	long id,
	@Schema(description = "신청한 회원 ID", example = "7")
	long memberId,
	@Schema(description = "심사 상태 (PENDING 심사 대기, APPROVED 승인, REJECTED 반려, INELIGIBLE 사업자 부적격으로 종료)",
		example = "PENDING")
	StoreSellerApplicationStatus status,
	@Schema(description = "국세청 사업자 상태 (NORMAL 정상, NOT_FOUND 미존재, SUSPENDED 휴업, CLOSED 폐업, "
		+ "LOOKUP_FAILED 조회 실패)", example = "NORMAL")
	BusinessStatus businessStatus,
	@Schema(description = "조회 실패 코드 (TIMEOUT, UNAVAILABLE, UNEXPECTED_RESPONSE). 조회에 성공하면 null",
		example = "TIMEOUT")
	String businessLookupFailure,
	@Schema(description = "조회 실패로 남아 다시 조회할 수 있으면 true", example = "false")
	boolean businessRecheckable,
	@Schema(description = "사업자 상태를 마지막으로 조회한 시각")
	LocalDateTime businessCheckedAt,
	@Schema(description = "사업자등록번호", example = "123-45-67890")
	String businessNumber,
	@Schema(description = "통신판매업 신고번호", example = "2026-서울강남-01234")
	String mailOrderNumber,
	@Schema(description = "상호", example = "크루런 스포츠")
	String businessName,
	@Schema(description = "대표자", example = "김러너")
	String representativeName,
	@Schema(description = "정산 계좌 은행 표준 코드", example = "004")
	String bankCode,
	@Schema(description = "정산 계좌번호 끝 4자리", example = "0678")
	String accountNumberLast4,
	@Schema(description = "정산 계좌 확인 상태 (UNVERIFIED 확인 전, VERIFIED 확인됨, MISMATCH 예금주 불일치, "
		+ "LOOKUP_FAILED 은행 조회 실패). 확인됨이 아니면 정산금 지급이 보류된다", example = "VERIFIED")
	PayoutAccountStatus payoutAccountStatus,
	@Schema(description = "정산 계좌를 다시 확인할 수 있으면 true (조회 실패·확인 전인 진행 중 신청)", example = "false")
	boolean payoutAccountRecheckable,
	@Schema(description = "신청 시각")
	LocalDateTime requestedAt,
	@Schema(description = "승인·반려 시각. 심사 전이면 null")
	LocalDateTime reviewedAt,
	@Schema(description = "반려 사유. 반려가 아니면 null")
	String rejectReason
) {
	public static StoreSellerApplicationDto from(StoreSellerApplication application) {
		String number = application.getPayoutAccountNumber();
		return new StoreSellerApplicationDto(
			application.getId(),
			application.getMemberId(),
			application.getStatus(),
			application.getBusinessStatus(),
			application.getBusinessLookupFailure(),
			application.isRecheckable(),
			application.getBusinessCheckedAt(),
			application.getBusinessNumber(),
			application.getMailOrderNumber(),
			application.getBusinessName(),
			application.getRepresentativeName(),
			application.getPayoutBankCode(),
			number.substring(Math.max(0, number.length() - 4)),
			application.getPayoutAccountStatus(),
			application.isPayoutAccountRecheckable(),
			application.getRequestedAt(),
			application.getReviewedAt(),
			application.getRejectReason()
		);
	}
}
