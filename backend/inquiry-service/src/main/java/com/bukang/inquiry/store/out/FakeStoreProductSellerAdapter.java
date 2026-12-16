package com.bukang.inquiry.store.out;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

/**
 * 가짜 어댑터: 상품 서비스 없이 개발할 때 쓴다 (CRC-42 M09). 운영은 http라 HttpStoreProductSellerAdapter가 답한다
 * 상품 ID 9999는 없는 상품이고, 그 밖의 상품은 판매자 회원 ID가 1이다 (대회 판매자 가짜 어댑터와 같은 규칙)
 * inquiry.clients.product.mode=fake일 때만 켜진다
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "inquiry.clients.product", name = "mode", havingValue = "fake")
public class FakeStoreProductSellerAdapter implements StoreProductSellerPort {
	static final long NOT_FOUND_PRODUCT_ID = 9999L;
	static final long SELLER_MEMBER_ID = 1L;

	public FakeStoreProductSellerAdapter() {
		log.warn("스토어 상품 판매자 조회는 가짜 응답을 씁니다. 상품 9999는 없는 상품, 그 밖은 판매자 회원 1번입니다.");
	}

	@Override
	public Optional<Long> findSellerMemberId(long productId) {
		if (productId == NOT_FOUND_PRODUCT_ID) {
			return Optional.empty();
		}
		return Optional.of(SELLER_MEMBER_ID);
	}
}
