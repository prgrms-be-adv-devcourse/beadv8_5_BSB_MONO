package com.bukang.member.store.out.business;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.ConnectException;
import java.net.SocketTimeoutException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.bukang.member.store.domain.BusinessStatus;
import com.bukang.member.store.domain.BusinessStatusLookup;

// 국세청 사업자 상태조회 클라이언트 (CRC-34 M01)
class NtsBusinessStatusCheckerTest {
	private static final String BASE_URL = "http://nts";
	// 인증키의 +, /, = 가 인코딩돼야 공공데이터포털이 키를 알아본다
	private static final String URL = BASE_URL + "/api/nts-businessman/v1/status?serviceKey=a%2Bb%2Fc%3D";

	private MockRestServiceServer server;
	private NtsBusinessStatusChecker checker;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder().baseUrl(BASE_URL);
		server = MockRestServiceServer.bindTo(builder).build();
		checker = new NtsBusinessStatusChecker(builder.build(), "a+b/c=");
	}

	@Test
	@DisplayName("b_stt_cd 01·02·03·빈 값을 정상·휴업·폐업·미존재로 나눈다")
	void mapsStatusCodes() {
		respond("01");
		respond("02");
		respond("03");
		respond("");

		assertThat(checker.check("1234567890").status()).isEqualTo(BusinessStatus.NORMAL);
		assertThat(checker.check("1234567890").status()).isEqualTo(BusinessStatus.SUSPENDED);
		assertThat(checker.check("1234567890").status()).isEqualTo(BusinessStatus.CLOSED);
		assertThat(checker.check("1234567890")).isEqualTo(BusinessStatusLookup.of(BusinessStatus.NOT_FOUND));
		server.verify();
	}

	@Test
	@DisplayName("시간 초과는 TIMEOUT, 연결 실패·5xx는 UNAVAILABLE, 모르는 응답은 UNEXPECTED_RESPONSE인 조회 실패다")
	void failures() {
		server.expect(requestTo(URL)).andRespond(withException(new SocketTimeoutException("read timed out")));
		server.expect(requestTo(URL)).andRespond(withException(new ConnectException("refused")));
		server.expect(requestTo(URL)).andRespond(withServerError());
		server.expect(requestTo(URL)).andRespond(withSuccess("{\"data\": []}", MediaType.APPLICATION_JSON));
		server.expect(requestTo(URL)).andRespond(withSuccess(
			"{\"status_code\": \"ERROR\", \"data\": [{\"b_stt_cd\": \"\"}]}", MediaType.APPLICATION_JSON));
		server.expect(requestTo(URL)).andRespond(withSuccess(
			"{\"status_code\": \"OK\", \"data\": [{}]}", MediaType.APPLICATION_JSON));
		server.expect(requestTo(URL)).andRespond(withSuccess(
			"{\"status_code\": \"OK\", \"data\": [null]}", MediaType.APPLICATION_JSON));
		respond("99");

		assertThat(checker.check("1234567890")).isEqualTo(BusinessStatusLookup.failed(BusinessStatusLookup.TIMEOUT));
		assertThat(checker.check("1234567890"))
			.isEqualTo(BusinessStatusLookup.failed(BusinessStatusLookup.UNAVAILABLE));
		assertThat(checker.check("1234567890"))
			.isEqualTo(BusinessStatusLookup.failed(BusinessStatusLookup.UNAVAILABLE));
		for (int i = 0; i < 5; i++) {
			assertThat(checker.check("1234567890"))
				.isEqualTo(BusinessStatusLookup.failed(BusinessStatusLookup.UNEXPECTED_RESPONSE));
		}
		server.verify();
	}

	private void respond(String code) {
		server.expect(requestTo(URL)).andExpect(method(HttpMethod.POST))
			.andExpect(content().json("{\"b_no\": [\"1234567890\"]}"))
			.andRespond(withSuccess("""
				{ "status_code": "OK", "match_cnt": 1, "data": [ { "b_no": "1234567890", "b_stt_cd": "%s" } ] }
				""".formatted(code), MediaType.APPLICATION_JSON));
	}
}
