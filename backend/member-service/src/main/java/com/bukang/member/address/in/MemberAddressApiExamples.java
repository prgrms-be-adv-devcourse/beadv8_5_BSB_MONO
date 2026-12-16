package com.bukang.member.address.in;

/**
 * ApiV1MemberAddressController, InternalV1MemberAddressController의 Swagger 응답 예시 (실제 응답 메시지와 같게 유지한다)
 */
final class MemberAddressApiExamples {
	private static final String ADDRESS = """
				"addressId": 1,
				"recipientName": "김러너",
				"recipientPhone": "010-1234-5678",
				"zipcode": "04700",
				"address": "서울 성동구 왕십리로 00",
				"addressDetail": "101동 1001호",
				"deliveryRequest": "문 앞에 놓아 주세요",
				"defaultAddress": true
		""";

	static final String CREATE_SUCCESS = """
		{
			"status": 201,
			"message": "배송지를 등록했습니다.",
			"data": {
		""" + ADDRESS + """
			}
		}
		""";

	static final String FIND_MINE_SUCCESS = """
		{
			"status": 200,
			"message": "배송지 목록을 조회했습니다.",
			"data": [ {
		""" + ADDRESS + """
			} ]
		}
		""";

	static final String MODIFY_SUCCESS = """
		{
			"status": 200,
			"message": "배송지를 수정했습니다.",
			"data": {
		""" + ADDRESS + """
			}
		}
		""";

	static final String DEFAULT_SUCCESS = """
		{
			"status": 200,
			"message": "기본 배송지로 지정했습니다.",
			"data": {
		""" + ADDRESS + """
			}
		}
		""";

	static final String DELETE_SUCCESS = """
		{ "status": 200, "message": "배송지를 삭제했습니다.", "data": null }
		""";

	static final String INTERNAL_FIND_SUCCESS = """
		{
			"status": 200,
			"message": "배송지를 조회했습니다.",
			"data": {
		""" + ADDRESS + """
			}
		}
		""";

	static final String INVALID_INPUT = """
		{ "status": 400, "code": "INVALID_REQUEST", "message": "받는 사람 연락처 형식에 맞게 작성해주세요.", "data": null }
		""";

	static final String INVALID_BODY = """
		{ "status": 400, "code": "INVALID_REQUEST", "message": "요청 본문 형식이 올바르지 않습니다.", "data": null }
		""";

	static final String LOGIN_REQUIRED = """
		{ "status": 401, "code": "LOGIN_REQUIRED", "message": "로그인이 필요합니다.", "data": null }
		""";

	static final String ADDRESS_NOT_FOUND = """
		{ "status": 404, "code": "MEMBER_ADDRESS_NOT_FOUND", "message": "배송지를 찾을 수 없습니다.", "data": null }
		""";

	static final String MEMBER_NOT_FOUND = """
		{ "status": 404, "code": "MEMBER_NOT_FOUND", "message": "존재하지 않는 회원입니다.", "data": null }
		""";

	static final String LIMIT_EXCEEDED = """
		{
			"status": 409,
			"code": "MEMBER_ADDRESS_LIMIT_EXCEEDED",
			"message": "배송지는 최대 10개까지 저장할 수 있습니다.",
			"data": null
		}
		""";

	private MemberAddressApiExamples() {
	}
}
