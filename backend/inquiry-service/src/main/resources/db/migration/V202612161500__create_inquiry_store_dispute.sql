-- 스토어 반품 거절 이의·미수취 분쟁 (CRC-43 M10). 분쟁 한 건이 행 하나이고, 판매자 소명과 관리자 판단도 같은 행에 둔다
-- 소비자 분쟁 기록이라 3년 보관한다(정책 13장). 지우는 API가 없다
-- 같은 주문 상품·종류는 한 번만 접수한다(uk_store_dispute_item_type). 동시 접수도 이 제약으로 하나만 남는다
-- 증빙은 파일 서비스의 파일 ID를 쉼표로 이어 둔다(최대 5개)
create table if not exists inquiry_store_dispute (
	id bigint not null auto_increment,
	order_item_id bigint not null,
	buyer_member_id bigint not null,
	seller_member_id bigint not null,
	payment_amount bigint not null,
	type varchar(20) not null,
	status varchar(20) not null,
	buyer_statement varchar(1000) not null,
	buyer_evidence_file_ids varchar(200),
	seller_statement varchar(1000),
	seller_evidence_file_ids varchar(200),
	seller_responded_at datetime(6),
	decision varchar(10),
	refund_amount bigint,
	decision_reason varchar(500),
	decided_by bigint,
	decided_at datetime(6),
	refund_status varchar(20) not null,
	create_date datetime(6),
	modify_date datetime(6),
	primary key (id),
	unique key uk_store_dispute_item_type (order_item_id, type),
	index idx_store_dispute_buyer (buyer_member_id, id),
	index idx_store_dispute_seller (seller_member_id, id),
	index idx_store_dispute_status (status, id)
);
