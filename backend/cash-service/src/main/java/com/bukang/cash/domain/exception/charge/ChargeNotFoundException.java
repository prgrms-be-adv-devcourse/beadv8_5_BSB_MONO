package com.bukang.cash.domain.exception.charge;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 정리하려는 충전이 없음
public class ChargeNotFoundException extends BusinessException {
	public ChargeNotFoundException(String orderId) {
		super(HttpStatus.NOT_FOUND, "CHARGE_NOT_FOUND", "존재하지 않는 충전입니다. orderId=" + orderId);
	}
}
