package com.bukang.inquiry.store.app;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.bukang.inquiry.app.InquiryCommandUseCase;
import com.bukang.inquiry.domain.exception.InquiryStoreProductNotFoundException;
import com.bukang.inquiry.dto.InquiryDto;
import com.bukang.inquiry.store.dto.StoreProductInquiryCreateRequestDto;
import com.bukang.inquiry.store.out.StoreProductSellerPort;

import lombok.RequiredArgsConstructor;

/**
 * 스토어 상품 문의를 만드는 입구 (CRC-42 M09). 상품 서비스에 판매자를 물은 뒤(트랜잭션 밖) 문의로 저장한다
 * 구매 이력은 보지 않는다. 수정·삭제·답변·조회는 기존 문의 API를 그대로 쓴다(문의자·그 판매자·관리자만 본다)
 */
@Service
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@RequiredArgsConstructor
public class StoreProductInquiryFacade {
	private final StoreProductSellerPort storeProductSellerPort;
	private final InquiryCommandUseCase inquiryCommandUseCase;

	public InquiryDto create(long memberId, long productId, StoreProductInquiryCreateRequestDto request) {
		long sellerMemberId = storeProductSellerPort.findSellerMemberId(productId)
			.orElseThrow(InquiryStoreProductNotFoundException::new);
		return inquiryCommandUseCase.createForStoreProduct(memberId, productId, sellerMemberId, request.title(),
			request.body());
	}
}
