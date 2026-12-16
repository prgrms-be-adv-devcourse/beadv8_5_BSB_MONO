package com.bukang.inquiry.store.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 없는 분쟁과 볼 수 없는 분쟁(남의 분쟁)을 구분하지 않고 404로 답한다
public class StoreDisputeNotFoundException extends BusinessException {
	public StoreDisputeNotFoundException() {
		super(HttpStatus.NOT_FOUND, "STORE_DISPUTE_NOT_FOUND", "분쟁을 찾을 수 없습니다.");
	}
}
