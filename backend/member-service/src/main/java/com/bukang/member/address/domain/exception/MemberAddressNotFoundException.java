package com.bukang.member.address.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 없는 배송지이거나 남의 배송지다. 남의 배송지가 있는지도 알려 주지 않도록 둘 다 404로 답한다 (주문 CRU-91과 같은 관례)
public class MemberAddressNotFoundException extends BusinessException {
	public MemberAddressNotFoundException() {
		super(HttpStatus.NOT_FOUND, "MEMBER_ADDRESS_NOT_FOUND", "배송지를 찾을 수 없습니다.");
	}
}
