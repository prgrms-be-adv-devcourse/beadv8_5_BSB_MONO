package com.bukang.inquiry.store.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 증빙 파일이 중복되었거나, 분쟁 증빙(DISPUTE_EVIDENCE) 용도가 아니거나, 연결 개수 제한을 넘겼을 때 400
public class StoreDisputeEvidenceInvalidException extends BusinessException {
	public StoreDisputeEvidenceInvalidException(String message) {
		super(HttpStatus.BAD_REQUEST, "STORE_DISPUTE_EVIDENCE_INVALID", message);
	}
}
