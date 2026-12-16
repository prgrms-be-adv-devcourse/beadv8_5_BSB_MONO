package com.bukang.member.store.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 심사 대기·승인된 신청만 정산 계좌를 바꿀 수 있다 (CRC-101)
public class StoreSellerPayoutAccountChangeNotAllowedException extends BusinessException {
	public StoreSellerPayoutAccountChangeNotAllowedException() {
		super(HttpStatus.CONFLICT, "STORE_SELLER_PAYOUT_ACCOUNT_CHANGE_NOT_ALLOWED",
			"심사 대기 중이거나 승인된 신청만 정산 계좌를 바꿀 수 있습니다.");
	}
}
