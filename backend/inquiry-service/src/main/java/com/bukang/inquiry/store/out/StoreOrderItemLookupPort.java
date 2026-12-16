package com.bukang.inquiry.store.out;

import java.util.Optional;

/**
 * 주문 상품 ID로 스토어 주문 상품을 주문 서비스에 묻는다 (CRC-43 M10). 분쟁을 접수할 때 주인·판매자·결제액·상태를 확인한다
 * 읽기만 하므로 몇 번 불러도 된다. 주문 상품이 없으면 빈 값이고, 연결하지 못하면 InquiryExternalServiceUnavailableException(503)을 던진다
 *
 * 주문 서비스 내부 API 계약 제안 (추천값(미확정), 스토어 주문 O08·O10과 맞춘다. HttpStoreOrderItemLookupAdapter가 부른다):
 * GET /internal/v1/order/store/order-items/{orderItemId}/dispute-info → RsData.data
 * {buyerMemberId, sellerMemberId, paymentAmount, returnRejected, shipped}
 * - 주문 상품이 없으면 404 (코드 STORE_ORDER_ITEM_NOT_FOUND)
 */
public interface StoreOrderItemLookupPort {
	Optional<StoreOrderItem> findOrderItem(long orderItemId);
}
