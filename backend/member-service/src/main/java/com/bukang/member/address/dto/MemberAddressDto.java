package com.bukang.member.address.dto;

import com.bukang.member.address.domain.MemberAddress;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "배송지")
public record MemberAddressDto(
	@Schema(description = "배송지 ID", example = "1") long addressId,
	@Schema(description = "받는 사람", example = "김러너") String recipientName,
	@Schema(description = "받는 사람 휴대폰 번호", example = "010-1234-5678") String recipientPhone,
	@Schema(description = "우편번호", example = "04700") String zipcode,
	@Schema(description = "주소", example = "서울 성동구 왕십리로 00") String address,
	@Schema(description = "상세 주소. 없으면 null", example = "101동 1001호") String addressDetail,
	@Schema(description = "배송 요청 사항. 없으면 null", example = "문 앞에 놓아 주세요") String deliveryRequest,
	@Schema(description = "기본 배송지이면 true") boolean defaultAddress
) {
	public static MemberAddressDto from(MemberAddress address) {
		return new MemberAddressDto(address.getId(), address.getRecipientName(), address.getRecipientPhone(),
			address.getZipcode(), address.getAddress(), address.getAddressDetail(), address.getDeliveryRequest(),
			address.isDefaultAddress());
	}
}
