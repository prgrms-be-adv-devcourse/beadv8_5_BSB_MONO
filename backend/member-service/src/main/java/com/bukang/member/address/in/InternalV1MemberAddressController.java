package com.bukang.member.address.in;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bukang.common.global.rsdata.RsData;
import com.bukang.member.address.app.MemberAddressQuery;
import com.bukang.member.address.dto.MemberAddressDto;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

/**
 * 주문 서비스가 주문서를 만들 때 구매자가 고른 배송지를 가져가는 내부 API (CRC-38 M05, O02가 부른다)
 * /internal/** 은 게이트웨이에 노출하지 않는다. 회원 ID는 헤더가 아니라 경로로 받는다 (InternalV1CrewController와 같은 방식)
 * 주문은 받은 값을 복사해 저장하므로, 뒤에 주소록을 고쳐도 이미 낸 주문은 바뀌지 않는다
 */
@Tag(name = "MemberAddressInternal", description = "구매자 배송지 조회 API (서비스 간 내부 호출 전용)")
@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/v1/member/store/members/{memberId}/addresses")
public class InternalV1MemberAddressController {
	private final MemberAddressQuery query;

	@GetMapping("/{addressId}")
	@Operation(summary = "구매자 배송지 조회",
		description = "주문 서비스가 구매자 ID와 배송지 ID로 받는 사람, 연락처, 우편번호, 주소, 상세 주소, 배송 요청 사항을 가져간다. "
			+ "그 회원의 배송지가 아니면 404이다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "조회 성공",
			content = @Content(examples = @ExampleObject(value = MemberAddressApiExamples.INTERNAL_FIND_SUCCESS))),
		@ApiResponse(responseCode = "404", description = "없는 배송지이거나 그 회원의 배송지가 아님",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = MemberAddressApiExamples.ADDRESS_NOT_FOUND)))
	})
	public ResponseEntity<RsData<MemberAddressDto>> findOwned(
		@Parameter(description = "구매자 회원 ID", example = "2") @PathVariable long memberId,
		@Parameter(description = "배송지 ID", example = "1") @PathVariable long addressId
	) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "배송지를 조회했습니다.", query.findOwned(memberId, addressId)));
	}
}
