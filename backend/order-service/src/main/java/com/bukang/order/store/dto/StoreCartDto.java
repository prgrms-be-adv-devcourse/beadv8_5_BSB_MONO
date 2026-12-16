package com.bukang.order.store.dto;

import java.util.List;

import com.bukang.order.store.domain.StorePurchaseAvailability.UnavailableReason;

public record StoreCartDto(List<Item> items) {
	public record Item(
		String cartItemId,
		String sellerId,
		String productId,
		String productName,
		String optionId,
		String optionName,
		int quantity,
		int purchasableQuantity,
		long unitPrice,
		boolean selectable,
		UnavailableReason unavailableReason
	) {
	}
}
