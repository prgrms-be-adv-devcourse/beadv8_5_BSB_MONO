package com.bukang.member.store.out.business;

import com.bukang.member.store.domain.BusinessStatus;
import com.bukang.member.store.domain.BusinessStatusLookup;

import lombok.extern.slf4j.Slf4j;

/**
 * 국세청 키가 없을 때 쓰는 가짜 조회(목업) (CRC-34 M01). 묻지 않고 항상 정상 사업자로 답한다
 * 그래서 키 없이 돌면 없는 사업자번호도 심사 대상이 된다. 관리자가 심사에서 걸러야 한다
 */
@Slf4j
public class FakeBusinessStatusChecker implements BusinessStatusChecker {
	@Override
	public BusinessStatusLookup check(String businessNumber) {
		log.warn("국세청 키가 없어 사업자 상태를 묻지 않고 정상으로 처리합니다(목업).");
		return BusinessStatusLookup.of(BusinessStatus.NORMAL);
	}
}
