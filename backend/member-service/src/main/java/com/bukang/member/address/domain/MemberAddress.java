package com.bukang.member.address.domain;

import static jakarta.persistence.GenerationType.IDENTITY;
import static lombok.AccessLevel.PROTECTED;

import java.time.LocalDateTime;

import com.bukang.common.global.crypto.EncryptedStringConverter;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 구매자 배송지(주소록) (CRC-38 M05). 주문은 주문할 때 값을 복사해 가므로 여기를 고쳐도 이미 낸 주문은 바뀌지 않는다
 * 개수 제한과 기본 배송지 하나는 회원 행을 잠근 뒤 MemberAddressCommand가 지킨다
 */
@Entity
@Getter
@NoArgsConstructor(access = PROTECTED)
@Table(name = "member_address", indexes = @Index(name = "idx_member_address_member", columnList = "member_id"))
public class MemberAddress {
	public static final int MAX_PER_MEMBER = 10;

	@Id
	@GeneratedValue(strategy = IDENTITY)
	@Column(name = "address_id")
	private long id;

	@Column(name = "member_id", nullable = false)
	private long memberId;

	@Column(name = "recipient_name", nullable = false, length = 50)
	private String recipientName;

	// 주문의 받는 사람 연락처처럼 암호화해 저장한다 (BUK-94)
	@Convert(converter = EncryptedStringConverter.class)
	@Column(name = "recipient_phone", nullable = false, length = 255)
	private String recipientPhone;

	@Column(name = "zipcode", nullable = false, length = 10)
	private String zipcode;

	@Column(name = "address", nullable = false, length = 255)
	private String address;

	@Column(name = "address_detail", length = 255)
	private String addressDetail;

	@Column(name = "delivery_request", length = 100)
	private String deliveryRequest;

	@Column(name = "is_default", nullable = false)
	private boolean defaultAddress;

	@Column(name = "created_at", nullable = false)
	private LocalDateTime createdAt;

	@Column(name = "updated_at", nullable = false)
	private LocalDateTime updatedAt;

	public MemberAddress(long memberId, Fields fields, LocalDateTime now) {
		this.memberId = memberId;
		apply(fields);
		this.createdAt = now;
		this.updatedAt = now;
	}

	public void modify(Fields fields, LocalDateTime now) {
		apply(fields);
		this.updatedAt = now;
	}

	public void markDefault(boolean value, LocalDateTime now) {
		this.defaultAddress = value;
		this.updatedAt = now;
	}

	private void apply(Fields fields) {
		this.recipientName = fields.recipientName();
		this.recipientPhone = fields.recipientPhone();
		this.zipcode = fields.zipcode();
		this.address = fields.address();
		this.addressDetail = fields.addressDetail();
		this.deliveryRequest = fields.deliveryRequest();
	}

	// 요청 DTO에서 다듬은 값 묶음
	public record Fields(String recipientName, String recipientPhone, String zipcode, String address,
						 String addressDetail, String deliveryRequest) {
	}
}
