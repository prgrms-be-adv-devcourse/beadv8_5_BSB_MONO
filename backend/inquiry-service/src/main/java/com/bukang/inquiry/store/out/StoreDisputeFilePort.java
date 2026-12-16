package com.bukang.inquiry.store.out;

import java.util.List;

/**
 * 스토어 분쟁 증빙 파일의 비공개 연결과 보기 주소 대리 발급 (CRC-102).
 *
 * <ul>
 *   <li>{@link #linkEvidence}: file-service의 {@code PUT /internal/v1/file/refs/{refType}/{disputeId}/files}를 부른다.
 *       구매자와 판매자가 각자 올린 증빙이 서로 덮어쓰이지 않게 {@link #BUYER_REF_TYPE}·{@link #SELLER_REF_TYPE}으로 나눈다.
 *       같은 요청을 다시 보내도 결과가 같은 멱등 계약이다.</li>
 *   <li>{@link #viewUrl}: file-service의 {@code GET /internal/v1/file/files/{fileId}/view-url}로
 *       30분 유효 presigned GET 주소를 받는다. 호출 전 당사자·관리자 권한과 이 분쟁 소속 파일 여부는 inquiry가 확인한다.</li>
 * </ul>
 */
public interface StoreDisputeFilePort {
	String BUYER_REF_TYPE = "StoreDisputeBuyer";
	String SELLER_REF_TYPE = "StoreDisputeSeller";

	void linkEvidence(String refType, long disputeId, long ownerId, List<Long> fileIds);

	String viewUrl(long fileId);
}
