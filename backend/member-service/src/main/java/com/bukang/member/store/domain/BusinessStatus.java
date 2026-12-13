package com.bukang.member.store.domain;

/**
 * 국세청 사업자 상태 (CRC-34 M01)
 * 조회 실패는 사업자 부적격이 아니다. 신청을 대기로 두고 다시 조회하게 한다
 */
public enum BusinessStatus {
	NORMAL,
	NOT_FOUND,
	SUSPENDED,
	CLOSED,
	LOOKUP_FAILED;

	// 국세청이 미존재·휴업·폐업이라고 답한 사업자. 신청을 끝내고 새로 신청하게 한다
	public boolean isIneligible() {
		return this == NOT_FOUND || this == SUSPENDED || this == CLOSED;
	}
}
