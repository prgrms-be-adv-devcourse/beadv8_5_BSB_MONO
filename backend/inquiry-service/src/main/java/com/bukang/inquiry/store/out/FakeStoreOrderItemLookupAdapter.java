package com.bukang.inquiry.store.out;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 가짜 어댑터: 주문 서비스 없이 개발할 때 쓴다 (CRC-43 M10). 운영은 http라 HttpStoreOrderItemLookupAdapter가 답한다
 * 주문 상품 ID를 「구매자 회원 ID × 1000 + 판매자 회원 ID」로 읽는다. 예) 4010은 회원 4가 판매자 10에게 산 주문 상품
 * 모든 주문 상품은 결제액 30,000원, 반품 거절됨, 배송 시작됨이다. ID가 1000 미만이면 없는 주문 상품이다
 * inquiry.clients.order.mode=fake일 때만 켜진다 (문의의 주문 조회와 같은 주문 서비스 설정을 쓴다)
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "inquiry.clients.order", name = "mode", havingValue = "fake")
public class FakeStoreOrderItemLookupAdapter implements StoreOrderItemLookupPort {
	static final long UNIT = 1000L;

	public FakeStoreOrderItemLookupAdapter() {
		log.warn("스토어 주문 상품 조회는 가짜 응답을 씁니다. 주문 상품 ID = 구매자 ID x 1000 + 판매자 ID, 1000 미만은 없는 주문 상품입니다.");
	}

	@Override
	public Optional<StoreOrderItem> findOrderItem(long orderItemId) {
		if (orderItemId < UNIT || orderItemId % UNIT == 0) {
			return Optional.empty();
		}
		return Optional.of(new StoreOrderItem(orderItemId / UNIT, orderItemId % UNIT, 30_000L, true, true));
	}
}
