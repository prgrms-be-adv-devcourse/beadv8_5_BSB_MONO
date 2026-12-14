package com.bukang.cash.dto.charge;

import com.bukang.cash.domain.charge.ChargeResolution;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Schema(description = "결과 확인 필요 충전 정리 요청")
@AllArgsConstructor
@Getter
public class UnresolvedChargeResolveRequestDto {
	@Schema(description = "토스 관리 화면을 보고 내린 결론. COMPLETED: 승인됨(예치금에 넣음), FAILED: 승인 안 됨",
		example = "COMPLETED")
	@NotNull(message = "정리 결과를 작성해주세요.")
	private final ChargeResolution result;

	@Schema(description = "토스 결제 키. COMPLETED일 때 필수다. 토스 관리 화면의 결제 상세에서 복사한다", example = "tgen_20261211abcd")
	@Size(max = 200, message = "토스 결제 키는 200자 이하로 작성해주세요.")
	private final String pgPaymentKey;
}
