package com.bukang.order.store.in;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bukang.common.global.rsdata.RsData;
import com.bukang.common.shared.member.web.LoginMemberId;
import com.bukang.order.store.app.StoreBuyNowFacade;
import com.bukang.order.store.dto.StoreBuyNowPreviewDto;
import com.bukang.order.store.dto.StoreBuyNowRequestDto;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "StoreBuyNow", description = "스토어 바로 구매 미리보기 API")
@RestController
@RequestMapping("/api/v1/order/store/buy-now")
@RequiredArgsConstructor
public class ApiV1StoreBuyNowController {
	private final StoreBuyNowFacade facade;

	@PostMapping("/preview")
	@Operation(summary = "스토어 바로 구매 미리보기",
		description = "선택한 상품·옵션의 현재 가격과 구매 가능 여부를 장바구니 정리나 재고 선점 없이 확인한다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "선택 상품의 가격과 구매 가능 여부 조회",
			content = @Content(examples = @ExampleObject(value = StoreBuyNowApiExamples.PREVIEW_SUCCESS))),
		@ApiResponse(responseCode = "400", description = "회원 ID 또는 요청 본문 오류",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "회원 ID 오류", value = StoreCartApiExamples.INVALID_MEMBER_ID),
				@ExampleObject(name = "요청 본문 형식 오류", value = StoreCartApiExamples.INVALID_BODY)
			})),
		@ApiResponse(responseCode = "401", description = "로그인 필요",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreCartApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "503", description = "스토어 상품 조회 실패",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreCartApiExamples.PRODUCT_UNAVAILABLE)))
	})
	public RsData<StoreBuyNowPreviewDto> preview(
		@LoginMemberId long memberId, @Valid @RequestBody StoreBuyNowRequestDto request
	) {
		return RsData.of(HttpStatus.OK, "바로 구매 상품을 조회했습니다.", facade.preview(request));
	}
}
