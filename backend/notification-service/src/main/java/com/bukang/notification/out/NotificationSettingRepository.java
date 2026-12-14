package com.bukang.notification.out;

import java.time.LocalDateTime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.bukang.notification.domain.NotificationSetting;

public interface NotificationSettingRepository extends JpaRepository<NotificationSetting, Long> {
	// 없으면 넣고 있으면 바꾼다. 같은 회원의 첫 저장이 동시에 와도 중복 키 예외 없이 나중 값이 남는다
	@Modifying
	@Query(value = "insert into notification_setting (member_id, race_news, crew_news, create_date, modify_date) "
		+ "values (:memberId, :raceNews, :crewNews, :now, :now) "
		+ "on duplicate key update race_news = :raceNews, crew_news = :crewNews, modify_date = :now",
		nativeQuery = true)
	void upsert(long memberId, boolean raceNews, boolean crewNews, LocalDateTime now);
}
