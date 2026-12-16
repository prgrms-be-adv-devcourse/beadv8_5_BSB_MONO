package com.bukang.inquiry.store.dto;

import java.util.List;

import com.bukang.inquiry.store.domain.StoreDispute;
import com.bukang.inquiry.store.domain.StoreDisputeType;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Schema(description = "스토어 분쟁 접수 요청")
public record StoreDisputeCreateRequestDto(
	@Schema(description = "분쟁할 주문 상품 ID", example = "4010")
	@NotNull(message = "주문 상품을 선택해주세요.")
	@Positive(message = "주문 상품 ID는 1 이상이어야 합니다.")
	Long orderItemId,

	@Schema(description = "분쟁 종류 (RETURN_REJECTED 반품 거절 이의, NOT_RECEIVED 미수취)", example = "RETURN_REJECTED")
	@NotNull(message = "분쟁 종류를 선택해주세요.")
	StoreDisputeType type,

	@Schema(description = "구매자 진술 (1000자 이하)", example = "제품을 개봉만 했는데 사용 흔적이 있다며 반품을 거절당했습니다.")
	@NotBlank(message = "분쟁 내용을 작성해주세요.")
	@Size(max = StoreDispute.MAX_STATEMENT_LENGTH, message = "분쟁 내용은 1000자 이하로 작성해주세요.")
	String statement,

	@Schema(description = "증빙 파일 ID (최대 5개, 파일 서비스에 DISPUTE_EVIDENCE로 올리고 업로드 확인을 마친 파일)",
		example = "[31, 32]")
	@Size(max = StoreDispute.MAX_EVIDENCE_FILES, message = "증빙 파일은 5개까지 올릴 수 있습니다.")
	List<@NotNull(message = "증빙 파일 ID를 입력해주세요.") @Positive(message = "증빙 파일 ID는 1 이상이어야 합니다.") Long> evidenceFileIds
) {
}
