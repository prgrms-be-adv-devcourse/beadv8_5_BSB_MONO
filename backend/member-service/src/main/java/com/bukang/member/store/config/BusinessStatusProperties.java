package com.bukang.member.store.config;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * 국세청 사업자 상태 조회 설정 (member.business-status.*, CRC-34 M01). 키 값은 .env에만 둔다
 *
 * @param baseUrl    공공데이터포털 주소
 * @param serviceKey 공공데이터포털 인증키(Decoding 값). 비어 있으면 가짜 조회를 쓴다
 * @param timeout    연결·응답 시간 제한
 */
@ConfigurationProperties("member.business-status")
public record BusinessStatusProperties(
	@DefaultValue("https://api.odcloud.kr") String baseUrl,
	@DefaultValue("") String serviceKey,
	@DefaultValue("3s") Duration timeout
) {
	public boolean hasKey() {
		return !serviceKey.isBlank();
	}

	// 키가 들어간 기본 toString이 로그에 찍히지 않게 막는다
	@Override
	public String toString() {
		return "BusinessStatusProperties[baseUrl=" + baseUrl + "]";
	}
}
