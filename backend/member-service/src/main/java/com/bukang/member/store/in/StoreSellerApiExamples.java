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
				"payoutAccountStatus": "VERIFIED",
				"payoutAccountRecheckable": false,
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
				"payoutAccountStatus": "VERIFIED",
				"payoutAccountRecheckable": false,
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
				"payoutAccountStatus": "VERIFIED",
				"payoutAccountRecheckable": false,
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
				"payoutAccountStatus": "VERIFIED",
				"payoutAccountRecheckable": false,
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
				"payoutAccountStatus": "VERIFIED",
				"payoutAccountRecheckable": false,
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
					"payoutAccountStatus": "VERIFIED",
					"payoutAccountRecheckable": false,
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

	static final String APPROVE_SUCCESS = """
		{
			"status": 200,
			"message": "스토어 입점 신청을 승인했습니다.",
			"data": {
				"id": 1,
				"memberId": 7,
				"status": "APPROVED",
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
				"payoutAccountStatus": "VERIFIED",
				"payoutAccountRecheckable": false,
				"requestedAt": "2026-12-13T11:05:12",
				"reviewedAt": "2026-12-16T14:00:00",
				"rejectReason": null
			}
		}
		""";

	static final String REJECT_SUCCESS = """
		{
			"status": 200,
			"message": "스토어 입점 신청을 반려했습니다.",
			"data": {
				"id": 1,
				"memberId": 7,
				"status": "REJECTED",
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
				"payoutAccountStatus": "VERIFIED",
				"payoutAccountRecheckable": false,
				"requestedAt": "2026-12-13T11:05:12",
				"reviewedAt": "2026-12-16T14:00:00",
				"rejectReason": "통신판매업 신고번호를 확인할 수 없습니다."
			}
		}
		""";

	static final String REJECT_INVALID_INPUT = """
		{ "status": 400, "code": "INVALID_REQUEST", "message": "반려 사유를 작성해주세요.", "data": null }
		""";

	static final String ALREADY_REVIEWED = """
		{
			"status": 409,
			"code": "STORE_SELLER_NOT_REVIEWABLE",
			"message": "이미 심사했거나 끝난 스토어 입점 신청입니다.",
			"data": null
		}
		""";

	static final String NOT_NORMAL_BUSINESS = """
		{
			"status": 409,
			"code": "STORE_SELLER_NOT_REVIEWABLE",
			"message": "국세청이 정상 사업자라고 답한 신청만 승인할 수 있습니다.",
			"data": null
		}
		""";

	static final String STATUS_SELLABLE = """
		{
			"status": 200,
			"message": "스토어 판매자 상태를 조회했습니다.",
			"data": {
				"memberId": 7, "applicationId": 1, "status": "APPROVED", "sellable": true,
				"payoutAccountStatus": "VERIFIED", "payable": true, "payoutHoldReason": null
			}
		}
		""";

	static final String STATUS_PENDING = """
		{
			"status": 200,
			"message": "스토어 판매자 상태를 조회했습니다.",
			"data": {
				"memberId": 7, "applicationId": 1, "status": "PENDING", "sellable": false,
				"payoutAccountStatus": "VERIFIED", "payable": false, "payoutHoldReason": "NOT_STORE_SELLER"
			}
		}
		""";

	static final String STATUS_NONE = """
		{
			"status": 200,
			"message": "스토어 판매자 상태를 조회했습니다.",
			"data": {
				"memberId": 7, "applicationId": null, "status": null, "sellable": false,
				"payoutAccountStatus": null, "payable": false, "payoutHoldReason": "NOT_STORE_SELLER"
			}
		}
		""";

	static final String PAYOUT_ACCOUNT_RECHECK_SUCCESS = """
		{
			"status": 200,
			"message": "정산 계좌를 다시 확인했습니다.",
			"data": {
				"id": 1,
				"memberId": 7,
				"status": "APPROVED",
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
				"payoutAccountStatus": "VERIFIED",
				"payoutAccountRecheckable": false,
				"requestedAt": "2026-12-13T11:05:12",
				"reviewedAt": "2026-12-16T14:00:00",
				"rejectReason": null
			}
		}
		""";

	static final String PAYOUT_ACCOUNT_RECHECK_NOT_ALLOWED = """
		{
			"status": 409,
			"code": "STORE_SELLER_PAYOUT_ACCOUNT_RECHECK_NOT_ALLOWED",
			"message": "정산 계좌 확인에 실패했거나 확인 전인 진행 중 신청만 다시 확인할 수 있습니다.",
			"data": null
		}
		""";

	static final String ACCOUNT_VERIFY_TOO_MANY = """
		{
			"status": 429,
			"code": "SELLER_ACCOUNT_VERIFY_TOO_MANY_REQUESTS",
			"message": "계좌 확인은 하루 5번까지 할 수 있어요. 내일 다시 시도해 주세요.",
			"data": null
		}
		""";

	static final String PAYOUT_ACCOUNT_CHANGE_SUCCESS = """
		{
			"status": 200,
			"message": "정산 계좌를 바꿨습니다.",
			"data": {
				"id": 1,
				"memberId": 7,
				"status": "APPROVED",
				"businessStatus": "NORMAL",
				"businessLookupFailure": null,
				"businessRecheckable": false,
				"businessCheckedAt": "2026-12-13T11:05:12",
				"businessNumber": "123-45-67890",
				"mailOrderNumber": "2026-서울강남-01234",
				"businessName": "크루런 스포츠",
				"representativeName": "김러너",
				"bankCode": "088",
				"accountNumberLast4": "4321",
				"payoutAccountStatus": "VERIFIED",
				"payoutAccountRecheckable": false,
				"requestedAt": "2026-12-13T11:05:12",
				"reviewedAt": "2026-12-16T14:00:00",
				"rejectReason": null
			}
		}
		""";
	static final String PAYOUT_ACCOUNT_INVALID_INPUT = """
		{ "status": 400, "code": "INVALID_REQUEST", "message": "계좌번호는 숫자만 6~16자리로 작성해주세요.", "data": null }
		""";

	static final String PAYOUT_ACCOUNT_CHANGE_NOT_ALLOWED = """
		{
			"status": 409,
			"code": "STORE_SELLER_PAYOUT_ACCOUNT_CHANGE_NOT_ALLOWED",
			"message": "심사 대기 중이거나 승인된 신청만 정산 계좌를 바꿀 수 있습니다.",
			"data": null
		}
		""";
}
