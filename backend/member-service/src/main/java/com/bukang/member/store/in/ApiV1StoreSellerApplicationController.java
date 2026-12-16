package com.bukang.member.store.in;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bukang.common.global.rsdata.RsData;
import com.bukang.common.shared.member.web.LoginMemberId;
import com.bukang.member.store.app.StoreSellerFacade;
import com.bukang.member.store.dto.StoreSellerApplicationDto;
import com.bukang.member.store.dto.StoreSellerApplyRequestDto;
import com.bukang.member.store.dto.StoreSellerPayoutAccountChangeRequestDto;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "StoreSeller", description = "스토어 입점 신청, 내 신청 조회, 사업자 상태 재조회 API")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/member/store/seller-applications")
public class ApiV1StoreSellerApplicationController {
	private final StoreSellerFacade storeSellerFacade;

	@PostMapping
	@Operation(summary = "스토어 입점 신청",
		description = "X-Member-Id 헤더의 회원이 사업자등록번호, 통신판매업 신고번호, 정산 계좌로 스토어 입점을 신청한다. "
			+ "대회 판매자도 스토어는 따로 신청한다. 국세청에 사업자 상태를 물어 정상이면 심사 대기(PENDING), "
			+ "미존재·휴업·폐업이면 심사 없이 끝난 신청(INELIGIBLE)으로 저장한다. "
			+ "국세청이 답하지 않으면 심사 대기로 두고 조회 실패 코드를 남겨, 재조회 API로 다시 묻게 한다. "
			+ "정산 계좌 예금주도 은행에 물어 payoutAccountStatus로 남기고, 확인됨이 아니면 정산 보류 알림을 보낸다(신청은 막지 않음). "
			+ "심사 대기·승인 신청이 있으면 막는다.")
	@ApiResponses({
		@ApiResponse(responseCode = "201", description = "신청 성공 (사업자 상태는 businessStatus로 구분)",
			content = @Content(examples = {
				@ExampleObject(name = "정상 사업자", value = StoreSellerApiExamples.APPLY_SUCCESS),
				@ExampleObject(name = "국세청 조회 실패 (재조회 가능)", value = StoreSellerApiExamples.APPLY_LOOKUP_FAILED),
				@ExampleObject(name = "폐업 사업자 (부적격으로 종료)", value = StoreSellerApiExamples.APPLY_INELIGIBLE)
			})),
		@ApiResponse(responseCode = "400", description = "입력값 검증 실패(사업자등록번호 형식 등) 또는 요청 본문 형식 오류",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "입력값 검증 실패", value = StoreSellerApiExamples.APPLY_INVALID_INPUT),
				@ExampleObject(name = "요청 본문 형식 오류", value = StoreSellerApiExamples.INVALID_BODY)
			})),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "404", description = "헤더의 회원이 없거나 탈퇴함",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.MEMBER_NOT_FOUND))),
		@ApiResponse(responseCode = "409", description = "심사 대기 또는 승인된 스토어 입점 신청이 있음",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.ALREADY_APPLIED))),
		@ApiResponse(responseCode = "429", description = "정산 계좌 확인 하루 횟수 초과",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.ACCOUNT_VERIFY_TOO_MANY)))
	})
	public ResponseEntity<RsData<StoreSellerApplicationDto>> apply(
		@LoginMemberId long memberId,
		@Valid @RequestBody StoreSellerApplyRequestDto request
	) {
		return ResponseEntity.status(HttpStatus.CREATED)
			.body(RsData.of(HttpStatus.CREATED, "스토어 입점을 신청했습니다.", storeSellerFacade.apply(memberId, request)));
	}

	@GetMapping("/me")
	@Operation(summary = "내 스토어 입점 신청 조회",
		description = "X-Member-Id 헤더의 회원의 가장 최근 스토어 입점 신청을 조회한다. 반려됐으면 반려 사유도 담는다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "조회 성공",
			content = @Content(examples = @ExampleObject(value = StoreSellerApiExamples.FIND_MINE_SUCCESS))),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "404", description = "스토어 입점 신청 없음",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.APPLICATION_NOT_FOUND)))
	})
	public ResponseEntity<RsData<StoreSellerApplicationDto>> findMine(@LoginMemberId long memberId) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "스토어 입점 신청을 조회했습니다.", storeSellerFacade.findMine(memberId)));
	}

	@PostMapping("/{applicationId}/business-status-check")
	@Operation(summary = "사업자 상태 재조회",
		description = "국세청 조회에 실패해 심사 대기로 남은 내 신청의 사업자 상태를 다시 묻는다. "
			+ "정상이면 승인 대상이 되고, 미존재·휴업·폐업이면 신청이 끝나며, 또 실패하면 실패 코드를 바꿔 남긴다. "
			+ "남의 신청은 없는 신청처럼 404로 답한다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "재조회 성공 (결과는 businessStatus로 구분)",
			content = @Content(examples = @ExampleObject(value = StoreSellerApiExamples.RECHECK_SUCCESS))),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "404", description = "신청이 없거나 내 신청이 아님",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.APPLICATION_NOT_FOUND))),
		@ApiResponse(responseCode = "409", description = "조회 실패로 남은 심사 대기 신청이 아님",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.RECHECK_NOT_ALLOWED)))
	})
	public ResponseEntity<RsData<StoreSellerApplicationDto>> recheckBusiness(
		@LoginMemberId long memberId,
		@PathVariable long applicationId
	) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "사업자 상태를 다시 조회했습니다.",
				storeSellerFacade.recheckBusiness(memberId, applicationId)));
	}

	@PostMapping("/{applicationId}/payout-account-check")
	@Operation(summary = "정산 계좌 재확인",
		description = "은행 조회에 실패했거나 확인 전인 내 진행 중 신청의 정산 계좌 예금주를 다시 확인한다. "
			+ "예금주가 대표자 또는 상호와 같으면 VERIFIED, 다르면 MISMATCH, 또 닿지 못하면 LOOKUP_FAILED로 남긴다. "
			+ "확인됨이 아니면 정산 보류 알림을 보낸다. 남의 신청은 없는 신청처럼 404로 답한다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "재확인 성공 (결과는 payoutAccountStatus로 구분)",
			content = @Content(examples = @ExampleObject(
				value = StoreSellerApiExamples.PAYOUT_ACCOUNT_RECHECK_SUCCESS))),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "404", description = "신청이 없거나 내 신청이 아님",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.APPLICATION_NOT_FOUND))),
		@ApiResponse(responseCode = "409", description = "조회 실패·확인 전인 진행 중 신청이 아님",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.PAYOUT_ACCOUNT_RECHECK_NOT_ALLOWED))),
		@ApiResponse(responseCode = "429", description = "정산 계좌 확인 하루 횟수 초과",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.ACCOUNT_VERIFY_TOO_MANY)))
	})
	public ResponseEntity<RsData<StoreSellerApplicationDto>> recheckPayoutAccount(
		@LoginMemberId long memberId,
		@PathVariable long applicationId
	) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "정산 계좌를 다시 확인했습니다.",
				storeSellerFacade.recheckPayoutAccount(memberId, applicationId)));
	}

	@PutMapping("/{applicationId}/payout-account")
	@Operation(summary = "정산 계좌 바꾸기",
		description = "내 심사 대기·승인된 신청의 정산 계좌를 바꾸고 예금주를 은행에 다시 확인한다. "
			+ "예금주가 대표자 또는 상호와 같으면 VERIFIED가 되어 지급 보류가 풀린다. 불일치(MISMATCH)를 푸는 길이다. "
			+ "확인됨이 아니면 정산 보류 알림을 보낸다. 남의 신청은 없는 신청처럼 404로 답한다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "계좌 바꾸기 성공 (결과는 payoutAccountStatus로 구분)",
			content = @Content(examples = @ExampleObject(
				value = StoreSellerApiExamples.PAYOUT_ACCOUNT_CHANGE_SUCCESS))),
		@ApiResponse(responseCode = "400", description = "입력값 검증 실패 또는 요청 본문 형식 오류",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "입력값 검증 실패", value = StoreSellerApiExamples.PAYOUT_ACCOUNT_INVALID_INPUT),
				@ExampleObject(name = "요청 본문 형식 오류", value = StoreSellerApiExamples.INVALID_BODY)
			})),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "404", description = "신청이 없거나 내 신청이 아님",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.APPLICATION_NOT_FOUND))),
		@ApiResponse(responseCode = "409", description = "심사 대기·승인된 신청이 아님",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.PAYOUT_ACCOUNT_CHANGE_NOT_ALLOWED))),
		@ApiResponse(responseCode = "429", description = "정산 계좌 확인 하루 횟수 초과",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.ACCOUNT_VERIFY_TOO_MANY)))
	})
	public ResponseEntity<RsData<StoreSellerApplicationDto>> changePayoutAccount(
		@LoginMemberId long memberId,
		@PathVariable long applicationId,
		@Valid @RequestBody StoreSellerPayoutAccountChangeRequestDto request
	) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "정산 계좌를 바꿨습니다.",
				storeSellerFacade.changePayoutAccount(memberId, applicationId, request)));
	}
}
