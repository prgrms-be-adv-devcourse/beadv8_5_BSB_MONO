package com.bukang.cash.dto.charge;

import com.bukang.cash.domain.charge.ChargeStatus;

// 정리한 충전의 새 상태(COMPLETED 또는 FAILED)
public record UnresolvedChargeResolveResponseDto(String orderId, ChargeStatus status) {
}
