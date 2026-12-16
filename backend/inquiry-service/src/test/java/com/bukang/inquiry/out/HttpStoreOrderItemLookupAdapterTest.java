package com.bukang.inquiry.out;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.bukang.inquiry.domain.exception.InquiryExternalServiceUnavailableException;
import com.bukang.inquiry.store.out.HttpStoreOrderItemLookupAdapter;
import com.bukang.inquiry.store.out.StoreOrderItem;

/**
 * 주문 서비스의 스토어 주문 상품 내부 API 계약 검증 (CRC-43 M10)
 */
class HttpStoreOrderItemLookupAdapterTest {
	private static final String URL = "http://order/internal/v1/order/store/order-items/7001/dispute-info";

	private MockRestServiceServer server;
	private HttpStoreOrderItemLookupAdapter adapter;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder().baseUrl("http://order");
		server = MockRestServiceServer.bindTo(builder).build();
		adapter = new HttpStoreOrderItemLookupAdapter(builder.build());
	}

	@Test
	@DisplayName("정상 응답을 StoreOrderItem으로 변환한다")
	void found() {
		server.expect(requestTo(URL)).andExpect(method(HttpMethod.GET)).andRespond(withSuccess(body("""
			{"buyerMemberId": 1, "sellerMemberId": 10, "paymentAmount": 30000, "returnRejected": true, "shipped": true}
			"""), MediaType.APPLICATION_JSON));

		StoreOrderItem item = adapter.findOrderItem(7001L).orElseThrow();

		assertThat(item).isEqualTo(new StoreOrderItem(1L, 10L, 30_000L, true, true));
		server.verify();
	}

	@Test
	@DisplayName("없는 주문 상품(404 STORE_ORDER_ITEM_NOT_FOUND)은 빈 값이다")
	void notFound() {
		server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.NOT_FOUND)
			.body("{\"status\":404,\"code\":\"STORE_ORDER_ITEM_NOT_FOUND\",\"message\":\"없음\",\"data\":null}")
			.contentType(MediaType.APPLICATION_JSON));

		assertThat(adapter.findOrderItem(7001L)).isEmpty();
		server.verify();
	}

	@Test
	@DisplayName("필수 필드 누락·null·잘못된 값·경로 오류 404·5xx는 0/false로 통과시키지 않고 503으로 던진다")
	void brokenResponseIsUnavailable() {
		server.expect(requestTo(URL)).andRespond(withSuccess(body("""
			{"buyerMemberId": 1, "paymentAmount": 30000, "returnRejected": true, "shipped": true}
			"""), MediaType.APPLICATION_JSON));
		server.expect(requestTo(URL)).andRespond(withSuccess(body("""
			{"buyerMemberId": 1, "sellerMemberId": 10, "paymentAmount": 30000, "returnRejected": true}
			"""), MediaType.APPLICATION_JSON));
		server.expect(requestTo(URL)).andRespond(withSuccess(body("""
			{"buyerMemberId": 0, "sellerMemberId": 10, "paymentAmount": 30000, "returnRejected": true, "shipped": true}
			"""), MediaType.APPLICATION_JSON));
		server.expect(requestTo(URL)).andRespond(withSuccess(body("null"), MediaType.APPLICATION_JSON));
		server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.NOT_FOUND));
		server.expect(requestTo(URL)).andRespond(withServerError());

		for (int i = 0; i < 6; i++) {
			assertThatThrownBy(() -> adapter.findOrderItem(7001L))
				.isInstanceOf(InquiryExternalServiceUnavailableException.class);
		}
		server.verify();
	}

	private static String body(String data) {
		return "{\"status\":200,\"message\":\"조회했습니다.\",\"data\":" + data + "}";
	}
}
