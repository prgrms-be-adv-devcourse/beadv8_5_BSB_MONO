package com.bukang.order.store.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

@Schema(description = "스토어 장바구니 담기 요청")
public record StoreCartItemAddRequestDto(
	@Schema(description = "상품 ID", example = "101")
	@NotNull @Positive Long productId,
	@Schema(description = "옵션 ID (옵션 없는 상품은 생략)", example = "11")
	@Positive Long optionId,
	@Schema(description = "장바구니에 설정할 수량", example = "2")
	@Positive int quantity
) {
}
