package com.bukang.notification.in;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.bukang.common.global.rsdata.RsData;
import com.bukang.common.shared.member.web.LoginMemberId;
import com.bukang.notification.app.NotificationSettingUseCase;
import com.bukang.notification.dto.NotificationSettingDto;
import com.bukang.notification.dto.NotificationSettingRequestDto;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@Tag(name = "NotificationSetting", description = "내 알림 설정 조회, 저장 API")
@RestController
@RequestMapping("/api/v1/notification/settings")
@RequiredArgsConstructor
public class ApiV1NotificationSettingController {
	private final NotificationSettingUseCase notificationSettingUseCase;

	@GetMapping
	@Operation(summary = "내 알림 설정", description = "대회 소식과 크루 소식을 받는지 돌려준다. 저장한 적이 없으면 둘 다 true다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "조회 성공",
			content = @Content(examples = @ExampleObject(value = NotificationSettingApiExamples.FIND_SUCCESS))),
		@ApiResponse(responseCode = "400", description = "회원 ID가 0 이하이거나 숫자가 아님",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = NotificationSettingApiExamples.INVALID_MEMBER_ID))),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = NotificationSettingApiExamples.LOGIN_REQUIRED)))
	})
	public RsData<NotificationSettingDto> findMine(@LoginMemberId long memberId) {
		return RsData.of(HttpStatus.OK, "알림 설정을 조회했습니다.", notificationSettingUseCase.findMine(memberId));
	}

	@PutMapping
	@Operation(summary = "내 알림 설정 저장",
		description = "대회 소식과 크루 소식을 받을지 통째로 저장한다. 끈 뒤에 온 그 칸의 알림은 쌓이지 않고, 다시 켜도 되살아나지 않는다. "
			+ "이미 쌓인 알림은 그대로 둔다. 환불·대회 취소와 일정 변경·예치금·파티 결제·문의 답변·판매자 알림은 설정과 상관없이 보낸다.")
	@ApiResponses({
		@ApiResponse(responseCode = "200", description = "저장 성공 (같은 값이어도 200)",
			content = @Content(examples = @ExampleObject(value = NotificationSettingApiExamples.SAVE_SUCCESS))),
		@ApiResponse(responseCode = "400", description = "칸 누락, 요청 본문 형식 오류, 회원 ID가 0 이하이거나 숫자가 아님",
			content = @Content(schema = @Schema(implementation = RsData.class), examples = {
				@ExampleObject(name = "칸 누락", value = NotificationSettingApiExamples.INVALID_INPUT),
				@ExampleObject(name = "요청 본문 형식 오류", value = NotificationSettingApiExamples.INVALID_BODY),
				@ExampleObject(name = "회원 ID 오류", value = NotificationSettingApiExamples.INVALID_MEMBER_ID)
			})),
		@ApiResponse(responseCode = "401", description = "회원 ID 헤더 없음",
			content = @Content(schema = @Schema(implementation = RsData.class),
				examples = @ExampleObject(value = NotificationSettingApiExamples.LOGIN_REQUIRED)))
	})
	public RsData<NotificationSettingDto> save(@LoginMemberId long memberId,
		@Valid @RequestBody NotificationSettingRequestDto request) {
		return RsData.of(HttpStatus.OK, "알림 설정을 저장했습니다.",
			notificationSettingUseCase.save(memberId, request.raceNews(), request.crewNews()));
	}
}
