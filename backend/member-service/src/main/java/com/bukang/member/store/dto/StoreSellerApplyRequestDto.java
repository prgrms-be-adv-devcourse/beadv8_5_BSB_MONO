package com.bukang.member.store.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;

// 스토어 입점은 사업자만 신청한다 (CRC-34 M01). 정산 계좌의 예금주 확인은 M03에서 붙인다
@Schema(description = "스토어 입점 신청 요청")
@AllArgsConstructor
@Getter
public class StoreSellerApplyRequestDto {
	@Schema(description = "사업자등록번호 (숫자 10자리, 하이픈 생략 가능)", example = "123-45-67890")
	@NotBlank(message = "사업자등록번호를 작성해주세요.")
	@Pattern(regexp = "^\\d{3}-?\\d{2}-?\\d{5}$", message = "사업자등록번호는 숫자 10자리로 작성해주세요.")
	private final String businessNumber;

	// 지자체마다 모양이 달라 길이만 본다
	@Schema(description = "통신판매업 신고번호 (50자 이하)", example = "2026-서울강남-01234")
	@NotBlank(message = "통신판매업 신고번호를 작성해주세요.")
	@Size(max = 50, message = "통신판매업 신고번호는 50자 이하로 작성해주세요.")
	private final String mailOrderNumber;

	@Schema(description = "상호 (100자 이하)", example = "크루런 스포츠")
	@NotBlank(message = "상호를 작성해주세요.")
	@Size(max = 100, message = "상호는 100자 이하로 작성해주세요.")
	private final String businessName;

	@Schema(description = "대표자 (50자 이하)", example = "김러너")
	@NotBlank(message = "대표자 이름을 작성해주세요.")
	@Size(max = 50, message = "대표자 이름은 50자 이하로 작성해주세요.")
	private final String representativeName;

	@Schema(description = "정산 계좌 은행 표준 코드 (숫자 3자리)", example = "004")
	@NotBlank(message = "은행을 선택해주세요.")
	@Pattern(regexp = "^\\d{3}$", message = "은행 코드는 숫자 3자리입니다.")
	private final String bankCode;

	@Schema(description = "정산 계좌번호 (하이픈 없이 숫자 6~16자리)", example = "1101230000678")
	@NotBlank(message = "계좌번호를 작성해주세요.")
	@Pattern(regexp = "^\\d{6,16}$", message = "계좌번호는 숫자만 6~16자리로 작성해주세요.")
	private final String accountNumber;
}
