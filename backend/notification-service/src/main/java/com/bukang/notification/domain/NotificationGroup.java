package com.bukang.notification.domain;

import com.bukang.common.shared.notification.NotificationKind;

/**
 * 알림 설정 화면의 칸. 회원이 끈 칸의 알림은 저장하지 않는다 (CRU-167)
 */
public enum NotificationGroup {
	// 대회 소식. 아직 여기에 드는 종류가 없다 (지금 있는 대회 알림은 모두 환불과 이어져 ALWAYS다)
	RACE,
	// 크루 소식
	CREW,
	// 놓치면 돈이나 할 일에 문제가 생겨 끌 수 없다
	ALWAYS;

	// default를 두지 않는다. 종류를 더하고 여기에 빠뜨리면 컴파일 오류로 알려 준다
	public static NotificationGroup of(NotificationKind kind) {
		return switch (kind) {
			case CREW_JOINED, PARTY_INVITED, PARTY_JOINED -> CREW;
			// 일정 변경 알림은 전액 환불 기한을 알려 준다. 문의 답변은 회원이 물어본 것이고 판매자도 받는다
			case RACE_CANCELED, RACE_SCHEDULE_CHANGED, INQUIRY_ANSWERED -> ALWAYS;
			case REFUND_COMPLETED, WITHDRAWAL_COMPLETED, CARD_CANCEL_DEADLINE -> ALWAYS;
			case PARTY_PAYMENT_REQUESTED, PARTY_PAYMENT_DEADLINE -> ALWAYS;
			case KIT_TRACKING_STOPPED, KIT_SHIPMENT_REQUIRED, PAYOUT_HELD, PAYOUT_CLAIM_REQUESTED,
				INQUIRY_RECEIVED -> ALWAYS;
			// 마케팅 칸은 회원 서비스의 수신 동의가 정한다 (CRU-22)
			case MARKETING_RECONSENT -> ALWAYS;
			// 종류가 빠진 메시지는 설정으로 거르지 않고 저장 단계의 not null 제약에서 버린다
			case null -> ALWAYS;
		};
	}
}
