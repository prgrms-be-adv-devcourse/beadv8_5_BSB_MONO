package com.bukang.inquiry.store.domain;

/**
 * 관리자 판단 뒤의 환불 상태 (CRC-43 M10). 판단과 실제 환불 성공을 구분한다
 * 환불 판단이면 PENDING으로 두고, 수동 환불(C04)이 끝났다고 알려 주면 완료로 바꾼다(C04에서 더함)
 */
public enum StoreDisputeRefundStatus {
	NOT_NEEDED,
	PENDING
}
