package com.bukang.member.store.in;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bukang.common.global.rsdata.RsData;
import com.bukang.common.shared.member.web.LoginMemberId;
import com.bukang.member.store.app.StoreSellerFacade;
import com.bukang.member.store.dto.StoreSellerApplicationDto;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;

@Tag(name = "AdminStoreSeller", description = "스토어 입점 신청 승인 대상 조회 API (관리자 전용)")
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
}
