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
import com.bukang.inquiry.store.out.HttpStoreProductSellerAdapter;

/**
 * 상품 서비스의 스토어 상품 판매자 내부 API 계약 검증 (CRC-42 M09)
 */
class HttpStoreProductSellerAdapterTest {
	private static final String URL = "http://product/internal/v1/product/store/products/300/seller";

	private MockRestServiceServer server;
	private HttpStoreProductSellerAdapter adapter;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder().baseUrl("http://product");
		server = MockRestServiceServer.bindTo(builder).build();
		adapter = new HttpStoreProductSellerAdapter(builder.build());
	}

	@Test
	@DisplayName("정상 응답에서 판매자 회원 ID를 돌려준다")
	void found() {
		server.expect(requestTo(URL)).andExpect(method(HttpMethod.GET))
			.andRespond(withSuccess("{\"status\":200,\"message\":\"조회했습니다.\",\"data\":{\"sellerMemberId\":10}}",
				MediaType.APPLICATION_JSON));

		assertThat(adapter.findSellerMemberId(300L)).contains(10L);
		server.verify();
	}

	@Test
	@DisplayName("없는 상품(404 STORE_PRODUCT_NOT_FOUND)은 빈 값이다")
	void notFound() {
		server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.NOT_FOUND)
			.body("{\"status\":404,\"code\":\"STORE_PRODUCT_NOT_FOUND\",\"message\":\"없음\",\"data\":null}")
			.contentType(MediaType.APPLICATION_JSON));

		assertThat(adapter.findSellerMemberId(300L)).isEmpty();
		server.verify();
	}

	@Test
	@DisplayName("경로 오류 404·값 누락·5xx·그 밖의 4xx는 빈 값이 아니라 503으로 던진다")
	void brokenResponseIsUnavailable() {
		server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.NOT_FOUND));
		server.expect(requestTo(URL)).andRespond(withSuccess(
			"{\"status\":200,\"message\":\"조회했습니다.\",\"data\":null}", MediaType.APPLICATION_JSON));
		server.expect(requestTo(URL)).andRespond(withSuccess(
			"{\"status\":200,\"message\":\"조회했습니다.\",\"data\":{}}", MediaType.APPLICATION_JSON));
		server.expect(requestTo(URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST));
		server.expect(requestTo(URL)).andRespond(withServerError());

		for (int i = 0; i < 5; i++) {
			assertThatThrownBy(() -> adapter.findSellerMemberId(300L))
				.isInstanceOf(InquiryExternalServiceUnavailableException.class);
		}
		server.verify();
	}
}
