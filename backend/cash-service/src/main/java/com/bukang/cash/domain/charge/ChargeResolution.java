package com.bukang.cash.domain.charge;

// 결과를 모르는 충전을 담당자가 토스 관리 화면을 보고 내린 결론
public enum ChargeResolution {
	// 토스에서 승인됐다. 충전을 완료로 바꾸고 신청 금액을 예치금에 넣는다
	COMPLETED,
	// 토스에서 승인되지 않았다. 충전을 실패로 바꾼다
	FAILED
}
