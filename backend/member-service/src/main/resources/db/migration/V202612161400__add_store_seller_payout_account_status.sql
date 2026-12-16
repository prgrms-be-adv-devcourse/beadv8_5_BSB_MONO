-- 스토어 정산 계좌 예금주 확인 결과 (CRC-36 M03). 확인됨이 아니면 정산이 지급을 보류한다
-- 이 칸 전에 만든 신청은 아직 묻지 않은 것(UNVERIFIED)으로 둔다
ALTER TABLE member_store_seller_application
	ADD COLUMN payout_account_status VARCHAR(20) NOT NULL DEFAULT 'UNVERIFIED';

ALTER TABLE member_store_seller_application
	ADD COLUMN payout_account_checked_at DATETIME(6);
