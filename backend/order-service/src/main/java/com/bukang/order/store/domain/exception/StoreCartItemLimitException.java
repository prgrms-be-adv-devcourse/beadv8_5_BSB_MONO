package com.bukang.order.store.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;
import com.bukang.order.store.domain.StoreCart;

public class StoreCartItemLimitException extends BusinessException {
	public StoreCartItemLimitException() {
		super(HttpStatus.CONFLICT, "ORDER_STORE_CART_ITEM_LIMIT",
			"스토어 장바구니에는 상품·옵션을 최대 " + StoreCart.MAX_ITEMS + "줄 담을 수 있습니다.");
	}
}
