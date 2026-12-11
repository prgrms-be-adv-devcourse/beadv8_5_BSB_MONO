package com.bukang.cash.dto.charge;

import java.time.LocalDateTime;

import com.bukang.cash.domain.charge.ChargeStatus;

// 관리자 「결과 확인 필요 충전」 목록 한 줄. since는 결과를 모르게 된 시각, alertedAt은 슬랙으로 알린 시각이다
public record UnresolvedChargeDto(
	String orderId,
	long memberId,
	long amount,
	ChargeStatus status,
	LocalDateTime since,
	LocalDateTime alertedAt
) {
}
