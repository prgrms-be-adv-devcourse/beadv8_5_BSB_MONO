package com.bukang.inquiry.support;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.bukang.inquiry.domain.exception.InquiryExternalServiceUnavailableException;
import com.bukang.inquiry.store.out.StoreOrderItem;
import com.bukang.inquiry.store.out.StoreOrderItemLookupPort;

/**
 * 테스트용 스토어 주문 상품 조회. 테스트가 정한 주문 상품만 있고, 주문 서비스가 멈춘 상황도 만들 수 있다
 */
public class StubStoreOrderItemLookupPort implements StoreOrderItemLookupPort {
	private final Map<Long, StoreOrderItem> items = new ConcurrentHashMap<>();
	private volatile boolean unavailable;

	@Override
	public Optional<StoreOrderItem> findOrderItem(long orderItemId) {
		if (unavailable) {
			throw new InquiryExternalServiceUnavailableException("주문 서비스에 연결하지 못했습니다. 잠시 뒤 다시 시도해주세요.");
		}
		return Optional.ofNullable(items.get(orderItemId));
	}

	public void item(long orderItemId, StoreOrderItem item) {
		items.put(orderItemId, item);
	}

	public void setUnavailable(boolean unavailable) {
		this.unavailable = unavailable;
	}

	public void clear() {
		items.clear();
		unavailable = false;
	}
}
