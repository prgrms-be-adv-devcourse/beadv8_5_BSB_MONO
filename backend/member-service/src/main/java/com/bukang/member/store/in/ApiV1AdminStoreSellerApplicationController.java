package com.bukang.member.store.in;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bukang.common.global.rsdata.RsData;
import com.bukang.common.shared.member.web.LoginMemberId;
import com.bukang.member.dto.SellerRejectRequestDto;
import com.bukang.member.store.app.StoreSellerFacade;
import com.bukang.member.store.dto.StoreSellerApplicationDto;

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

@Tag(name = "AdminStoreSeller", description = "스토어 입점 신청 승인 대상 조회, 승인, 반려 API (관리자 전용)")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/member/admin/store/seller-applications")
public class ApiV1AdminStoreSellerApplicationController {
	private final StoreSellerFacade storeSellerFacade;

	@GetMapping
	@Operation(summary = "승인 대상 스토어 입점 신청 목록",
		description = "심사 대기이면서 국세청이 정상 사업자라고 답한 신청만 먼저 신청한 순서로 돌려준다. "
			+ "조회 실패·부적격 신청은 나오지 않는다. 관리자만 볼 수 있다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "조회 성공",
			content = @Content(examples = @ExampleObject(value = StoreSellerApiExamples.REVIEW_TARGETS_SUCCESS))),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "403", description = "관리자가 아님",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.NOT_ADMIN))),
		@ApiResponse(responseCode = "404", description = "헤더의 회원이 없거나 탈퇴함",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.MEMBER_NOT_FOUND)))
	})
	public ResponseEntity<RsData<List<StoreSellerApplicationDto>>> findReviewTargets(@LoginMemberId long adminId) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "승인 대상 스토어 입점 신청을 조회했습니다.",
				storeSellerFacade.findReviewTargets(adminId)));
	}

	@PostMapping("/{applicationId}/approval")
	@Operation(summary = "스토어 입점 신청 승인",
		description = "관리자가 대기 중이면서 국세청이 정상 사업자라고 답한 신청을 승인한다. "
			+ "승인되면 그 회원은 스토어 판매자가 된다(대회 판매자와 따로 판정).")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "승인 성공",
			content = @Content(examples = @ExampleObject(value = StoreSellerApiExamples.APPROVE_SUCCESS))),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "403", description = "관리자가 아님",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.NOT_ADMIN))),
		@ApiResponse(responseCode = "404", description = "헤더의 회원 또는 입점 신청이 없거나, 신청자가 탈퇴함",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "입점 신청 없음", value = StoreSellerApiExamples.APPLICATION_NOT_FOUND),
				@ExampleObject(name = "회원 없음", value = StoreSellerApiExamples.MEMBER_NOT_FOUND)
			})),
		@ApiResponse(responseCode = "409", description = "이미 심사했거나 정상 사업자가 아닌 신청",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "이미 심사함", value = StoreSellerApiExamples.ALREADY_REVIEWED),
				@ExampleObject(name = "정상 사업자 아님", value = StoreSellerApiExamples.NOT_NORMAL_BUSINESS)
			}))
	})
	public ResponseEntity<RsData<StoreSellerApplicationDto>> approve(
		@LoginMemberId long adminId,
		@Parameter(description = "스토어 입점 신청 ID", example = "1") @PathVariable long applicationId
	) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "스토어 입점 신청을 승인했습니다.",
				storeSellerFacade.approve(adminId, applicationId)));
	}

	@PostMapping("/{applicationId}/rejection")
	@Operation(summary = "스토어 입점 신청 반려",
		description = "관리자가 대기 중인 신청을 사유와 함께 반려한다. 사유는 신청자가 내 신청 조회로 본다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "반려 성공",
			content = @Content(examples = @ExampleObject(value = StoreSellerApiExamples.REJECT_SUCCESS))),
		@ApiResponse(responseCode = "400", description = "입력값 검증 실패 또는 요청 본문 형식 오류",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "입력값 검증 실패", value = StoreSellerApiExamples.REJECT_INVALID_INPUT),
				@ExampleObject(name = "요청 본문 형식 오류", value = StoreSellerApiExamples.INVALID_BODY)
			})),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "403", description = "관리자가 아님",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.NOT_ADMIN))),
		@ApiResponse(responseCode = "404", description = "헤더의 회원 또는 입점 신청이 없음",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "입점 신청 없음", value = StoreSellerApiExamples.APPLICATION_NOT_FOUND),
				@ExampleObject(name = "회원 없음", value = StoreSellerApiExamples.MEMBER_NOT_FOUND)
			})),
		@ApiResponse(responseCode = "409", description = "이미 심사했거나 끝난 신청",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreSellerApiExamples.ALREADY_REVIEWED)))
	})
	public ResponseEntity<RsData<StoreSellerApplicationDto>> reject(
		@LoginMemberId long adminId,
		@Parameter(description = "스토어 입점 신청 ID", example = "1") @PathVariable long applicationId,
		@Valid @RequestBody SellerRejectRequestDto request
	) {
		return ResponseEntity.ok()
			.body(RsData.of(HttpStatus.OK, "스토어 입점 신청을 반려했습니다.",
				storeSellerFacade.reject(adminId, applicationId, request.getReason())));
	}
}
