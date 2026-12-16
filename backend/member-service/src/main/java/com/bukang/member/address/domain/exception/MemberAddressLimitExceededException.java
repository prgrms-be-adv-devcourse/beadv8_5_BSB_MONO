package com.bukang.member.address.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;
import com.bukang.member.address.domain.MemberAddress;

public class MemberAddressLimitExceededException extends BusinessException {
	public MemberAddressLimitExceededException() {
		super(HttpStatus.CONFLICT, "MEMBER_ADDRESS_LIMIT_EXCEEDED",
			"배송지는 최대 " + MemberAddress.MAX_PER_MEMBER + "개까지 저장할 수 있습니다.");
	}
}
