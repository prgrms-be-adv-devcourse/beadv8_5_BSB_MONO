package com.bukang.inquiry.store.dto;

import java.util.List;

import com.bukang.inquiry.store.domain.StoreDispute;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

@Schema(description = "스토어 분쟁 판매자 소명 요청")
public record StoreDisputeSellerResponseRequestDto(
	@Schema(description = "판매자 소명 (1000자 이하)", example = "반송된 제품에 착용 흔적이 있어 반품을 거절했습니다. 사진을 첨부합니다.")
	@NotBlank(message = "소명 내용을 작성해주세요.")
	@Size(max = StoreDispute.MAX_STATEMENT_LENGTH, message = "소명 내용은 1000자 이하로 작성해주세요.")
	String statement,

	@Schema(description = "증빙 파일 ID (최대 5개, 파일 서비스에 DISPUTE_EVIDENCE로 올리고 업로드 확인을 마친 파일)",
		example = "[41]")
	@Size(max = StoreDispute.MAX_EVIDENCE_FILES, message = "증빙 파일은 5개까지 올릴 수 있습니다.")
	List<@NotNull(message = "증빙 파일 ID를 입력해주세요.") @Positive(message = "증빙 파일 ID는 1 이상이어야 합니다.") Long> evidenceFileIds
) {
}
