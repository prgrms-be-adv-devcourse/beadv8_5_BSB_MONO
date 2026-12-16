package com.bukang.inquiry.store.out;

import java.util.Optional;

/**
 * 스토어 상품의 판매자 회원 ID를 상품 서비스에 묻는다 (CRC-42 M09). 상품 문의를 만들 때 한 번 묻고 문의에 저장한다
 * 상품이 없으면 빈 값이고, 연결하지 못하면 InquiryExternalServiceUnavailableException(503)을 던진다
 *
 * 상품 서비스 내부 API 계약 제안 (추천값(미확정), 스토어 상품 P01과 맞춘다. HttpStoreProductSellerAdapter가 부른다):
 * GET /internal/v1/product/store/products/{productId}/seller → RsData.data {sellerMemberId}
 * - 상품이 없으면 404 (코드 STORE_PRODUCT_NOT_FOUND)
 */
public interface StoreProductSellerPort {
	Optional<Long> findSellerMemberId(long productId);
}
