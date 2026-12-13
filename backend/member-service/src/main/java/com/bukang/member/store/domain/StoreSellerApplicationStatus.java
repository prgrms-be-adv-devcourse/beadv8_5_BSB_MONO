package com.bukang.member.store.domain;

import java.util.List;

/**
 * 스토어 입점 신청의 심사 상태 (CRC-34 M01)
 * INELIGIBLE은 국세청이 미존재·휴업·폐업이라고 답해 심사 없이 끝난 신청이다
 */
public enum StoreSellerApplicationStatus {
	PENDING,
	APPROVED,
	REJECTED,
	INELIGIBLE;

	// 이 상태의 신청이 있으면 새로 신청할 수 없다
	public static final List<StoreSellerApplicationStatus> ACTIVE = List.of(PENDING, APPROVED);
}
