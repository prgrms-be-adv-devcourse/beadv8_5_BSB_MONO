package com.bukang.inquiry.store.out;

/**
 * 주문 서비스가 돌려주는 스토어 주문 상품 요약 (CRC-43 M10). 계약 필드는 StoreOrderItemLookupPort 주석을 따른다
 *
 * @param buyerMemberId  주문한 회원 ID (분쟁을 접수한 회원과 같은지 확인한다)
 * @param sellerMemberId 그 상품을 판 스토어 판매자의 회원 ID
 * @param paymentAmount  주문 상품 결제액(원). 관리자 환불 금액의 상한이다
 * @param returnRejected 판매자가 반품을 거절했으면 true
 * @param shipped        배송이 시작됐으면 true (배송 중·배송 완료)
 */
public record StoreOrderItem(long buyerMemberId, long sellerMemberId, long paymentAmount, boolean returnRejected,
	boolean shipped) {
}
