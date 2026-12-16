package com.bukang.inquiry.store.in;

/**
 * ApiV1StoreProductInquiryController의 Swagger 응답 예시 (실제 응답 메시지와 같게 유지한다)
 */
final class StoreProductInquiryApiExamples {
	static final String CREATE_SUCCESS = """
		{
			"status": 201,
			"message": "문의를 남겼습니다.",
			"data": {
				"id": 12,
				"raceId": null,
				"orderId": null,
				"productId": 300,
				"type": "STORE_PRODUCT",
				"assignee": "SELLER",
				"title": "사이즈가 정사이즈인가요",
				"body": "평소 270을 신는데 어떤 사이즈를 고르면 될까요?",
				"status": "WAITING",
				"answer": null,
				"answeredAt": null,
				"createDate": "2026-12-16T15:00:00",
				"memberNickname": null,
				"order": null
			}
		}
		""";

	static final String INVALID_INPUT = """
		{ "status": 400, "code": "INVALID_REQUEST", "message": "문의 내용을 입력해주세요.", "data": null }
		""";

	static final String LOGIN_REQUIRED = """
		{ "status": 401, "code": "LOGIN_REQUIRED", "message": "로그인이 필요합니다.", "data": null }
		""";

	static final String PRODUCT_NOT_FOUND = """
		{ "status": 404, "code": "INQUIRY_STORE_PRODUCT_NOT_FOUND", "message": "상품을 찾을 수 없습니다.", "data": null }
		""";

	static final String PRODUCT_UNAVAILABLE = """
		{ "status": 503, "code": "INQUIRY_EXTERNAL_SERVICE_UNAVAILABLE", \
		"message": "상품 서비스에 연결하지 못했습니다. 잠시 뒤 다시 시도해주세요.", "data": null }
		""";

	private StoreProductInquiryApiExamples() {
	}
}
