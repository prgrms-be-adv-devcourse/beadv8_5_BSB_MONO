package com.bukang.member.store.in;

/**
 * ApiV1StoreSellerApplicationController, ApiV1AdminStoreSellerApplicationController의 Swagger 응답 예시
 * (실제 응답 메시지와 같게 유지한다)
 */
final class StoreSellerApiExamples {
	static final String APPLY_SUCCESS = """
		{
			"status": 201,
			"message": "스토어 입점을 신청했습니다.",
			"data": {
				"id": 1,
				"memberId": 7,
				"status": "PENDING",
				"businessStatus": "NORMAL",
				"businessLookupFailure": null,
				"businessRecheckable": false,
				"businessCheckedAt": "2026-12-13T11:05:12",
				"businessNumber": "123-45-67890",
				"mailOrderNumber": "2026-서울강남-01234",
				"businessName": "크루런 스포츠",
				"representativeName": "김러너",
				"bankCode": "004",
				"accountNumberLast4": "0678",
				"requestedAt": "2026-12-13T11:05:12",
				"reviewedAt": null,
				"rejectReason": null
			}
		}
		""";

	static final String APPLY_LOOKUP_FAILED = """
		{
			"status": 201,
			"message": "스토어 입점을 신청했습니다.",
			"data": {
				"id": 1,
				"memberId": 7,
				"status": "PENDING",
				"businessStatus": "LOOKUP_FAILED",
				"businessLookupFailure": "TIMEOUT",
				"businessRecheckable": true,
				"businessCheckedAt": "2026-12-13T11:05:12",
				"businessNumber": "123-45-67890",
				"mailOrderNumber": "2026-서울강남-01234",
				"businessName": "크루런 스포츠",
				"representativeName": "김러너",
				"bankCode": "004",
				"accountNumberLast4": "0678",
				"requestedAt": "2026-12-13T11:05:12",
				"reviewedAt": null,
				"rejectReason": null
			}
		}
		""";

	static final String APPLY_INELIGIBLE = """
		{
			"status": 201,
			"message": "스토어 입점을 신청했습니다.",
			"data": {
				"id": 1,
				"memberId": 7,
				"status": "INELIGIBLE",
				"businessStatus": "CLOSED",
				"businessLookupFailure": null,
				"businessRecheckable": false,
				"businessCheckedAt": "2026-12-13T11:05:12",
				"businessNumber": "123-45-67890",
				"mailOrderNumber": "2026-서울강남-01234",
				"businessName": "크루런 스포츠",
				"representativeName": "김러너",
				"bankCode": "004",
				"accountNumberLast4": "0678",
				"requestedAt": "2026-12-13T11:05:12",
				"reviewedAt": null,
				"rejectReason": null
			}
		}
		""";

	static final String FIND_MINE_SUCCESS = """
		{
			"status": 200,
			"message": "스토어 입점 신청을 조회했습니다.",
			"data": {
				"id": 1,
				"memberId": 7,
				"status": "PENDING",
				"businessStatus": "NORMAL",
				"businessLookupFailure": null,
				"businessRecheckable": false,
				"businessCheckedAt": "2026-12-13T11:05:12",
				"businessNumber": "123-45-67890",
				"mailOrderNumber": "2026-서울강남-01234",
				"businessName": "크루런 스포츠",
				"representativeName": "김러너",
				"bankCode": "004",
				"accountNumberLast4": "0678",
				"requestedAt": "2026-12-13T11:05:12",
				"reviewedAt": null,
				"rejectReason": null
			}
		}
		""";

	static final String RECHECK_SUCCESS = """
		{
			"status": 200,
			"message": "사업자 상태를 다시 조회했습니다.",
			"data": {
				"id": 1,
				"memberId": 7,
				"status": "PENDING",
				"businessStatus": "NORMAL",
				"businessLookupFailure": null,
				"businessRecheckable": false,
				"businessCheckedAt": "2026-12-13T11:20:40",
				"businessNumber": "123-45-67890",
				"mailOrderNumber": "2026-서울강남-01234",
				"businessName": "크루런 스포츠",
				"representativeName": "김러너",
				"bankCode": "004",
				"accountNumberLast4": "0678",
				"requestedAt": "2026-12-13T11:05:12",
				"reviewedAt": null,
				"rejectReason": null
			}
		}
		""";

	static final String REVIEW_TARGETS_SUCCESS = """
		{
			"status": 200,
			"message": "승인 대상 스토어 입점 신청을 조회했습니다.",
			"data": [
				{
					"id": 1,
					"memberId": 7,
					"status": "PENDING",
					"businessStatus": "NORMAL",
					"businessLookupFailure": null,
					"businessRecheckable": false,
					"businessCheckedAt": "2026-12-13T11:05:12",
					"businessNumber": "123-45-67890",
					"mailOrderNumber": "2026-서울강남-01234",
					"businessName": "크루런 스포츠",
					"representativeName": "김러너",
					"bankCode": "004",
					"accountNumberLast4": "0678",
					"requestedAt": "2026-12-13T11:05:12",
					"reviewedAt": null,
					"rejectReason": null
				}
			]
		}
		""";

	static final String APPLY_INVALID_INPUT = """
		{ "status": 400, "code": "INVALID_REQUEST", "message": "사업자등록번호는 숫자 10자리로 작성해주세요.", "data": null }
		""";

	static final String INVALID_BODY = """
		{ "status": 400, "code": "INVALID_REQUEST", "message": "요청 본문 형식이 올바르지 않습니다.", "data": null }
		""";

	static final String LOGIN_REQUIRED = """
		{ "status": 401, "code": "LOGIN_REQUIRED", "message": "로그인이 필요합니다.", "data": null }
		""";

	static final String NOT_ADMIN = """
		{ "status": 403, "code": "MEMBER_NOT_ADMIN", "message": "관리자만 이용할 수 있습니다.", "data": null }
		""";

	static final String MEMBER_NOT_FOUND = """
		{ "status": 404, "code": "MEMBER_NOT_FOUND", "message": "존재하지 않는 회원입니다.", "data": null }
		""";

	static final String APPLICATION_NOT_FOUND = """
		{ "status": 404, "code": "STORE_SELLER_APPLICATION_NOT_FOUND", "message": "스토어 입점 신청이 없습니다.", "data": null }
		""";

	static final String ALREADY_APPLIED = """
		{
			"status": 409,
			"code": "STORE_SELLER_ALREADY_APPLIED",
			"message": "이미 심사 중이거나 승인된 스토어 입점 신청이 있습니다.",
			"data": null
		}
		""";

	static final String RECHECK_NOT_ALLOWED = """
		{
			"status": 409,
			"code": "STORE_SELLER_BUSINESS_RECHECK_NOT_ALLOWED",
			"message": "사업자 상태 조회에 실패한 대기 중 신청만 다시 조회할 수 있습니다.",
			"data": null
		}
		""";

	private StoreSellerApiExamples() {
	}
}
