package com.bukang.member.store.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 없는 신청과 남의 신청을 구분하지 않고 404로 답한다
public class StoreSellerApplicationNotFoundException extends BusinessException {
	public StoreSellerApplicationNotFoundException() {
		super(HttpStatus.NOT_FOUND, "STORE_SELLER_APPLICATION_NOT_FOUND", "스토어 입점 신청이 없습니다.");
	}
}
