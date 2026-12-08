package com.bukang.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "내 알림 설정")
public record NotificationSettingDto(
	@Schema(description = "대회 소식을 받으면 true", example = "true")
	boolean raceNews,
	@Schema(description = "크루 소식(크루 가입, 파티 초대)을 받으면 true", example = "false")
	boolean crewNews
) {
}
