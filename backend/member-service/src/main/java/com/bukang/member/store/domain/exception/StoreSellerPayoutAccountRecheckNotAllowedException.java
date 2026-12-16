package com.bukang.member.store.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 조회 실패·미확인으로 남은 진행 중 신청의 계좌만 다시 확인할 수 있다 (CRC-36 M03)
public class StoreSellerPayoutAccountRecheckNotAllowedException extends BusinessException {
	public StoreSellerPayoutAccountRecheckNotAllowedException() {
		super(HttpStatus.CONFLICT, "STORE_SELLER_PAYOUT_ACCOUNT_RECHECK_NOT_ALLOWED",
			"정산 계좌 확인에 실패했거나 확인 전인 진행 중 신청만 다시 확인할 수 있습니다.");
	}
}
