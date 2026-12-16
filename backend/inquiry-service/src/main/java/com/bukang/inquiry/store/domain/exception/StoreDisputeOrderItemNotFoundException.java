package com.bukang.inquiry.store.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 없는 주문 상품과 남의 주문 상품을 구분하지 않고 404로 답한다
public class StoreDisputeOrderItemNotFoundException extends BusinessException {
	public StoreDisputeOrderItemNotFoundException() {
		super(HttpStatus.NOT_FOUND, "STORE_DISPUTE_ORDER_ITEM_NOT_FOUND", "주문 상품을 찾을 수 없습니다.");
	}
}
