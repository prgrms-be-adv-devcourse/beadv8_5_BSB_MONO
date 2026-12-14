-- 30분 넘게 결과를 모르는 충전을 슬랙으로 알린 시각. 같은 충전을 다시 알리지 않고, 관리자 목록에 보여 주는 기준이다
-- ddl-auto: update로 이미 칸을 만든 로컬 DB가 있어, 칸이 없을 때만 더한다
set @sql = (select if(count(*) = 0,
	'alter table cash_wallet_charge add column unresolved_alerted_at datetime(6)', 'select 1')
	from information_schema.columns
	where table_schema = database() and table_name = 'cash_wallet_charge' and column_name = 'unresolved_alerted_at');
prepare stmt from @sql;
execute stmt;
deallocate prepare stmt;
