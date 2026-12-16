package com.bukang.order.store.app;

import org.springframework.stereotype.Service;

import com.bukang.order.store.dto.StoreCartAddItemResult;
import com.bukang.order.store.dto.StoreCartDto;
import com.bukang.order.store.dto.StoreCartItemAddRequestDto;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class StoreCartFacade {
	private final StoreCartQueryUseCase queryUseCase;
	private final StoreCartAddItemUseCase addItemUseCase;

	public StoreCartDto findCart(long memberId) {
		return queryUseCase.findCart(memberId);
	}

	public StoreCartAddItemResult addItem(StoreCartItemAddRequestDto request, long memberId) {
		return addItemUseCase.addItem(memberId, request.productId(), request.optionId(), request.quantity());
	}
}
