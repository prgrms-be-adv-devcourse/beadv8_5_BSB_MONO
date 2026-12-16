package com.bukang.inquiry.store.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 관리자 환불 금액은 그 주문 상품 결제액을 넘지 않는다 (정책 11장 1-c)
public class StoreDisputeRefundAmountInvalidException extends BusinessException {
	public StoreDisputeRefundAmountInvalidException() {
		this("환불 금액은 1원 이상, 주문 상품 결제액 이하로 정해주세요.");
	}

	public StoreDisputeRefundAmountInvalidException(String message) {
		super(HttpStatus.BAD_REQUEST, "STORE_DISPUTE_REFUND_AMOUNT_INVALID", message);
	}
}
