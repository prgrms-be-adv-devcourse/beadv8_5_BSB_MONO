package com.bukang.inquiry.store.dto;

import java.time.LocalDateTime;
import java.util.List;

import com.bukang.inquiry.store.domain.StoreDispute;
import com.bukang.inquiry.store.domain.StoreDisputeDecision;
import com.bukang.inquiry.store.domain.StoreDisputeRefundStatus;
import com.bukang.inquiry.store.domain.StoreDisputeStatus;
import com.bukang.inquiry.store.domain.StoreDisputeType;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 스토어 분쟁 (CRC-43 M10). 구매자 본인, 그 판매자, 관리자만 받는 응답이라 진술·증빙을 담는다
 */
@Schema(description = "스토어 분쟁")
public record StoreDisputeDto(
	@Schema(description = "분쟁 ID", example = "1")
	long id,
	@Schema(description = "주문 상품 ID", example = "4010")
	long orderItemId,
	@Schema(description = "구매자 회원 ID", example = "4")
	long buyerMemberId,
	@Schema(description = "판매자 회원 ID", example = "10")
	long sellerMemberId,
	@Schema(description = "주문 상품 결제액(원)", example = "30000")
	long paymentAmount,
	@Schema(description = "분쟁 종류 (RETURN_REJECTED 반품 거절 이의, NOT_RECEIVED 미수취)", example = "RETURN_REJECTED")
	StoreDisputeType type,
	@Schema(description = "진행 상태 (SUBMITTED 접수, SELLER_RESPONDED 판매자 소명, DECIDED 판단 끝)", example = "SUBMITTED")
	StoreDisputeStatus status,
	@Schema(description = "구매자 진술")
	String buyerStatement,
	@Schema(description = "구매자 증빙 파일 ID")
	List<Long> buyerEvidenceFileIds,
	@Schema(description = "판매자 소명. 소명 전이면 null")
	String sellerStatement,
	@Schema(description = "판매자 증빙 파일 ID")
	List<Long> sellerEvidenceFileIds,
	@Schema(description = "판매자 소명 시각. 소명 전이면 null")
	LocalDateTime sellerRespondedAt,
	@Schema(description = "관리자 판단 (REFUND 환불, DISMISS 기각). 판단 전이면 null", example = "REFUND")
	StoreDisputeDecision decision,
	@Schema(description = "판단한 환불 금액(원). 환불 판단이 아니면 null. 실제 환불과는 다르다", example = "30000")
	Long refundAmount,
	@Schema(description = "판단 사유. 판단 전이면 null")
	String decisionReason,
	@Schema(description = "판단 시각. 판단 전이면 null")
	LocalDateTime decidedAt,
	@Schema(description = "환불 상태 (NOT_NEEDED 환불 없음, PENDING 환불 판단 뒤 수동 환불 대기)", example = "NOT_NEEDED")
	StoreDisputeRefundStatus refundStatus,
	@Schema(description = "접수 시각")
	LocalDateTime createdAt
) {
	public static StoreDisputeDto from(StoreDispute dispute) {
		return new StoreDisputeDto(dispute.getId(), dispute.getOrderItemId(), dispute.getBuyerMemberId(),
			dispute.getSellerMemberId(), dispute.getPaymentAmount(), dispute.getType(), dispute.getStatus(),
			dispute.getBuyerStatement(), dispute.buyerEvidenceFileIdList(), dispute.getSellerStatement(),
			dispute.sellerEvidenceFileIdList(), dispute.getSellerRespondedAt(), dispute.getDecision(),
			dispute.getRefundAmount(), dispute.getDecisionReason(), dispute.getDecidedAt(), dispute.getRefundStatus(),
			dispute.getCreateDate());
	}
}
