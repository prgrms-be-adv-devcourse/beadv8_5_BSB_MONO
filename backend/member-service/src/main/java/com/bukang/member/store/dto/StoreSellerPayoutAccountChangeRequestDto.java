package com.bukang.member.store.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

// 스토어 정산 계좌 바꾸기 (CRC-101). 사업자 명의 계좌만 받으므로 명의는 고르지 않는다
@Schema(description = "스토어 정산 계좌 바꾸기 요청")
public record StoreSellerPayoutAccountChangeRequestDto(
	@Schema(description = "정산 계좌 은행 표준 코드 (숫자 3자리)", example = "004")
	@NotBlank(message = "은행을 선택해주세요.")
	@Pattern(regexp = "^\\d{3}$", message = "은행 코드는 숫자 3자리입니다.")
	String bankCode,

	@Schema(description = "정산 계좌번호 (하이픈 없이 숫자 6~16자리)", example = "1101230000678")
	@NotBlank(message = "계좌번호를 작성해주세요.")
	@Pattern(regexp = "^\\d{6,16}$", message = "계좌번호는 숫자만 6~16자리로 작성해주세요.")
	String accountNumber
) {
}
