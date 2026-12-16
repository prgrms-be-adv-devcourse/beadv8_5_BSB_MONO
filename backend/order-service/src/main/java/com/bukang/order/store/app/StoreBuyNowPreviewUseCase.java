package com.bukang.order.store.app;

import java.util.List;

import org.springframework.stereotype.Service;

import com.bukang.order.store.domain.StorePurchaseAvailability;
import com.bukang.order.store.dto.StoreBuyNowPreviewDto;
import com.bukang.order.store.out.product.StoreCartProductPort;
import com.bukang.order.store.out.product.StoreCartProductPort.ProductOption;
import com.bukang.order.store.out.product.StoreCartProductPort.ProductOptionInfo;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
class StoreBuyNowPreviewUseCase {
	private final StoreCartProductPort productPort;

	StoreBuyNowPreviewDto preview(long productId, Long optionId, int quantity) {
		ProductOption option = new ProductOption(productId, optionId);
		ProductOptionInfo info = productPort.findOptions(List.of(option)).get(option);
		StorePurchaseAvailability availability = StorePurchaseAvailability.evaluate(
			info.saleStatus(), info.purchasableQuantity(), quantity
		);
		return new StoreBuyNowPreviewDto(
			Long.toString(info.sellerId()), Long.toString(productId), info.productName(),
			optionId == null ? null : optionId.toString(), info.optionName(), quantity,
			availability.purchasableQuantity(), info.unitPrice(),
			availability.selectable(), availability.unavailableReason()
		);
	}
}
