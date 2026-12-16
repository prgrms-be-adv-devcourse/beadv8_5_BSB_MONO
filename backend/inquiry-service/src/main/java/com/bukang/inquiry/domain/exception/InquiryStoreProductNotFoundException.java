package com.bukang.inquiry.domain.exception;

import org.springframework.http.HttpStatus;

import com.bukang.common.global.exception.BusinessException;

public class InquiryStoreProductNotFoundException extends BusinessException {
	public InquiryStoreProductNotFoundException() {
		super(HttpStatus.NOT_FOUND, "INQUIRY_STORE_PRODUCT_NOT_FOUND", "상품을 찾을 수 없습니다.");
	}
}
