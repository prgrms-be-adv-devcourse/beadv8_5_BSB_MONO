package com.bukang.inquiry.store.in;

/**
 * ApiV1StoreDisputeController의 Swagger 응답 예시 (실제 응답 메시지와 같게 유지한다)
 */
final class StoreDisputeApiExamples {
	static final String CREATE_SUCCESS = """
		{
			"status": 201,
			"message": "분쟁을 접수했습니다.",
			"data": {
				"id": 1,
				"orderItemId": 4010,
				"buyerMemberId": 4,
				"sellerMemberId": 10,
				"paymentAmount": 30000,
				"type": "RETURN_REJECTED",
				"status": "SUBMITTED",
				"buyerStatement": "제품을 개봉만 했는데 사용 흔적이 있다며 반품을 거절당했습니다.",
				"buyerEvidenceFileIds": [31, 32],
				"sellerStatement": null,
				"sellerEvidenceFileIds": [],
				"sellerRespondedAt": null,
				"decision": null,
				"refundAmount": null,
				"decisionReason": null,
				"decidedAt": null,
				"refundStatus": "NOT_NEEDED",
				"createdAt": "2026-12-16T15:00:00"
			}
		}
		""";

	static final String FIND_SUCCESS = """
		{
			"status": 200,
			"message": "분쟁을 조회했습니다.",
			"data": {
				"id": 1,
				"orderItemId": 4010,
				"buyerMemberId": 4,
				"sellerMemberId": 10,
				"paymentAmount": 30000,
				"type": "RETURN_REJECTED",
				"status": "SUBMITTED",
				"buyerStatement": "제품을 개봉만 했는데 사용 흔적이 있다며 반품을 거절당했습니다.",
				"buyerEvidenceFileIds": [31, 32],
				"sellerStatement": null,
				"sellerEvidenceFileIds": [],
				"sellerRespondedAt": null,
				"decision": null,
				"refundAmount": null,
				"decisionReason": null,
				"decidedAt": null,
				"refundStatus": "NOT_NEEDED",
				"createdAt": "2026-12-16T15:00:00"
			}
		}
		""";

	static final String LIST_SUCCESS = """
		{
			"status": 200,
			"message": "분쟁 목록을 조회했습니다.",
			"data": [{
				"id": 1,
				"orderItemId": 4010,
				"buyerMemberId": 4,
				"sellerMemberId": 10,
				"paymentAmount": 30000,
				"type": "RETURN_REJECTED",
				"status": "SUBMITTED",
				"buyerStatement": "제품을 개봉만 했는데 사용 흔적이 있다며 반품을 거절당했습니다.",
				"buyerEvidenceFileIds": [31, 32],
				"sellerStatement": null,
				"sellerEvidenceFileIds": [],
				"sellerRespondedAt": null,
				"decision": null,
				"refundAmount": null,
				"decisionReason": null,
				"decidedAt": null,
				"refundStatus": "NOT_NEEDED",
				"createdAt": "2026-12-16T15:00:00"
			}]
		}
		""";

	static final String RESPOND_SUCCESS = """
		{
			"status": 200,
			"message": "분쟁에 소명했습니다.",
			"data": {
				"id": 1,
				"orderItemId": 4010,
				"buyerMemberId": 4,
				"sellerMemberId": 10,
				"paymentAmount": 30000,
				"type": "RETURN_REJECTED",
				"status": "SELLER_RESPONDED",
				"buyerStatement": "제품을 개봉만 했는데 사용 흔적이 있다며 반품을 거절당했습니다.",
				"buyerEvidenceFileIds": [31, 32],
				"sellerStatement": "반송된 제품에 착용 흔적이 있어 반품을 거절했습니다.",
				"sellerEvidenceFileIds": [],
				"sellerRespondedAt": "2026-12-16T16:00:00",
				"decision": null,
				"refundAmount": null,
				"decisionReason": null,
				"decidedAt": null,
				"refundStatus": "NOT_NEEDED",
				"createdAt": "2026-12-16T15:00:00"
			}
		}
		""";

	static final String DECIDE_SUCCESS = """
		{
			"status": 200,
			"message": "분쟁을 판단했습니다.",
			"data": {
				"id": 1,
				"orderItemId": 4010,
				"buyerMemberId": 4,
				"sellerMemberId": 10,
				"paymentAmount": 30000,
				"type": "RETURN_REJECTED",
				"status": "DECIDED",
				"buyerStatement": "제품을 개봉만 했는데 사용 흔적이 있다며 반품을 거절당했습니다.",
				"buyerEvidenceFileIds": [31, 32],
				"sellerStatement": null,
				"sellerEvidenceFileIds": [],
				"sellerRespondedAt": null,
				"decision": "REFUND",
				"refundAmount": 30000,
				"decisionReason": "개봉만으로는 사용으로 보지 않아 환불합니다.",
				"decidedAt": "2026-12-17T10:00:00",
				"refundStatus": "PENDING",
				"createdAt": "2026-12-16T15:00:00"
			}
		}
		""";

