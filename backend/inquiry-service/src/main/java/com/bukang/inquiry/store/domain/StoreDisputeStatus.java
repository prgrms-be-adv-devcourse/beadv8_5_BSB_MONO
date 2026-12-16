package com.bukang.inquiry.store.domain;

/**
 * 스토어 분쟁 진행 상태 (CRC-43 M10). 접수 → 판매자 소명 → 관리자 판단. 판매자가 소명하지 않아도 관리자는 판단할 수 있다
 */
public enum StoreDisputeStatus {
	SUBMITTED,
	SELLER_RESPONDED,
	DECIDED
}
