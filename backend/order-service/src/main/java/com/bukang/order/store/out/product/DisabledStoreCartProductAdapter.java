package com.bukang.order.store.out.product;

import java.util.List;
import java.util.Map;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.bukang.order.domain.exception.ExternalServiceUnavailableException;

@Component
@ConditionalOnProperty(prefix = "order.clients.product", name = "store-mode", havingValue = "disabled")
class DisabledStoreCartProductAdapter implements StoreCartProductPort {
	@Override
	public Map<ProductOption, ProductOptionInfo> findOptions(List<ProductOption> options) {
		throw new ExternalServiceUnavailableException("스토어 상품 정보를 확인하지 못했습니다. 잠시 뒤 다시 시도해주세요.");
	}
}
