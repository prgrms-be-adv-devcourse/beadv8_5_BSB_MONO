package com.bukang.order.store.out.product;

import java.util.List;
import java.util.Map;

import com.bukang.order.store.domain.StoreProductSaleStatus;

@FunctionalInterface
public interface StoreCartProductPort {
	/** 요청한 모든 상품·옵션의 조회 결과를 반환한다. 결과를 확인할 수 없으면 예외를 던진다. */
	Map<ProductOption, ProductOptionInfo> findOptions(List<ProductOption> options);

	record ProductOption(long productId, Long optionId) {
	}

	record ProductOptionInfo(
		long sellerId,
		String productName,
		String optionName,
		long unitPrice,
		int purchasableQuantity,
		StoreProductSaleStatus saleStatus
	) {
	}
}
