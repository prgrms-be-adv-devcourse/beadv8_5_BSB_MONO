package com.bukang.inquiry.store.domain;

/**
 * 스토어 분쟁 종류 (CRC-43 M10, 정책 7장·11장)
 */
public enum StoreDisputeType {
	// 판매자가 반품을 거절했는데 구매자가 받아들이지 않는다
	RETURN_REJECTED,
	// 배송이 시작됐는데 구매자가 받지 못했다
	NOT_RECEIVED
}
