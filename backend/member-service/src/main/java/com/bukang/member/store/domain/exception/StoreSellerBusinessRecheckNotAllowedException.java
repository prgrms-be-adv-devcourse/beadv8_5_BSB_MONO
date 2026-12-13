package com.bukang.member.store.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 조회 실패로 남은 대기 신청만 다시 조회할 수 있다 (CRC-34 M01)
public class StoreSellerBusinessRecheckNotAllowedException extends BusinessException {
	public StoreSellerBusinessRecheckNotAllowedException() {
		super(HttpStatus.CONFLICT, "STORE_SELLER_BUSINESS_RECHECK_NOT_ALLOWED",
			"사업자 상태 조회에 실패한 대기 중 신청만 다시 조회할 수 있습니다.");
	}
}
