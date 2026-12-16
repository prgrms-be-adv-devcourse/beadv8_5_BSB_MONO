package com.bukang.inquiry.store.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

// 업로드 확인 전이거나 이미 다른 대상에 연결된 파일을 증빙으로 첨부하려 할 때 409
public class StoreDisputeEvidenceConflictException extends BusinessException {
	public StoreDisputeEvidenceConflictException() {
		super(HttpStatus.CONFLICT, "STORE_DISPUTE_EVIDENCE_CONFLICT",
			"업로드가 완료되지 않았거나 이미 다른 곳에 연결된 증빙 파일입니다.");
	}
}
