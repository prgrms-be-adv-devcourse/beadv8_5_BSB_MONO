package com.bukang.cash.app.charge;

import java.time.LocalDateTime;
import java.util.Locale;

import com.bukang.cash.domain.charge.ChargeStatus;
import com.bukang.cash.domain.charge.WalletCharge;

/**
 * 30분 넘게 결과를 모르는 충전의 슬랙 알림 글. 재확인과 관리자 정리가 같은 글을 쓴다
 */
final class UnresolvedChargeAlert {
	private UnresolvedChargeAlert() {
	}

	static String text(long alertAfterMinutes, String orderId, long amount, long customerId, ChargeStatus status,
		LocalDateTime since, String reason) {
		return String.format(Locale.KOREA, """
			[충전 결과 확인 필요] %d분 넘게 결과를 모르는 충전이 있습니다.
			주문 번호: %s
			금액: %,d원
			회원 번호: %d
			상태: %s
			멈춘 시각: %s
			사유: %s""", alertAfterMinutes, orderId, amount, customerId, statusName(status), since, reason);
	}

	// 알림이 갔던 충전만 정리 글을 보낸다. 담당자가 손댈 건지 저절로 풀린 건지 알게 한다
	static String resolvedText(WalletCharge charge, String by) {
		return String.format(Locale.KOREA, """
			[충전 정리됨] 결과를 모르던 충전이 %s로 정리됐습니다.
			주문 번호: %s
			금액: %,d원
			정리한 곳: %s""", charge.getStatus() == ChargeStatus.COMPLETED ? "완료" : "실패",
			charge.getIdempotencyKey(), charge.getAmount(), by);
	}

	private static String statusName(ChargeStatus status) {
		return status == ChargeStatus.IN_PROGRESS ? "처리 중" : "확인 중";
	}
}
