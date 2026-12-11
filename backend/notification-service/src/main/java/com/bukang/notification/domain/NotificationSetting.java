package com.bukang.notification.domain;

import java.time.LocalDateTime;

import com.bukang.common.global.jpa.entity.BaseEntity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 회원 한 명의 알림 설정. 저장한 적 없는 회원은 행이 없고 모두 켜진 것으로 본다
 * 저장은 NotificationSettingRepository.upsert로만 한다
 */
@Entity
@Table(name = "notification_setting")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationSetting extends BaseEntity {
	@Id
	@Column(name = "member_id")
	private long memberId;

	@Column(name = "race_news", nullable = false)
	private boolean raceNews;

	@Column(name = "crew_news", nullable = false)
	private boolean crewNews;

	@Column(name = "create_date", nullable = false)
	private LocalDateTime createDate;

	@Column(name = "modify_date", nullable = false)
	private LocalDateTime modifyDate;

	public boolean allows(NotificationGroup group) {
		return switch (group) {
			case RACE -> raceNews;
			case CREW -> crewNews;
			case ALWAYS -> true;
		};
	}
}
