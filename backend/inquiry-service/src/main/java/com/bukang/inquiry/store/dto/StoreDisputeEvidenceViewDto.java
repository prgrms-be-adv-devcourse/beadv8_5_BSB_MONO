package com.bukang.inquiry.store.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 스토어 분쟁 증빙 보기 주소 (CRC-102). 당사자·관리자 확인을 마친 뒤 file-service에서 30분 유효 주소를 대리 발급한다
 */
@Schema(description = "스토어 분쟁 증빙 보기 주소")
public record StoreDisputeEvidenceViewDto(
	@Schema(description = "증빙 파일 ID", example = "31")
	long fileId,
	@Schema(description = "30분 뒤 만료되는 presigned GET 보기 주소",
		example = "https://crewrun-file.s3.ap-northeast-2.amazonaws.com/prod/files/evidence.png?X-Amz-Expires=1800")
	String url
) {
}
