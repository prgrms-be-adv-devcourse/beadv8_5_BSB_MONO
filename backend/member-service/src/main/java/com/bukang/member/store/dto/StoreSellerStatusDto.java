package com.bukang.member.store.dto;

import com.bukang.member.store.domain.PayoutAccountStatus;
import com.bukang.member.store.domain.StoreSellerApplication;
import com.bukang.member.store.domain.StoreSellerApplicationStatus;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 회원의 스토어 판매자 상태 (CRC-35 M02, 내부 호출용)
 * 상품 서비스가 스토어 상품을 등록·수정할 때마다 물어 판매할 수 있는지, 정산이 지급 전에 물어 보낼 수 있는지 판단한다
 */
@Schema(description = "회원의 스토어 판매자 상태")
public record StoreSellerStatusDto(
	@Schema(description = "회원 ID", example = "7")
	long memberId,
	@Schema(description = "가장 최근 스토어 입점 신청 ID. 신청한 적이 없으면 null", example = "1")
	Long applicationId,
	@Schema(description = "가장 최근 신청의 심사 상태. 신청한 적이 없으면 null", example = "APPROVED")
	StoreSellerApplicationStatus status,
	@Schema(description = "스토어 상품을 등록·판매할 수 있으면 true (승인된 스토어 판매자)", example = "true")
	boolean sellable,
	@Schema(description = "정산 계좌 확인 상태. 신청한 적이 없으면 null", example = "VERIFIED")
	PayoutAccountStatus payoutAccountStatus,
	@Schema(description = "정산금을 지급할 수 있으면 true (스토어 판매자이면서 계좌가 확인됨)", example = "true")
	boolean payable,
	@Schema(description = "지급 보류 사유 (NOT_STORE_SELLER, PAYOUT_ACCOUNT_UNVERIFIED, PAYOUT_ACCOUNT_MISMATCH, "
		+ "PAYOUT_ACCOUNT_LOOKUP_FAILED). 지급할 수 있으면 null", example = "PAYOUT_ACCOUNT_MISMATCH")
	String payoutHoldReason
) {
	public static StoreSellerStatusDto of(long memberId, StoreSellerApplication application) {
		return new StoreSellerStatusDto(memberId, application.getId(), application.getStatus(),
			application.isSellable(), application.getPayoutAccountStatus(), application.isPayable(),
			application.payoutHoldReason());
	}

	public static StoreSellerStatusDto none(long memberId) {
		return new StoreSellerStatusDto(memberId, null, null, false, null, false, "NOT_STORE_SELLER");
	}
}
