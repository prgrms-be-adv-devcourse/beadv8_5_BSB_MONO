package com.bukang.member.store.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 이미 심사했거나, 승인하려는데 국세청이 정상 사업자라고 답하지 않은 신청 (CRC-35 M02)
public class StoreSellerNotReviewableException extends BusinessException {
	public StoreSellerNotReviewableException(String message) {
		super(HttpStatus.CONFLICT, "STORE_SELLER_NOT_REVIEWABLE", message);
	}
}
