package com.bukang.inquiry.store.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 반품 거절 이의는 반품이 거절된 주문 상품만, 미수취는 배송이 시작된 주문 상품만 접수한다
public class StoreDisputeNotAllowedException extends BusinessException {
	public StoreDisputeNotAllowedException() {
		super(HttpStatus.CONFLICT, "STORE_DISPUTE_NOT_ALLOWED", "이 주문 상품은 이 분쟁을 접수할 수 없습니다.");
	}
}
