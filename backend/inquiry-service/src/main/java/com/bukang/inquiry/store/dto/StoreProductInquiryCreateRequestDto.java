package com.bukang.inquiry.store.dto;

import com.bukang.inquiry.domain.Inquiry;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Schema(description = "스토어 상품 문의 남기기 요청. 구매하지 않아도 남길 수 있고, 문의한 회원·그 상품 판매자·관리자만 본다")
public record StoreProductInquiryCreateRequestDto(
	@Schema(description = "제목 (100자 이하)", example = "사이즈가 정사이즈인가요")
	@NotBlank(message = "제목을 입력해주세요.")
	@Size(max = Inquiry.MAX_TITLE_LENGTH, message = "제목은 100자 이하로 입력해주세요.")
	String title,

	@Schema(description = "본문 (1000자 이하)", example = "평소 270을 신는데 어떤 사이즈를 고르면 될까요?")
	@NotBlank(message = "문의 내용을 입력해주세요.")
	@Size(max = Inquiry.MAX_BODY_LENGTH, message = "문의 내용은 1000자 이하로 입력해주세요.")
	String body
) {
}
