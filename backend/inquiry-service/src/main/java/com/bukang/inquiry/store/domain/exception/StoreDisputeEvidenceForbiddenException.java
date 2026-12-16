package com.bukang.inquiry.store.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 본인이 올리지 않은 파일을 분쟁 증빙으로 첨부하려 할 때 403
public class StoreDisputeEvidenceForbiddenException extends BusinessException {
	public StoreDisputeEvidenceForbiddenException() {
		super(HttpStatus.FORBIDDEN, "STORE_DISPUTE_EVIDENCE_FORBIDDEN", "본인이 올린 증빙 파일만 첨부할 수 있습니다.");
	}
}
