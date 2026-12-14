package com.bukang.notification.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

// 두 칸을 통째로 저장한다. 빠뜨리면 켜짐·꺼짐을 알 수 없으므로 둘 다 필수다
@Schema(description = "알림 설정 저장 요청")
public record NotificationSettingRequestDto(
	@Schema(description = "대회 소식을 받으면 true (지금은 이 칸에 드는 알림이 없음)", example = "true")
	@NotNull(message = "대회 소식을 받을지 보내주세요.")
	Boolean raceNews,
	@Schema(description = "크루 소식(크루 가입, 파티 초대, 파티 합류)을 받으면 true", example = "false")
	@NotNull(message = "크루 소식을 받을지 보내주세요.")
	Boolean crewNews
) {
}
