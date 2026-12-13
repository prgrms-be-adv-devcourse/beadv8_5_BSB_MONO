package com.bukang.member.store.domain;

/**
 * 사업자 상태 조회 결과 (CRC-34 M01)
 *
 * @param status      국세청 상태. 답을 받지 못했으면 LOOKUP_FAILED
 * @param failureCode 조회 실패 코드(TIMEOUT, UNAVAILABLE, UNEXPECTED_RESPONSE). 성공이면 null
 */
public record BusinessStatusLookup(BusinessStatus status, String failureCode) {
	public static final String TIMEOUT = "TIMEOUT";
	public static final String UNAVAILABLE = "UNAVAILABLE";
	public static final String UNEXPECTED_RESPONSE = "UNEXPECTED_RESPONSE";

	public static BusinessStatusLookup of(BusinessStatus status) {
		return new BusinessStatusLookup(status, null);
	}

	public static BusinessStatusLookup failed(String failureCode) {
		return new BusinessStatusLookup(BusinessStatus.LOOKUP_FAILED, failureCode);
	}
}
