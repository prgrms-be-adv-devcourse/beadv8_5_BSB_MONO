package com.bukang.cash.in;

import java.time.LocalDateTime;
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

import com.bukang.cash.app.AdminCashFacade;
import com.bukang.cash.dto.PageDto;
import com.bukang.cash.dto.charge.ChargeReviewDto;
import com.bukang.cash.dto.charge.UnresolvedChargeDto;
import com.bukang.cash.dto.charge.UnresolvedChargeResolveRequestDto;
import com.bukang.cash.dto.charge.UnresolvedChargeResolveResponseDto;
import com.bukang.common.global.rsdata.RsData;
import com.bukang.common.shared.member.web.LoginMemberId;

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

@Tag(name = "AdminCash", description = "관리자 고액 충전 확인, 결과 확인 필요 충전 API (관리자 전용)")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/cash/admin")
public class ApiV1AdminCashController {
	private final AdminCashFacade adminCashFacade;

	@GetMapping("/charge-reviews")
	@Operation(summary = "고액 충전 확인 목록 조회 (관리자)",
		description = "가입 후 24시간 안에 완료된 충전 합계가 50만 원을 넘어 검토 표시가 붙은 충전을, 표시된 충전의 완료 시각 최신순으로 "
			+ "돌려준다. 표시는 회원마다 한 건이라 한 줄이 회원 한 명이다. 페이지 번호·크기가 범위 밖이면 가까운 값(0, 1~100)으로 맞춘다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "조회 성공 (표시된 충전이 없으면 빈 목록)",
			content = @Content(examples = {
				@ExampleObject(name = "표시 있음", value = AdminCashApiExamples.CHARGE_REVIEWS_SUCCESS),
				@ExampleObject(name = "표시 없음", value = AdminCashApiExamples.CHARGE_REVIEWS_EMPTY)
			})),
		@ApiResponse(responseCode = "400", description = "페이지 값 형식 오류 또는 회원 ID가 0 이하",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "값 형식 오류", value = CashApiExamples.INVALID_VALUE_TYPE),
				@ExampleObject(name = "회원 ID가 0 이하", value = CashApiExamples.INVALID_MEMBER_ID)
			})),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = CashApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "403", description = "관리자가 아님",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = AdminCashApiExamples.NOT_ADMIN))),
		@ApiResponse(responseCode = "503", description = "회원 서비스에 관리자 여부를 묻지 못함",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = AdminCashApiExamples.MEMBER_SERVICE_UNAVAILABLE)))
	})
	public ResponseEntity<RsData<PageDto<ChargeReviewDto>>> getChargeReviews(
		@LoginMemberId long memberId,
		@Parameter(description = "페이지 번호 (0부터, 음수면 0으로 본다)", example = "0")
		@RequestParam(defaultValue = "0") int page,
		@Parameter(description = "페이지 크기 (1~100, 범위 밖이면 가까운 값으로 맞춘다)", example = "20")
		@RequestParam(defaultValue = "20") int size
	) {
		return ResponseEntity.ok(RsData.of(HttpStatus.OK, "고액 충전 확인 목록을 조회했습니다.",
			adminCashFacade.findChargeReviews(memberId, page, size)));
	}

	@GetMapping("/unresolved-charges")
	@Operation(summary = "결과 확인 필요 충전 목록 조회 (관리자)",
		description = "30분 넘게 결과를 몰라 슬랙으로 알림이 갔고 아직 정리되지 않은 충전을 먼저 알린 순으로 돌려준다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "조회 성공 (없으면 빈 목록)",
			content = @Content(examples = @ExampleObject(value = AdminCashApiExamples.UNRESOLVED_CHARGES_SUCCESS))),
		@ApiResponse(responseCode = "400", description = "회원 ID가 0 이하",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = CashApiExamples.INVALID_MEMBER_ID))),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = CashApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "403", description = "관리자가 아님",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = AdminCashApiExamples.NOT_ADMIN))),
		@ApiResponse(responseCode = "503", description = "회원 서비스에 관리자 여부를 묻지 못함",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = AdminCashApiExamples.MEMBER_SERVICE_UNAVAILABLE)))
	})
	public ResponseEntity<RsData<List<UnresolvedChargeDto>>> getUnresolvedCharges(@LoginMemberId long memberId) {
		return ResponseEntity.ok(RsData.of(HttpStatus.OK, "결과 확인 필요 충전 목록을 조회했습니다.",
			adminCashFacade.findUnresolvedCharges(memberId)));
	}

	@PostMapping("/unresolved-charges/{orderId}/resolve")
	@Operation(summary = "결과 확인 필요 충전 정리 (관리자)",
		description = "알림이 갔고 아직 결과를 모르는 충전을 담당자가 토스 관리 화면에서 본 결론대로 반영한다. "
			+ "승인됨(COMPLETED)이면 토스 결제 키를 받아 충전을 완료로 바꾸고 신청 금액을 예치금에 넣는다. "
			+ "승인 안 됨(FAILED)이면 충전을 실패로 바꾼다. 정리하면 슬랙에 정리됐다는 글이 간다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "정리 성공",
			content = @Content(examples = {
				@ExampleObject(name = "승인됨", value = AdminCashApiExamples.UNRESOLVED_CHARGE_RESOLVED_COMPLETED),
				@ExampleObject(name = "승인 안 됨", value = AdminCashApiExamples.UNRESOLVED_CHARGE_RESOLVED_FAILED)
			})),
		@ApiResponse(responseCode = "400", description = "결과 누락, 승인됨인데 결제 키 없음, 요청 본문 형식 오류, 회원 ID가 0 이하",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "결과 누락", value = AdminCashApiExamples.CHARGE_RESOLVE_RESULT_MISSING),
				@ExampleObject(name = "결제 키 없음", value = AdminCashApiExamples.CHARGE_PAYMENT_KEY_REQUIRED),
				@ExampleObject(name = "요청 본문 형식 오류", value = CashApiExamples.INVALID_BODY),
				@ExampleObject(name = "회원 ID가 0 이하", value = CashApiExamples.INVALID_MEMBER_ID)
			})),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = CashApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "403", description = "관리자가 아님",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = AdminCashApiExamples.NOT_ADMIN))),
		@ApiResponse(responseCode = "404", description = "존재하지 않는 충전",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = AdminCashApiExamples.CHARGE_NOT_FOUND))),
		@ApiResponse(responseCode = "409", description = "알림이 가지 않았거나 이미 결과가 정해진 충전",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = AdminCashApiExamples.CHARGE_NOT_ALERTED))),
		@ApiResponse(responseCode = "503", description = "회원 서비스에 관리자 여부를 묻지 못함",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = AdminCashApiExamples.MEMBER_SERVICE_UNAVAILABLE)))
	})
	public ResponseEntity<RsData<UnresolvedChargeResolveResponseDto>> resolveUnresolvedCharge(
		@LoginMemberId long memberId,
		@Parameter(description = "충전 주문 번호", example = "charge_20261211_0001") @PathVariable String orderId,
		@Valid @RequestBody UnresolvedChargeResolveRequestDto request
	) {
		return ResponseEntity.ok(RsData.of(HttpStatus.OK, "충전을 정리했습니다.",
			adminCashFacade.resolveUnresolvedCharge(memberId, orderId, request.getResult(), request.getPgPaymentKey(),
				LocalDateTime.now())));
	}
}
