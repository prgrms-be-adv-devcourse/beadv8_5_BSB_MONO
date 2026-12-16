package com.bukang.inquiry.store.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 주문 상품 하나에 같은 종류의 분쟁은 한 번만 접수한다
public class StoreDisputeDuplicateException extends BusinessException {
	public StoreDisputeDuplicateException() {
		super(HttpStatus.CONFLICT, "STORE_DISPUTE_DUPLICATE", "이 주문 상품에 같은 분쟁이 이미 접수되어 있습니다.");
	}
}
