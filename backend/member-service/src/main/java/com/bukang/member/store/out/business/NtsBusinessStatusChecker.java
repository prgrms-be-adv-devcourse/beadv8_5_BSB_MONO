package com.bukang.member.store.out.business;

import java.net.SocketTimeoutException;
import java.net.http.HttpTimeoutException;
import java.util.List;
import java.util.Map;

import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.bukang.member.store.domain.BusinessStatus;
import com.bukang.member.store.domain.BusinessStatusLookup;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import lombok.extern.slf4j.Slf4j;

/**
 * 공공데이터포털 「국세청_사업자등록정보 진위확인 및 상태조회」의 상태조회로 사업자 상태를 묻는다 (CRC-34 M01)
 * POST /api/nts-businessman/v1/status?serviceKey=... 본문 {"b_no": ["숫자10자리"]}
 * b_stt_cd: 01 계속사업자, 02 휴업자, 03 폐업자, 빈 값은 국세청에 등록되지 않은 번호다
 * 키는 로그에 남기지 않는다. 사업자번호도 남기지 않는다
 */
@Slf4j
public class NtsBusinessStatusChecker implements BusinessStatusChecker {
	static final String STATUS_PATH = "/api/nts-businessman/v1/status";

	private final RestClient restClient;
	private final String serviceKey;

	public NtsBusinessStatusChecker(RestClient restClient, String serviceKey) {
		this.restClient = restClient;
		this.serviceKey = serviceKey;
	}

	@Override
	public BusinessStatusLookup check(String businessNumber) {
		StatusResponse response;
		try {
			// 키를 URI 변수로 넘겨 +, /, = 까지 인코딩되게 한다
			response = restClient.post()
				.uri(builder -> builder.path(STATUS_PATH).queryParam("serviceKey", "{key}").build(serviceKey))
				.contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("b_no", List.of(businessNumber)))
				.retrieve()
				.body(StatusResponse.class);
		} catch (RestClientException exception) {
			boolean timeout = isTimeout(exception);
			log.warn("국세청 사업자 상태 조회 실패: {}", timeout ? "시간 초과" : exception.getClass().getSimpleName());
			return BusinessStatusLookup.failed(
				timeout ? BusinessStatusLookup.TIMEOUT : BusinessStatusLookup.UNAVAILABLE);
		}
		if (response == null || !"OK".equals(response.statusCode())
			|| response.data() == null || response.data().size() != 1 || response.data().getFirst() == null) {
			return BusinessStatusLookup.failed(BusinessStatusLookup.UNEXPECTED_RESPONSE);
		}
		String code = response.data().getFirst().statusCode();
		if (code == null) {
			return BusinessStatusLookup.failed(BusinessStatusLookup.UNEXPECTED_RESPONSE);
		}
		return switch (code) {
			case "01" -> BusinessStatusLookup.of(BusinessStatus.NORMAL);
			case "02" -> BusinessStatusLookup.of(BusinessStatus.SUSPENDED);
			case "03" -> BusinessStatusLookup.of(BusinessStatus.CLOSED);
			case "" -> BusinessStatusLookup.of(BusinessStatus.NOT_FOUND);
			default -> BusinessStatusLookup.failed(BusinessStatusLookup.UNEXPECTED_RESPONSE);
		};
	}

	private static boolean isTimeout(Throwable exception) {
		for (Throwable cause = exception; cause != null; cause = cause.getCause()) {
			if (cause instanceof SocketTimeoutException || cause instanceof HttpTimeoutException) {
				return true;
			}
		}
		return false;
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record StatusResponse(@JsonProperty("status_code") String statusCode, List<StatusData> data) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record StatusData(@JsonProperty("b_stt_cd") String statusCode) {
	}
}
