package com.bukang.cash.in;

/**
 * ApiV1AdminCashController의 Swagger 응답 예시 (실제 응답 메시지와 같게 유지한다)
 * 로그인·형식 오류처럼 다른 캐시 API와 같은 응답은 CashApiExamples의 상수를 쓴다
 */
final class AdminCashApiExamples {
	static final String CHARGE_REVIEWS_SUCCESS = """
		{
			"status": 200,
			"message": "고액 충전 확인 목록을 조회했습니다.",
			"data": {
				"content": [
					{
						"memberId": 12,
						"nickname": "러너1",
						"joinedAt": "2026-11-10T09:00:00",
						"chargeAmount": 300000,
						"chargedAt": "2026-11-10T21:25:35",
						"joinWindowChargeTotal": 600000
					}
				],
				"page": 0,
				"size": 20,
				"totalElements": 1,
				"totalPages": 1
			}
		}
		""";

	static final String UNRESOLVED_CHARGES_SUCCESS = """
		{
			"status": 200,
			"message": "결과 확인 필요 충전 목록을 조회했습니다.",
			"data": [
				{
					"orderId": "charge_20261211_0001",
					"memberId": 12,
					"amount": 100000,
					"status": "UNCERTAIN",
					"since": "2026-12-11T10:00:00",
					"alertedAt": "2026-12-11T10:31:00"
				}
			]
		}
		""";

	static final String CHARGE_REVIEWS_EMPTY = """
		{
			"status": 200,
			"message": "고액 충전 확인 목록을 조회했습니다.",
			"data": {
				"content": [],
				"page": 0,
				"size": 20,
				"totalElements": 0,
				"totalPages": 0
			}
		}
		""";

	static final String NOT_ADMIN = """
		{ "status": 403, "code": "CASH_ADMIN_FORBIDDEN", "message": "관리자만 이용할 수 있습니다.", "data": null }
		""";

	static final String MEMBER_SERVICE_UNAVAILABLE = """
		{ "status": 503, "code": "CASH_MEMBER_SERVICE_UNAVAILABLE", \
		"message": "회원 서비스에 연결하지 못했습니다. 잠시 뒤 다시 시도해주세요.", "data": null }
		""";

	static final String UNRESOLVED_CHARGE_RESOLVED_COMPLETED = """
		{
			"status": 200,
			"message": "충전을 정리했습니다.",
			"data": { "orderId": "charge_20261211_0001", "status": "COMPLETED" }
		}
		""";

	static final String UNRESOLVED_CHARGE_RESOLVED_FAILED = """
		{
			"status": 200,
			"message": "충전을 정리했습니다.",
			"data": { "orderId": "charge_20261211_0001", "status": "FAILED" }
		}
		""";

	static final String CHARGE_RESOLVE_RESULT_MISSING = """
		{ "status": 400, "code": "INVALID_REQUEST", "message": "정리 결과를 작성해주세요.", "data": null }
		""";

	static final String CHARGE_PAYMENT_KEY_REQUIRED = """
		{ "status": 400, "code": "CHARGE_PAYMENT_KEY_REQUIRED", \
		"message": "승인됨으로 정리하려면 토스 결제 키를 작성해주세요.", "data": null }
		""";

	static final String CHARGE_NOT_FOUND = """
		{ "status": 404, "code": "CHARGE_NOT_FOUND", \
		"message": "존재하지 않는 충전입니다. orderId=charge_20261211_0001", "data": null }
		""";

	static final String CHARGE_NOT_ALERTED = """
		{ "status": 409, "code": "CHARGE_NOT_ALERTED", \
		"message": "알림이 갔고 아직 결과를 모르는 충전만 정리할 수 있습니다. orderId=charge_20261211_0001, status=COMPLETED", \
		"data": null }
		""";

	private AdminCashApiExamples() {
	}
}
