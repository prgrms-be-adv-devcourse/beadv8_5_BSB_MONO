package com.bukang.inquiry.store.app;

import com.bukang.common.shared.notification.NotificationKind;
import com.bukang.common.shared.notification.event.NotificationRequestedEvent;
import com.bukang.inquiry.store.domain.StoreDispute;

/**
 * 스토어 분쟁 알림의 문구와 링크 (CRC-43 M10). 문의 알림 종류를 그대로 쓴다. 링크는 추천값(미확정), 프론트 경로가 정해지면 맞춘다
 */
final class StoreDisputeNotifications {
	private StoreDisputeNotifications() {
	}

	// 분쟁이 접수되면 판매자에게 소명을 요청한다
	static NotificationRequestedEvent received(StoreDispute dispute) {
		return NotificationRequestedEvent.of(dispute.getSellerMemberId(), NotificationKind.INQUIRY_RECEIVED,
			"주문 분쟁이 접수됐어요", "구매자가 주문 상품에 분쟁을 접수했어요.\n소명과 증빙을 남겨 주세요.",
			"/seller/store/disputes/" + dispute.getId());
	}

	// 관리자 판단이 나오면 구매자에게 알린다
	static NotificationRequestedEvent decidedToBuyer(StoreDispute dispute) {
		return NotificationRequestedEvent.of(dispute.getBuyerMemberId(), NotificationKind.INQUIRY_ANSWERED,
			"분쟁 판단이 나왔어요", "접수한 주문 분쟁의 판단 결과를 확인해 보세요.", "/me/store/disputes/" + dispute.getId());
	}

	// 관리자 판단이 나오면 판매자에게도 알린다
	static NotificationRequestedEvent decidedToSeller(StoreDispute dispute) {
		return NotificationRequestedEvent.of(dispute.getSellerMemberId(), NotificationKind.INQUIRY_ANSWERED,
			"분쟁 판단이 나왔어요", "주문 분쟁의 판단 결과를 확인해 보세요.", "/seller/store/disputes/" + dispute.getId());
	}
}
