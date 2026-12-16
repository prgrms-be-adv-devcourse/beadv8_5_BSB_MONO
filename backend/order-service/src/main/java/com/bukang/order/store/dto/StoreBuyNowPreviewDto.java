package com.bukang.order.store.dto;

import com.bukang.order.store.domain.StorePurchaseAvailability.UnavailableReason;

public record StoreBuyNowPreviewDto(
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
