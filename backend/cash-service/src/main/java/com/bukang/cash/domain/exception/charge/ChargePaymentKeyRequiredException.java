package com.bukang.cash.domain.exception.charge;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 승인됨으로 정리할 때는 토스 결제 키가 있어야 나중에 이 충전을 카드로 돌려줄(결제취소) 수 있다
public class ChargePaymentKeyRequiredException extends BusinessException {
	public ChargePaymentKeyRequiredException() {
		super(HttpStatus.BAD_REQUEST, "CHARGE_PAYMENT_KEY_REQUIRED", "승인됨으로 정리하려면 토스 결제 키를 작성해주세요.");
	}
}
