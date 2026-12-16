package com.bukang.order.store.app;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bukang.order.store.domain.StoreCart;
import com.bukang.order.store.domain.StoreCartItem;
import com.bukang.order.store.domain.exception.StoreCartItemLimitException;
import com.bukang.order.store.dto.StoreCartAddItemResult;
import com.bukang.order.store.dto.StoreCartItemAddedDto;
import com.bukang.order.store.out.StoreCartItemRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
class StoreCartAddItemUseCase {
	private final StoreCartItemRepository repository;

	@Transactional
	public StoreCartAddItemResult addItem(long memberId, long productId, Long optionId, int quantity) {
		repository.lockCartForWrite(memberId);
		LocalDateTime cutoff = StoreCart.expirationCutoff();
		// 만료된 행만 PK로 지워 빈 장바구니의 인덱스 범위에 잠금이 걸리는 것을 피한다.
		repository.deleteAllByIdInBatch(repository.findExpiredItemIds(memberId, cutoff));
		List<StoreCartItem> items = repository.findActiveItems(memberId, cutoff);
		for (StoreCartItem item : items) {
			if (item.getProductId() == productId && Objects.equals(item.getOptionId(), optionId)) {
				item.changeQuantity(quantity);
				return new StoreCartAddItemResult(StoreCartItemAddedDto.from(item), false);
			}
		}
		if (items.size() >= StoreCart.MAX_ITEMS) {
			throw new StoreCartItemLimitException();
		}
		StoreCartItem item = repository.save(new StoreCartItem(memberId, productId, optionId, quantity));
		return new StoreCartAddItemResult(StoreCartItemAddedDto.from(item), true);
	}
}
