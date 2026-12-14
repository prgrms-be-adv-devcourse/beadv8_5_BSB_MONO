package com.bukang.notification.in;

/**
 * ApiV1NotificationSettingController의 Swagger 응답 예시 (실제 응답 메시지와 같게 유지한다)
 */
final class NotificationSettingApiExamples {
	static final String FIND_SUCCESS = """
		{
			"status": 200,
			"message": "알림 설정을 조회했습니다.",
			"data": {
				"raceNews": true,
				"crewNews": true
			}
		}
		""";

	static final String SAVE_SUCCESS = """
		{
			"status": 200,
			"message": "알림 설정을 저장했습니다.",
			"data": {
				"raceNews": true,
				"crewNews": false
			}
		}
		""";

	static final String INVALID_INPUT = """
		{ "status": 400, "code": "INVALID_REQUEST", "message": "크루 소식을 받을지 보내주세요.", "data": null }
		""";

	static final String INVALID_BODY = """
		{ "status": 400, "code": "INVALID_REQUEST", "message": "요청 본문 형식이 올바르지 않습니다.", "data": null }
		""";

	static final String INVALID_MEMBER_ID = """
		{ "status": 400, "code": "INVALID_REQUEST", "message": "회원 ID가 올바르지 않습니다.", "data": null }
		""";

	static final String LOGIN_REQUIRED = """
		{ "status": 401, "code": "LOGIN_REQUIRED", "message": "로그인이 필요합니다.", "data": null }
		""";

	private NotificationSettingApiExamples() {
	}
}
