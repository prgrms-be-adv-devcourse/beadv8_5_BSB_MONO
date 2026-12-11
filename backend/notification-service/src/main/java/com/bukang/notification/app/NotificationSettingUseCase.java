package com.bukang.notification.app;

import java.time.LocalDateTime;
import java.time.ZoneId;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bukang.common.shared.notification.NotificationKind;
import com.bukang.notification.domain.NotificationGroup;
import com.bukang.notification.dto.NotificationSettingDto;
import com.bukang.notification.out.NotificationSettingRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class NotificationSettingUseCase {
	private final NotificationSettingRepository notificationSettingRepository;

	@Transactional(readOnly = true)
	public NotificationSettingDto findMine(long memberId) {
		return notificationSettingRepository.findById(memberId)
			.map(setting -> new NotificationSettingDto(setting.isRaceNews(), setting.isCrewNews()))
			.orElseGet(() -> new NotificationSettingDto(true, true));
	}

	@Transactional
	public NotificationSettingDto save(long memberId, boolean raceNews, boolean crewNews) {
		notificationSettingRepository.upsert(memberId, raceNews, crewNews,
			LocalDateTime.now(ZoneId.of("Asia/Seoul")));
		return new NotificationSettingDto(raceNews, crewNews);
	}

	// 항상 보내는 종류는 설정을 읽지 않는다
	boolean isOff(long memberId, NotificationKind kind) {
		NotificationGroup group = NotificationGroup.of(kind);
		return group != NotificationGroup.ALWAYS && notificationSettingRepository.findById(memberId)
			.filter(setting -> !setting.allows(group))
			.isPresent();
	}
}
