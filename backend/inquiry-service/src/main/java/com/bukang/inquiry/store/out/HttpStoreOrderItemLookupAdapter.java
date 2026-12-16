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
 * 주문 서비스의 스토어 주문 상품 내부 API를 부른다 (CRC-43 M10). 계약은 StoreOrderItemLookupPort 주석을 따른다
 * - 200: 주문 상품 요약 (주인·판매자·종류 조건은 StoreDisputeFacade가 본다)
 * - 404 STORE_ORDER_ITEM_NOT_FOUND: 없는 주문 상품 → 빈 값
 * - 그 밖(시간 초과 · 연결 실패 · 5xx · 그 밖의 4xx · 필수 필드 누락): 503
 * 주문 서비스가 이 API를 열기 전에는 운영에서도 분쟁을 접수할 수 없다(503). 남의 주문으로 접수되지 않게 가짜로 열지 않는다
 */
@Slf4j
@RequiredArgsConstructor
public class HttpStoreOrderItemLookupAdapter implements StoreOrderItemLookupPort {
	static final String PATH = "/internal/v1/order/store/order-items/{orderItemId}/dispute-info";
	static final String NOT_FOUND_CODE = "STORE_ORDER_ITEM_NOT_FOUND";
	static final String UNAVAILABLE_MESSAGE = "주문 서비스에 연결하지 못했습니다. 잠시 뒤 다시 시도해주세요.";

	private static final ParameterizedTypeReference<RsData<ResponseBody>> RESPONSE_TYPE =
		new ParameterizedTypeReference<>() {
		};
	private static final InternalHttpClients.Endpoint ENDPOINT = new InternalHttpClients.Endpoint("주문 서비스",
		"스토어 주문 상품 요청", NOT_FOUND_CODE, UNAVAILABLE_MESSAGE);

	private final RestClient restClient;

	@Override
	public Optional<StoreOrderItem> findOrderItem(long orderItemId) {
		return InternalHttpClients.getData(restClient, ENDPOINT, RESPONSE_TYPE, PATH, orderItemId)
			.map(body -> toItem(orderItemId, body));
	}

	private StoreOrderItem toItem(long orderItemId, ResponseBody body) {
		if (body.buyerMemberId() == null || body.buyerMemberId() <= 0
			|| body.sellerMemberId() == null || body.sellerMemberId() <= 0
			|| body.paymentAmount() == null || body.paymentAmount() < 0
			|| body.returnRejected() == null || body.shipped() == null) {
			log.error("주문 서비스의 스토어 주문 상품 응답 필드가 비어 있거나 올바르지 않습니다. orderItemId={}, body={}",
				orderItemId, body);
			throw new InquiryExternalServiceUnavailableException(UNAVAILABLE_MESSAGE);
		}
		return new StoreOrderItem(body.buyerMemberId(), body.sellerMemberId(), body.paymentAmount(),
			body.returnRejected(), body.shipped());
	}

	// 원시 타입 record로 바로 읽으면 누락·null이 0·false로 바뀌므로 박싱 타입으로 받아 검사한다
	@JsonIgnoreProperties(ignoreUnknown = true)
	record ResponseBody(Long buyerMemberId, Long sellerMemberId, Long paymentAmount, Boolean returnRejected,
		Boolean shipped) {
	}
}
