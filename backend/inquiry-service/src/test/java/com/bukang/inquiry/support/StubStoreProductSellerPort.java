package com.bukang.inquiry.support;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.bukang.inquiry.domain.exception.InquiryExternalServiceUnavailableException;
import com.bukang.inquiry.store.out.StoreProductSellerPort;

/**
 * 테스트용 스토어 상품 판매자 조회. 테스트가 정한 상품만 있고, 상품 서비스가 멈춘 상황도 만들 수 있다
 */
public class StubStoreProductSellerPort implements StoreProductSellerPort {
	private final Map<Long, Long> sellers = new ConcurrentHashMap<>();
	private volatile boolean unavailable;

	@Override
	public Optional<Long> findSellerMemberId(long productId) {
		if (unavailable) {
			throw new InquiryExternalServiceUnavailableException("상품 서비스에 연결하지 못했습니다. 잠시 뒤 다시 시도해주세요.");
		}
		return Optional.ofNullable(sellers.get(productId));
	}

	public void product(long productId, long sellerMemberId) {
		sellers.put(productId, sellerMemberId);
	}

	public void setUnavailable(boolean unavailable) {
		this.unavailable = unavailable;
	}

	public void clear() {
		sellers.clear();
		unavailable = false;
	}
}
