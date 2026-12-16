package com.bukang.member.store.in;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bukang.common.global.rsdata.RsData;
import com.bukang.member.store.app.StoreSellerFacade;
import com.bukang.member.store.dto.StoreSellerStatusDto;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

// 게이트웨이는 /internal/**을 밖으로 열지 않는다. 서비스끼리만 부른다 (CRC-35 M02)
@Tag(name = "InternalStoreSeller", description = "스토어 판매자 상태 내부 조회 API (서비스 간 호출 전용)")
@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/v1/member")
public class InternalV1StoreSellerController {
	private final StoreSellerFacade storeSellerFacade;

	@GetMapping("/members/{memberId}/store-seller")
	@Operation(summary = "회원의 스토어 판매자 상태 조회",
		description = "상품 서비스가 스토어 상품을 등록·수정할 때마다 불러 판매할 수 있는지(sellable) 확인한다. "
			+ "정산 서비스는 지급 전에 불러 정산금을 보낼 수 있는지(payable)와 보류 사유(payoutHoldReason)를 본다. "
			+ "토큰에 넣지 않고 매번 물어 승인·정지가 바로 반영된다. 대회 판매자 승인은 보지 않는다. "
			+ "신청한 적이 없으면 applicationId·status가 null이고 sellable이 false다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "조회 성공",
			content = @Content(examples = {
				@ExampleObject(name = "승인된 스토어 판매자", value = StoreSellerApiExamples.STATUS_SELLABLE),
				@ExampleObject(name = "심사 중", value = StoreSellerApiExamples.STATUS_PENDING),
				@ExampleObject(name = "신청 없음", value = StoreSellerApiExamples.STATUS_NONE)
			})),
		@ApiResponse(responseCode = "404", description = "존재하지 않거나 탈퇴한 회원",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.MEMBER_NOT_FOUND)))
	})
	public ResponseEntity<RsData<StoreSellerStatusDto>> findSellerStatus(
		@Parameter(description = "회원 ID", example = "7") @PathVariable long memberId
	) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "스토어 판매자 상태를 조회했습니다.",
				storeSellerFacade.findSellerStatus(memberId)));
	}
}
