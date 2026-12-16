package com.bukang.order.store.dto;

import com.bukang.order.store.domain.StoreCartItem;

public record StoreCartItemAddedDto(String cartItemId, String productId, String optionId, int quantity) {
	public static StoreCartItemAddedDto from(StoreCartItem item) {
		Long optionId = item.getOptionId();
		return new StoreCartItemAddedDto(Long.toString(item.getId()), Long.toString(item.getProductId()),
			optionId == null ? null : optionId.toString(), item.getQuantity());
	}
}
