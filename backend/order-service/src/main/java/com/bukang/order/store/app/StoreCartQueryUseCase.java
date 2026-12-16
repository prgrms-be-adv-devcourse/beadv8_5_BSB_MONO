package com.bukang.order.store.app;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.bukang.order.store.domain.StoreCart;
import com.bukang.order.store.domain.StoreCartItem;
import com.bukang.order.store.domain.StorePurchaseAvailability;
import com.bukang.order.store.dto.StoreCartDto;
import com.bukang.order.store.dto.StoreCartDto.Item;
import com.bukang.order.store.out.StoreCartItemRepository;
import com.bukang.order.store.out.product.StoreCartProductPort;
import com.bukang.order.store.out.product.StoreCartProductPort.ProductOption;
import com.bukang.order.store.out.product.StoreCartProductPort.ProductOptionInfo;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
class StoreCartQueryUseCase {
	private final StoreCartItemRepository repository;
	private final StoreCartProductPort productPort;

	StoreCartDto findCart(long memberId) {
		List<StoreCartItem> items = repository.findActiveItems(memberId, StoreCart.expirationCutoff());
		if (items.isEmpty()) {
			return new StoreCartDto(List.of());
		}

		List<ProductOption> options = items.stream().map(StoreCartQueryUseCase::productOption).distinct().toList();
		Map<ProductOption, ProductOptionInfo> availability = productPort.findOptions(options);
		return new StoreCartDto(items.stream()
			.map(item -> toView(item, availability.get(productOption(item))))
			.toList());
	}

	private static ProductOption productOption(StoreCartItem item) {
		return new ProductOption(item.getProductId(), item.getOptionId());
	}

	private static Item toView(StoreCartItem item, ProductOptionInfo info) {
		StorePurchaseAvailability availability = StorePurchaseAvailability.evaluate(
			info.saleStatus(), info.purchasableQuantity(), item.getQuantity()
		);
		return new Item(
			Long.toString(item.getId()), Long.toString(info.sellerId()), Long.toString(item.getProductId()),
			info.productName(), item.getOptionId() == null ? null : item.getOptionId().toString(), info.optionName(),
			item.getQuantity(), availability.purchasableQuantity(), info.unitPrice(),
			availability.selectable(), availability.unavailableReason()
		);
	}
}
