package com.bukang.inquiry.store.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 판매자 소명은 판단 전에 한 번, 관리자 판단은 한 번만 한다
public class StoreDisputeStateConflictException extends BusinessException {
	public StoreDisputeStateConflictException() {
		super(HttpStatus.CONFLICT, "STORE_DISPUTE_STATE_CONFLICT", "이미 소명했거나 판단이 끝난 분쟁입니다.");
	}
}
