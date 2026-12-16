package com.bukang.inquiry.store.domain;

/**
 * 관리자 판단 (CRC-43 M10). 환불 판단은 금액을 정할 뿐이고, 실제 환불은 수동 환불(C04)이 따로 한다
 */
public enum StoreDisputeDecision {
	REFUND,
	DISMISS
}
