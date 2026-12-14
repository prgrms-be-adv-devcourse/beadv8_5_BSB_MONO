-- 회원별 알림 설정 (CRU-167). 행이 없는 회원은 모두 켜진 것으로 본다
create table if not exists notification_setting (
	member_id bigint not null,
	race_news bit not null,
	crew_news bit not null,
	create_date datetime(6) not null,
	modify_date datetime(6) not null,
	primary key (member_id)
) engine=InnoDB;
