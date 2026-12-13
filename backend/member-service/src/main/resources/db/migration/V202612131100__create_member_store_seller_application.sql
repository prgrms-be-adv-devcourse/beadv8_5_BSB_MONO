-- 스토어 입점 신청 (CRC-34 M01)
-- 대회 판매자 신청(member_seller)과 따로 둔다. 대회 판매자도 스토어는 새로 신청한다
-- 신청마다 새 행이다. 반려·사업자 부적격 뒤 재신청하면 한 회원에 행이 여러 개다
-- 계좌번호는 회원 서비스 암호화 설정(EncryptedStringConverter)으로 암호화해 저장한다
CREATE TABLE member_store_seller_application (
	application_id BIGINT NOT NULL AUTO_INCREMENT,
	member_id BIGINT NOT NULL,
	business_number VARCHAR(20) NOT NULL,
	mail_order_number VARCHAR(50) NOT NULL,
	business_name VARCHAR(100) NOT NULL,
	representative_name VARCHAR(50) NOT NULL,
	payout_bank_code VARCHAR(3) NOT NULL,
	payout_account_number VARCHAR(255) NOT NULL,
	status VARCHAR(20) NOT NULL,
	business_status VARCHAR(20) NOT NULL,
	business_lookup_failure VARCHAR(30),
	business_checked_at DATETIME(6) NOT NULL,
	requested_at DATETIME(6) NOT NULL,
	reviewed_at DATETIME(6),
	reject_reason VARCHAR(500),
	reviewed_by BIGINT,
	PRIMARY KEY (application_id)
);

-- 회원의 대기·승인 신청 확인, 가장 최근 신청 조회 (StoreSellerApplication의 @Index)
CREATE INDEX idx_store_seller_app_member ON member_store_seller_application (member_id, status);
