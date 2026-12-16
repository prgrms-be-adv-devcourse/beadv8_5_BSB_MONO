package com.bukang.inquiry.store.in;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.bukang.common.global.rsdata.RsData;
import com.bukang.common.shared.member.web.LoginMemberId;
import com.bukang.inquiry.store.app.StoreDisputeFacade;
import com.bukang.inquiry.store.domain.StoreDisputeStatus;
import com.bukang.inquiry.store.dto.StoreDisputeCreateRequestDto;
import com.bukang.inquiry.store.dto.StoreDisputeDecisionRequestDto;
import com.bukang.inquiry.store.dto.StoreDisputeDto;
import com.bukang.inquiry.store.dto.StoreDisputeSellerResponseRequestDto;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "StoreDispute", description = "스토어 반품 거절 이의·미수취 분쟁 API (구매자 접수, 판매자 소명, 관리자 판단)")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/inquiry/store")
public class ApiV1StoreDisputeController {
	private final StoreDisputeFacade storeDisputeFacade;

	@PostMapping("/disputes")
	@Operation(summary = "분쟁 접수",
		description = "구매자가 자기 주문 상품에 반품 거절 이의(RETURN_REJECTED) 또는 미수취(NOT_RECEIVED)를 접수한다. "
			+ "반품 거절 이의는 판매자가 반품을 거절한 주문 상품만, 미수취는 배송이 시작된 주문 상품만 받는다. "
			+ "같은 주문 상품·종류는 한 번만 접수한다. 접수하면 판매자에게 소명 요청 알림을 보낸다.")
	@ApiResponses({
		@ApiResponse(responseCode = "201", description = "접수 성공",
			content = @Content(examples = @ExampleObject(value = StoreDisputeApiExamples.CREATE_SUCCESS))),
		@ApiResponse(responseCode = "400", description = "입력값 검증 실패",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreDisputeApiExamples.INVALID_INPUT))),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreDisputeApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "404", description = "주문 상품이 없거나 내 주문 상품이 아님",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreDisputeApiExamples.ORDER_ITEM_NOT_FOUND))),
		@ApiResponse(responseCode = "409", description = "접수할 수 없는 상태이거나 이미 접수함",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "접수 조건 아님", value = StoreDisputeApiExamples.NOT_ALLOWED),
				@ExampleObject(name = "이미 접수함", value = StoreDisputeApiExamples.DUPLICATE)
			})),
		@ApiResponse(responseCode = "503", description = "주문 서비스에 연결하지 못함",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreDisputeApiExamples.ORDER_UNAVAILABLE)))
	})
	public ResponseEntity<RsData<StoreDisputeDto>> create(
		@LoginMemberId long memberId,
		@Valid @RequestBody StoreDisputeCreateRequestDto request
	) {
		return ResponseEntity.status(HttpStatus.CREATED)
			.body(RsData.of(HttpStatus.CREATED, "분쟁을 접수했습니다.", storeDisputeFacade.create(memberId, request)));
	}

	@GetMapping("/disputes/me")
	@Operation(summary = "내가 접수한 분쟁 목록", description = "X-Member-Id 헤더의 회원이 접수한 분쟁을 최신순으로 돌려준다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "조회 성공",
			content = @Content(examples = @ExampleObject(value = StoreDisputeApiExamples.LIST_SUCCESS))),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreDisputeApiExamples.LOGIN_REQUIRED)))
	})
	public ResponseEntity<RsData<List<StoreDisputeDto>>> findMine(@LoginMemberId long memberId) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "분쟁 목록을 조회했습니다.", storeDisputeFacade.findMine(memberId)));
	}

	@GetMapping("/disputes/{disputeId}")
	@Operation(summary = "분쟁 상세",
		description = "구매자 본인, 그 판매자, 관리자만 볼 수 있다. 진술·증빙·판단을 담는다. 볼 수 없는 분쟁은 없는 분쟁처럼 404다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "조회 성공",
			content = @Content(examples = @ExampleObject(value = StoreDisputeApiExamples.FIND_SUCCESS))),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreDisputeApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "404", description = "분쟁이 없거나 볼 수 없음",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreDisputeApiExamples.DISPUTE_NOT_FOUND)))
	})
	public ResponseEntity<RsData<StoreDisputeDto>> findOne(
		@LoginMemberId long memberId,
		@Parameter(description = "분쟁 ID", example = "1") @PathVariable long disputeId
	) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "분쟁을 조회했습니다.", storeDisputeFacade.findOne(memberId, disputeId)));
	}

	@GetMapping("/seller/disputes")
	@Operation(summary = "판매자에게 접수된 분쟁 목록", description = "X-Member-Id 헤더의 판매자 주문 상품에 접수된 분쟁을 최신순으로 돌려준다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "조회 성공",
			content = @Content(examples = @ExampleObject(value = StoreDisputeApiExamples.LIST_SUCCESS))),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreDisputeApiExamples.LOGIN_REQUIRED)))
	})
	public ResponseEntity<RsData<List<StoreDisputeDto>>> findForSeller(@LoginMemberId long memberId) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "분쟁 목록을 조회했습니다.", storeDisputeFacade.findForSeller(memberId)));
	}

	@PostMapping("/seller/disputes/{disputeId}/response")
	@Operation(summary = "판매자 소명",
		description = "그 분쟁의 판매자가 판단 전에 한 번 소명과 증빙을 남긴다. 남의 분쟁은 없는 분쟁처럼 404다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "소명 성공",
			content = @Content(examples = @ExampleObject(value = StoreDisputeApiExamples.RESPOND_SUCCESS))),
		@ApiResponse(responseCode = "400", description = "입력값 검증 실패",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreDisputeApiExamples.RESPOND_INVALID_INPUT))),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreDisputeApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "404", description = "분쟁이 없거나 내 분쟁이 아님",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreDisputeApiExamples.DISPUTE_NOT_FOUND))),
		@ApiResponse(responseCode = "409", description = "이미 소명했거나 판단이 끝남",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreDisputeApiExamples.STATE_CONFLICT)))
	})
	public ResponseEntity<RsData<StoreDisputeDto>> respondBySeller(
		@LoginMemberId long memberId,
		@Parameter(description = "분쟁 ID", example = "1") @PathVariable long disputeId,
		@Valid @RequestBody StoreDisputeSellerResponseRequestDto request
	) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "분쟁에 소명했습니다.",
				storeDisputeFacade.respondBySeller(memberId, disputeId, request)));
	}

	@GetMapping("/admin/disputes")
	@Operation(summary = "관리자 분쟁 목록", description = "관리자가 모든 분쟁을 최신순으로 본다. status로 거를 수 있다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "조회 성공",
			content = @Content(examples = @ExampleObject(value = StoreDisputeApiExamples.LIST_SUCCESS))),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreDisputeApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "403", description = "관리자가 아님",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreDisputeApiExamples.ADMIN_FORBIDDEN)))
	})
	public ResponseEntity<RsData<List<StoreDisputeDto>>> findForAdmin(
		@LoginMemberId long memberId,
		@Parameter(description = "진행 상태로 거르기. 비우면 전체", example = "SUBMITTED")
		@RequestParam(required = false) StoreDisputeStatus status
	) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "분쟁 목록을 조회했습니다.", storeDisputeFacade.findForAdmin(memberId, status)));
	}

	@PostMapping("/admin/disputes/{disputeId}/decision")
	@Operation(summary = "관리자 판단",
		description = "관리자가 환불(REFUND, 금액 필수) 또는 기각(DISMISS)과 사유를 한 번 정한다. 판매자 소명이 없어도 판단할 수 있다. "
			+ "환불 판단은 금액만 정하고 환불 상태를 PENDING으로 둔다. 실제 환불은 수동 환불이 따로 한다. 구매자·판매자에게 알린다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "판단 성공",
			content = @Content(examples = @ExampleObject(value = StoreDisputeApiExamples.DECIDE_SUCCESS))),
		@ApiResponse(responseCode = "400", description = "입력값 검증 실패 또는 환불 금액이 범위를 벗어남",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "입력값 검증 실패", value = StoreDisputeApiExamples.DECIDE_INVALID_INPUT),
				@ExampleObject(name = "환불 금액 범위", value = StoreDisputeApiExamples.REFUND_AMOUNT_INVALID)
			})),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreDisputeApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "403", description = "관리자가 아님",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreDisputeApiExamples.ADMIN_FORBIDDEN))),
		@ApiResponse(responseCode = "404", description = "분쟁이 없음",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreDisputeApiExamples.DISPUTE_NOT_FOUND))),
		@ApiResponse(responseCode = "409", description = "이미 판단이 끝남",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreDisputeApiExamples.STATE_CONFLICT)))
	})
	public ResponseEntity<RsData<StoreDisputeDto>> decide(
		@LoginMemberId long memberId,
		@Parameter(description = "분쟁 ID", example = "1") @PathVariable long disputeId,
		@Valid @RequestBody StoreDisputeDecisionRequestDto request
	) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "분쟁을 판단했습니다.", storeDisputeFacade.decide(memberId, disputeId, request)));
	}
}
