package com.bukang.inquiry.store.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 없거나 삭제된 증빙 파일, 또는 이 분쟁에 첨부되지 않은 증빙 파일일 때 404
public class StoreDisputeEvidenceNotFoundException extends BusinessException {
	public StoreDisputeEvidenceNotFoundException() {
		super(HttpStatus.NOT_FOUND, "STORE_DISPUTE_EVIDENCE_NOT_FOUND", "증빙 파일을 찾을 수 없습니다.");
	}
}
