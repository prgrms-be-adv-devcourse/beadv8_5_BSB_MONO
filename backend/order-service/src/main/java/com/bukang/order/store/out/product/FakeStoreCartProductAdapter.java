package com.bukang.order.store.out.product;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.bukang.order.store.domain.StoreProductSaleStatus;

@Component
@ConditionalOnProperty(prefix = "order.clients.product", name = "store-mode",
	havingValue = "fake", matchIfMissing = true)
class FakeStoreCartProductAdapter implements StoreCartProductPort {
	private static final Map<ProductOption, ProductOptionInfo> EXAMPLES = Map.of(
		new ProductOption(101, 11L),
		new ProductOptionInfo(201, "러닝 티셔츠", "M", 30_000, 5, StoreProductSaleStatus.ON_SALE),
		new ProductOption(102, 12L),
		new ProductOptionInfo(202, "러닝 벨트", "블랙", 25_000, 0, StoreProductSaleStatus.OUT_OF_STOCK),
		new ProductOption(103, 13L),
		new ProductOptionInfo(202, "러닝 재킷", "L", 50_000, 0, StoreProductSaleStatus.SUSPENDED),
		new ProductOption(104, null),
		new ProductOptionInfo(201, "러닝 보틀", null, 15_000, 2, StoreProductSaleStatus.ON_SALE)
	);

	@Override
	public Map<ProductOption, ProductOptionInfo> findOptions(List<ProductOption> options) {
		Map<ProductOption, ProductOptionInfo> result = new LinkedHashMap<>();
		for (ProductOption option : options) {
			result.put(option, EXAMPLES.getOrDefault(option, new ProductOptionInfo(
				201, "개발용 상품 " + option.productId(), option.optionId() == null ? null : "옵션 " + option.optionId(),
				10_000, 10, StoreProductSaleStatus.ON_SALE
			)));
		}
		return result;
	}
}
