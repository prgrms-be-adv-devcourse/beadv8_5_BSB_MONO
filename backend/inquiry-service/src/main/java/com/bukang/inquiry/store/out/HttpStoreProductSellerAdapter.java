package com.bukang.inquiry.store.out;

import java.util.Optional;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.web.client.RestClient;

import com.bukang.common.global.rsdata.RsData;
import com.bukang.inquiry.domain.exception.InquiryExternalServiceUnavailableException;
import com.bukang.inquiry.out.InternalHttpClients;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 상품 서비스의 스토어 상품 판매자 내부 API를 부른다 (CRC-42 M09). 계약은 StoreProductSellerPort 주석을 따른다
 * - 200: 판매자 회원 ID
 * - 404 STORE_PRODUCT_NOT_FOUND: 없는 상품 → 빈 값
 * - 그 밖(시간 초과 · 연결 실패 · 5xx · 그 밖의 4xx · 값이 없는 응답): 503
 * 상품 서비스가 이 API를 열기 전에는 운영에서 상품 문의가 503이다
 */
@Slf4j
@RequiredArgsConstructor
public class HttpStoreProductSellerAdapter implements StoreProductSellerPort {
	static final String PATH = "/internal/v1/product/store/products/{productId}/seller";
	static final String NOT_FOUND_CODE = "STORE_PRODUCT_NOT_FOUND";
	static final String UNAVAILABLE_MESSAGE = "상품 서비스에 연결하지 못했습니다. 잠시 뒤 다시 시도해주세요.";

	private static final ParameterizedTypeReference<RsData<SellerMemberResponse>> RESPONSE_TYPE =
		new ParameterizedTypeReference<>() {
		};
	private static final InternalHttpClients.Endpoint ENDPOINT = new InternalHttpClients.Endpoint("상품 서비스",
		"스토어 상품 판매자 요청", NOT_FOUND_CODE, UNAVAILABLE_MESSAGE);

	private final RestClient restClient;

	@Override
	public Optional<Long> findSellerMemberId(long productId) {
		return InternalHttpClients.getData(restClient, ENDPOINT, RESPONSE_TYPE, PATH, productId)
			.map(data -> {
				if (data.sellerMemberId() == null) {
					log.error("상품 서비스의 스토어 상품 판매자 응답에 값이 없습니다. productId={}", productId);
					throw new InquiryExternalServiceUnavailableException(UNAVAILABLE_MESSAGE);
				}
				return data.sellerMemberId();
			});
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record SellerMemberResponse(Long sellerMemberId) {
	}
}
