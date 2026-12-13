package com.bukang.member.store.out.business;

import com.bukang.member.store.domain.BusinessStatusLookup;

/**
 * 국세청에 사업자 상태(정상·미존재·휴업·폐업)를 묻는다 (CRC-34 M01). 키가 있으면 실제 조회, 없으면 가짜 조회다
 * DB 트랜잭션 밖에서 부른다. 같은 번호를 여러 번 물어도 부작용이 없다(조회만 함)
 * 예외를 던지지 않는다. 답을 받지 못하면 LOOKUP_FAILED와 실패 코드를 돌려준다
 */
public interface BusinessStatusChecker {
	/**
	 * @param businessNumber 하이픈 없는 숫자 10자리
	 */
	BusinessStatusLookup check(String businessNumber);
}
