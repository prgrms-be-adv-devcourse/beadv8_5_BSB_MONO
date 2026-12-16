-- 구매자 배송지(주소록) (CRC-38 M05). 회원당 최대 10개, 기본 배송지는 1개
-- 기본 배송지가 둘이 되지 않게 하는 것은 회원 행 잠금으로 한다(MemberAddressCommand). MySQL에는 조건부 유일 제약이 없다
-- 크루 표처럼 회원에 외래 키를 걸지 않고 ID 값만 둔다. 받는 사람 연락처는 암호문이라 255자
CREATE TABLE member_address (
	address_id BIGINT NOT NULL AUTO_INCREMENT,
	member_id BIGINT NOT NULL,
	recipient_name VARCHAR(50) NOT NULL,
	recipient_phone VARCHAR(255) NOT NULL,
	zipcode VARCHAR(10) NOT NULL,
	address VARCHAR(255) NOT NULL,
	address_detail VARCHAR(255),
	delivery_request VARCHAR(100),
	is_default BOOLEAN NOT NULL,
	created_at DATETIME(6) NOT NULL,
	updated_at DATETIME(6) NOT NULL,
	PRIMARY KEY (address_id)
);

-- 내 배송지 목록과 개수 세기
CREATE INDEX idx_member_address_member ON member_address (member_id);
