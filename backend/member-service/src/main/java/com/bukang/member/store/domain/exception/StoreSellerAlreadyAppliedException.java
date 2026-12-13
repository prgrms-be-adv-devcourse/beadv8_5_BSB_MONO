package com.bukang.member.store.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

public class StoreSellerAlreadyAppliedException extends BusinessException {
	public StoreSellerAlreadyAppliedException() {
		super(HttpStatus.CONFLICT, "STORE_SELLER_ALREADY_APPLIED", "이미 심사 중이거나 승인된 스토어 입점 신청이 있습니다.");
	}
}
