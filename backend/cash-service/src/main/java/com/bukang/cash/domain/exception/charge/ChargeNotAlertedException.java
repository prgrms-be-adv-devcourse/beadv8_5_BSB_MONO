package com.bukang.cash.domain.exception.charge;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 알림이 갔고 아직 결과를 모르는 충전만 사람이 정리할 수 있음.
// 충전 확정이나 재확인이 아직 처리 중이거나 이미 끝난 충전을 두 번 반영하지 않게 한다
public class ChargeNotAlertedException extends BusinessException {
	public ChargeNotAlertedException(String message) {
		super(HttpStatus.CONFLICT, "CHARGE_NOT_ALERTED", message);
	}
}
