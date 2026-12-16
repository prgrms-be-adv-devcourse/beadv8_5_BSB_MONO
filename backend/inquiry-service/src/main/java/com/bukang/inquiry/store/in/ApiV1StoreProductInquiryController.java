package com.bukang.inquiry.store.in;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bukang.common.global.rsdata.RsData;
import com.bukang.common.shared.member.web.LoginMemberId;
import com.bukang.inquiry.dto.InquiryDto;
import com.bukang.inquiry.store.app.StoreProductInquiryFacade;
import com.bukang.inquiry.store.dto.StoreProductInquiryCreateRequestDto;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

@Tag(name = "StoreProductInquiry", description = "스토어 상품 문의 남기기 API. 수정·삭제·답변·조회는 Inquiry API를 쓴다")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/inquiry/store/products")
public class ApiV1StoreProductInquiryController {
	private final StoreProductInquiryFacade storeProductInquiryFacade;

	@PostMapping("/{productId}/inquiries")
	@Operation(summary = "스토어 상품 문의 남기기",
		description = "회원이 스토어 상품 판매자에게 비공개 문의를 남긴다. 구매하지 않아도 남길 수 있다. "
			+ "문의 종류는 STORE_PRODUCT(판매자 담당)이고, 문의한 회원·그 상품 판매자·관리자만 본다. "
			+ "판매자에게 알림을 보낸다. 답변 전 수정·삭제와 판매자 답변은 기존 문의 API(/api/v1/inquiry/inquiries/...)로 한다.")
	@ApiResponses({
		@ApiResponse(responseCode = "201", description = "문의 남기기 성공",
			content = @Content(examples = @ExampleObject(value = StoreProductInquiryApiExamples.CREATE_SUCCESS))),
		@ApiResponse(responseCode = "400", description = "입력값 검증 실패",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreProductInquiryApiExamples.INVALID_INPUT))),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음 (로그인하지 않은 요청)",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreProductInquiryApiExamples.LOGIN_REQUIRED))),
		@ApiResponse(responseCode = "404", description = "상품이 없음",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreProductInquiryApiExamples.PRODUCT_NOT_FOUND))),
		@ApiResponse(responseCode = "503", description = "상품 서비스에 연결하지 못함",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = StoreProductInquiryApiExamples.PRODUCT_UNAVAILABLE)))
	})
	public ResponseEntity<RsData<InquiryDto>> create(
		@LoginMemberId long memberId,
		@Parameter(description = "스토어 상품 ID", example = "300")
		@PathVariable @Positive(message = "상품 ID가 올바르지 않습니다.") long productId,
		@Valid @RequestBody StoreProductInquiryCreateRequestDto request
	) {
		return ResponseEntity.status(HttpStatus.CREATED)
			.body(RsData.of(HttpStatus.CREATED, "문의를 남겼습니다.",
				storeProductInquiryFacade.create(memberId, productId, request)));
	}
}
