package com.bukang.inquiry.store.dto;

import com.bukang.inquiry.store.domain.StoreDispute;
import com.bukang.inquiry.store.domain.StoreDisputeDecision;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "스토어 분쟁 관리자 판단 요청")
public record StoreDisputeDecisionRequestDto(
	@Schema(description = "판단 (REFUND 환불, DISMISS 기각)", example = "REFUND")
	@NotNull(message = "판단을 선택해주세요.")
	StoreDisputeDecision decision,

	@Schema(description = "환불 금액(원). 환불 판단일 때만, 1원 이상 주문 상품 결제액 이하", example = "30000")
	Long refundAmount,

	@Schema(description = "판단 사유 (500자 이하, 구매자·판매자에게 보여 준다)", example = "개봉만으로는 사용으로 보지 않아 환불합니다.")
	@NotBlank(message = "판단 사유를 작성해주세요.")
	@Size(max = StoreDispute.MAX_REASON_LENGTH, message = "판단 사유는 500자 이하로 작성해주세요.")
	String reason
) {
}