	static final String INVALID_INPUT = """
		{ "status": 400, "code": "INVALID_REQUEST", "message": "분쟁 내용을 작성해주세요.", "data": null }
		""";

	static final String RESPOND_INVALID_INPUT = """
		{ "status": 400, "code": "INVALID_REQUEST", "message": "소명 내용을 작성해주세요.", "data": null }
		""";

	static final String DECIDE_INVALID_INPUT = """
		{ "status": 400, "code": "INVALID_REQUEST", "message": "판단 사유를 작성해주세요.", "data": null }
		""";

	static final String REFUND_AMOUNT_INVALID = """
		{ "status": 400, "code": "STORE_DISPUTE_REFUND_AMOUNT_INVALID", \
		"message": "환불 금액은 1원 이상, 주문 상품 결제액 이하로 정해주세요.", "data": null }
		""";

	static final String LOGIN_REQUIRED = """
		{ "status": 401, "code": "LOGIN_REQUIRED", "message": "로그인이 필요합니다.", "data": null }
		""";

	static final String ADMIN_FORBIDDEN = """
		{ "status": 403, "code": "INQUIRY_ADMIN_FORBIDDEN", "message": "관리자만 이용할 수 있습니다.", "data": null }
		""";

	static final String ORDER_ITEM_NOT_FOUND = """
		{ "status": 404, "code": "STORE_DISPUTE_ORDER_ITEM_NOT_FOUND", "message": "주문 상품을 찾을 수 없습니다.", "data": null }
		""";

	static final String DISPUTE_NOT_FOUND = """
		{ "status": 404, "code": "STORE_DISPUTE_NOT_FOUND", "message": "분쟁을 찾을 수 없습니다.", "data": null }
		""";

	static final String NOT_ALLOWED = """
		{ "status": 409, "code": "STORE_DISPUTE_NOT_ALLOWED", \
		"message": "이 주문 상품은 이 분쟁을 접수할 수 없습니다.", "data": null }
		""";

	static final String DUPLICATE = """
		{ "status": 409, "code": "STORE_DISPUTE_DUPLICATE", \
		"message": "이 주문 상품에 같은 분쟁이 이미 접수되어 있습니다.", "data": null }
		""";

	static final String STATE_CONFLICT = """
		{ "status": 409, "code": "STORE_DISPUTE_STATE_CONFLICT", "message": "이미 소명했거나 판단이 끝난 분쟁입니다.", "data": null }
		""";

	static final String ORDER_UNAVAILABLE = """
		{ "status": 503, "code": "INQUIRY_EXTERNAL_SERVICE_UNAVAILABLE", \
		"message": "주문 서비스에 연결하지 못했습니다. 잠시 뒤 다시 시도해주세요.", "data": null }
		""";

	static final String EVIDENCE_VIEW_SUCCESS = """
		{
			"status": 200,
			"message": "증빙 파일 보기 주소를 발급했습니다.",
			"data": {
				"fileId": 31,
				"url": "https://crewrun-file.s3.ap-northeast-2.amazonaws.com/prod/files/evidence.png?X-Amz-Expires=1800"
			}
		}
		""";

	static final String EVIDENCE_INVALID = """
		{ "status": 400, "code": "STORE_DISPUTE_EVIDENCE_INVALID", \
		"message": "같은 증빙 파일을 두 번 첨부할 수 없습니다.", "data": null }
		""";

	static final String EVIDENCE_FORBIDDEN = """
		{ "status": 403, "code": "STORE_DISPUTE_EVIDENCE_FORBIDDEN", \
		"message": "본인이 올린 증빙 파일만 첨부할 수 있습니다.", "data": null }
		""";

	static final String EVIDENCE_NOT_FOUND = """
		{ "status": 404, "code": "STORE_DISPUTE_EVIDENCE_NOT_FOUND", \
		"message": "증빙 파일을 찾을 수 없습니다.", "data": null }
		""";

	static final String EVIDENCE_CONFLICT = """
		{ "status": 409, "code": "STORE_DISPUTE_EVIDENCE_CONFLICT", \
		"message": "업로드가 완료되지 않았거나 이미 다른 곳에 연결된 증빙 파일입니다.", "data": null }
		""";

	static final String FILE_UNAVAILABLE = """
		{ "status": 503, "code": "INQUIRY_EXTERNAL_SERVICE_UNAVAILABLE", \
		"message": "파일 서비스에 연결하지 못했습니다. 잠시 뒤 다시 시도해주세요.", "data": null }
		""";

	private StoreDisputeApiExamples() {
	}
}
