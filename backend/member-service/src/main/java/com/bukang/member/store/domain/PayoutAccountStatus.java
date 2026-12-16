package com.bukang.member.store.domain;

/**
 * 스토어 정산 계좌 확인 상태 (CRC-36 M03). 확인됨이 아니면 정산금을 지급하지 않고 보류한다 (정책 9장 1-c)
 */
public enum PayoutAccountStatus {
	// 아직 은행에 묻지 않았다
	UNVERIFIED,
	// 예금주가 대표자 또는 상호와 같다
	VERIFIED,
	// 은행이 맞지 않다고 답했거나 예금주가 대표자·상호와 다르다. 계좌를 바꿔야 풀린다
	MISMATCH,
	// 은행에 닿지 못했다. 다시 조회할 수 있다
	LOOKUP_FAILED;

	// 정산에 넘기는 지급 보류 사유 코드. 확인됨이면 null
	public String holdReason() {
		return this == VERIFIED ? null : "PAYOUT_ACCOUNT_" + name();
	}
}
