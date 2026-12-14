package com.bukang.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "내 알림 설정")
public record NotificationSettingDto(
	@Schema(description = "대회 소식을 받으면 true (지금은 이 칸에 드는 알림이 없음)", example = "true")
	boolean raceNews,
	@Schema(description = "크루 소식(크루 가입, 파티 초대, 파티 합류)을 받으면 true", example = "false")
	boolean crewNews
) {
}
