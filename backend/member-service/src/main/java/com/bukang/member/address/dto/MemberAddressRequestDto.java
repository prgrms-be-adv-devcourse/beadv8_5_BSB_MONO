package com.bukang.member.address.dto;

import com.bukang.member.address.domain.MemberAddress;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;

// 형식은 주문의 배송지 요청(ShippingAddressRequestDto)과 같게 맞춘다. 주문이 이 값을 그대로 복사해 가기 때문이다
@Schema(description = "배송지 등록·수정 요청")
@NoArgsConstructor
@AllArgsConstructor
@Getter
public class MemberAddressRequestDto {
	private static final String PHONE_REGEXP = "^01[016789]-?\\d{3,4}-?\\d{4}$";
	private static final String ZIPCODE_REGEXP = "^\\d{5}$";

	@Schema(description = "받는 사람 (50자 이하)", example = "김러너", requiredMode = Schema.RequiredMode.REQUIRED)
	@NotBlank(message = "받는 사람을 작성해주세요.")
	@Size(max = 50, message = "받는 사람은 50자 이하로 작성해주세요.")
	private String recipientName;

	@Schema(description = "받는 사람 휴대폰 번호 (하이픈 생략 가능, 010-1234-5678 형식으로 맞춰 저장)", example = "010-1234-5678",
		requiredMode = Schema.RequiredMode.REQUIRED)
	@NotBlank(message = "받는 사람 연락처를 작성해주세요.")
	@Pattern(regexp = PHONE_REGEXP, message = "받는 사람 연락처 형식에 맞게 작성해주세요.")
	private String recipientPhone;

	@Schema(description = "우편번호 (숫자 5자리)", example = "04700", requiredMode = Schema.RequiredMode.REQUIRED)
	@NotBlank(message = "우편번호를 작성해주세요.")
	@Pattern(regexp = ZIPCODE_REGEXP, message = "우편번호는 숫자 5자리로 작성해주세요.")
	private String zipcode;

	@Schema(description = "주소 (255자 이하)", example = "서울 성동구 왕십리로 00", requiredMode = Schema.RequiredMode.REQUIRED)
	@NotBlank(message = "주소를 작성해주세요.")
	@Size(max = 255, message = "주소는 255자 이하로 작성해주세요.")
	private String address;

	@Schema(description = "상세 주소 (없으면 비워 둔다, 255자 이하)", example = "101동 1001호")
	@Size(max = 255, message = "상세 주소는 255자 이하로 작성해주세요.")
	private String addressDetail;

	@Schema(description = "배송 요청 사항 (없으면 비워 둔다, 100자 이하)", example = "문 앞에 놓아 주세요")
	@Size(max = 100, message = "배송 요청 사항은 100자 이하로 작성해주세요.")
	private String deliveryRequest;

	@Schema(description = "등록할 때 기본 배송지로 지정할지. 첫 배송지는 이 값과 상관없이 기본 배송지가 된다. 수정 요청에서는 무시한다",
		example = "false")
	private boolean defaultAddress;

	public MemberAddress.Fields toFields() {
		return new MemberAddress.Fields(recipientName.strip(), normalizePhone(recipientPhone), zipcode,
			address.strip(), blankToNull(addressDetail), blankToNull(deliveryRequest));
	}

	// 하이픈을 넣거나 빼고 보내도 010-1234-5678 형식으로 맞춘다 (주문 ParticipantInfoRequestDto와 같은 규칙)
	private static String normalizePhone(String value) {
		String digits = value.replace("-", "");
		int middleEnd = digits.length() - 4;
		return digits.substring(0, 3) + "-" + digits.substring(3, middleEnd) + "-" + digits.substring(middleEnd);
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.strip();
	}
}
