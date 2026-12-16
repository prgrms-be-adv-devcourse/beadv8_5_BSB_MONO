package com.bukang.order.store.in;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bukang.common.global.rsdata.RsData;
import com.bukang.common.shared.member.web.LoginMemberId;
import com.bukang.order.store.app.StoreCartFacade;
import com.bukang.order.store.dto.StoreCartAddItemResult;
import com.bukang.order.store.dto.StoreCartDto;
import com.bukang.order.store.dto.StoreCartItemAddRequestDto;
import com.bukang.order.store.dto.StoreCartItemAddedDto;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "StoreCart", description = "스토어 장바구니 조회, 상품 담기 API")
@RestController
@RequestMapping("/api/v1/order/store/cart")
@RequiredArgsConstructor
public class ApiV1StoreCartController {
	private final StoreCartFacade facade;

	@GetMapping
	@Operation(summary = "내 스토어 장바구니 조회",
		description = "장바구니 항목의 현재 가격, 구매 가능 수량과 구매 불가 사유를 조회한다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "장바구니 조회 성공",
			content = @Content(examples = @ExampleObject(value = StoreCartApiExamples.FIND_SUCCESS))),
		@ApiResponse(responseCode = "400", description = "회원 ID 오류",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreCartApiExamples.INVALID_MEMBER_ID))),
		@ApiResponse(responseCode = "401", description = "로그인 필요",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreCartApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "503", description = "스토어 상품 조회 실패",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreCartApiExamples.PRODUCT_UNAVAILABLE)))
	})
	public RsData<StoreCartDto> findCart(@LoginMemberId long memberId) {
		return RsData.of(HttpStatus.OK, "스토어 장바구니를 조회했습니다.", facade.findCart(memberId));
	}

	@PostMapping("/items")
	@Operation(summary = "스토어 장바구니 담기", description = "상품과 옵션을 담거나 이미 담긴 항목의 수량을 설정한다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "기존 항목 수량 설정",
			content = @Content(examples = @ExampleObject(value = StoreCartApiExamples.ITEM_UPDATED))),
		@ApiResponse(responseCode = "201", description = "새 항목 담기 성공",
			content = @Content(examples = @ExampleObject(value = StoreCartApiExamples.ITEM_CREATED))),
		@ApiResponse(responseCode = "400", description = "회원 ID 또는 요청 본문 오류",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "회원 ID 오류", value = StoreCartApiExamples.INVALID_MEMBER_ID),
				@ExampleObject(name = "요청 본문 형식 오류", value = StoreCartApiExamples.INVALID_BODY)
			})),
		@ApiResponse(responseCode = "401", description = "로그인 필요",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreCartApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "409", description = "장바구니 항목 한도 초과",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreCartApiExamples.ITEM_LIMIT)))
	})
	public ResponseEntity<RsData<StoreCartItemAddedDto>> addItem(
		@LoginMemberId long memberId, @Valid @RequestBody StoreCartItemAddRequestDto request
	) {
		StoreCartAddItemResult result = facade.addItem(request, memberId);
		HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
		return ResponseEntity.status(status).body(RsData.of(status, "스토어 장바구니에 담았습니다.", result.item()));
	}
}
