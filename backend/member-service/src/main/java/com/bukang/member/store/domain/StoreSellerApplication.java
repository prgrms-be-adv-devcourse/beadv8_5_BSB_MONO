package com.bukang.member.store.domain;

import static jakarta.persistence.EnumType.STRING;
import static jakarta.persistence.GenerationType.IDENTITY;
import static lombok.AccessLevel.PROTECTED;

import java.time.LocalDateTime;

import com.bukang.common.global.crypto.EncryptedStringConverter;
import com.bukang.common.global.jpa.entity.BaseEntity;
import com.bukang.member.store.domain.exception.StoreSellerBusinessRecheckNotAllowedException;
import com.bukang.member.store.domain.exception.StoreSellerNotReviewableException;
import com.bukang.member.store.domain.exception.StoreSellerPayoutAccountChangeNotAllowedException;
import com.bukang.member.store.domain.exception.StoreSellerPayoutAccountRecheckNotAllowedException;

import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 스토어 입점 신청 (CRC-34 M01). 대회 판매자(Seller)와 따로 둔다. 대회 판매자도 스토어는 새로 신청한다
 * 신청마다 새 행을 만들어 반려·부적격 뒤 재신청해도 이력이 남는다
 */
@Entity
@NoArgsConstructor(access = PROTECTED)
@Getter
@Table(
	name = "MEMBER_STORE_SELLER_APPLICATION",
	// 회원의 대기·승인 신청 확인, 가장 최근 신청 조회
	indexes = @Index(name = "idx_store_seller_app_member", columnList = "member_id, status")
)
public class StoreSellerApplication extends BaseEntity {
	public static final String WITHDRAWN_REJECT_REASON = "회원 탈퇴";

	@Id
	@GeneratedValue(strategy = IDENTITY)
	@Column(name = "application_id")
	private long id;

	// 회원과 같은 서비스지만 탈퇴 뒤에도 이력을 남기려고 ID만 둔다
	@Column(name = "member_id", nullable = false)
	private long memberId;

	@Column(name = "business_number", nullable = false, length = 20)
	private String businessNumber;

	// 통신판매업 신고번호. 지자체마다 모양이 달라 형식은 길이만 본다
	@Column(name = "mail_order_number", nullable = false, length = 50)
	private String mailOrderNumber;

	@Column(name = "business_name", nullable = false, length = 100)
	private String businessName;

	@Column(name = "representative_name", nullable = false, length = 50)
	private String representativeName;

	@Column(name = "payout_bank_code", nullable = false, length = 3)
	private String payoutBankCode;

	@Convert(converter = EncryptedStringConverter.class) // DB 저장 시 AES 암호화, 조회 시 복호화
	@Column(name = "payout_account_number", nullable = false, length = 255)
	private String payoutAccountNumber;

	@Enumerated(STRING)
	@Column(name = "status", nullable = false, columnDefinition = "varchar(20)")
	private StoreSellerApplicationStatus status;

	@Enumerated(STRING)
	@Column(name = "business_status", nullable = false, columnDefinition = "varchar(20)")
	private BusinessStatus businessStatus;

	// 조회 실패 코드. 재조회를 추적한다. 조회에 성공하면 비운다
	@Column(name = "business_lookup_failure", length = 30)
	private String businessLookupFailure;

	@Column(name = "business_checked_at", nullable = false)
	private LocalDateTime businessCheckedAt;

	@Column(name = "requested_at", nullable = false)
	private LocalDateTime requestedAt;

	@Column(name = "reviewed_at")
	private LocalDateTime reviewedAt;

	@Column(name = "reject_reason", length = 500)
	private String rejectReason;

	@Column(name = "reviewed_by")
	private Long reviewedBy;

	// 정산 계좌 예금주 확인 결과 (CRC-36 M03). 확인됨이 아니면 정산이 지급을 보류한다
	@Enumerated(STRING)
	@Column(name = "payout_account_status", nullable = false, columnDefinition = "varchar(20)")
	private PayoutAccountStatus payoutAccountStatus;

	@Column(name = "payout_account_checked_at")
	private LocalDateTime payoutAccountCheckedAt;

	public StoreSellerApplication(long memberId, String businessNumber, String mailOrderNumber, String businessName,
		String representativeName, String payoutBankCode, String payoutAccountNumber, BusinessStatusLookup lookup,
		PayoutAccountStatus payoutAccountStatus, LocalDateTime now) {
		this.memberId = memberId;
		this.businessNumber = formatBusinessNumber(businessNumber);
		this.mailOrderNumber = mailOrderNumber.strip();
		this.businessName = businessName;
		this.representativeName = representativeName;
		this.payoutBankCode = payoutBankCode;
		this.payoutAccountNumber = payoutAccountNumber;
		this.requestedAt = now;
		this.status = StoreSellerApplicationStatus.PENDING;
		applyLookup(lookup, now);
		this.payoutAccountStatus = payoutAccountStatus;
		this.payoutAccountCheckedAt = payoutAccountStatus == PayoutAccountStatus.UNVERIFIED ? null : now;
	}

	// 조회 실패·미확인으로 남은 계좌를 다시 확인한다 (CRC-36 M03). 불일치는 계좌를 바꿔야 해서 다시 묻지 않는다
	public void recheckPayoutAccount(PayoutAccountStatus result, LocalDateTime now) {
		if (!isPayoutAccountRecheckable()) {
			throw new StoreSellerPayoutAccountRecheckNotAllowedException();
		}
		this.payoutAccountStatus = result;
		this.payoutAccountCheckedAt = now;
	}

	// 정산 계좌를 바꾸고 새 확인 결과를 남긴다 (CRC-101). 불일치도 이 길로 풀린다
	public void changePayoutAccount(String bankCode, String accountNumber, PayoutAccountStatus result,
		LocalDateTime now) {
		if (!isOpen()) {
			throw new StoreSellerPayoutAccountChangeNotAllowedException();
		}
		this.payoutBankCode = bankCode;
		this.payoutAccountNumber = accountNumber;
		this.payoutAccountStatus = result;
		this.payoutAccountCheckedAt = now;
	}

	// 심사 대기이거나 승인된 신청. 정산 계좌를 다시 확인하거나 바꿀 수 있다
	public boolean isOpen() {
		return status == StoreSellerApplicationStatus.PENDING
			|| status == StoreSellerApplicationStatus.APPROVED;
	}

	public boolean isPayoutAccountRecheckable() {
		return isOpen() && (payoutAccountStatus == PayoutAccountStatus.LOOKUP_FAILED
			|| payoutAccountStatus == PayoutAccountStatus.UNVERIFIED);
	}

	public boolean matchesPayoutAccount(String bankCode, String accountNumber) {
		return payoutBankCode.equals(bankCode) && payoutAccountNumber.equals(accountNumber);
	}

	// 정산금을 보낼 수 있는지. 스토어 판매자이면서 계좌가 확인돼야 한다 (정책 9장 1-c)
	public boolean isPayable() {
		return isSellable() && payoutAccountStatus == PayoutAccountStatus.VERIFIED;
	}

	// 정산에 넘기는 지급 보류 사유. 지급할 수 있으면 null
	public String payoutHoldReason() {
		if (!isSellable()) {
			return "NOT_STORE_SELLER";
		}
		return payoutAccountStatus.holdReason();
	}

	public boolean isPayoutHeld() {
		return payoutAccountStatus == PayoutAccountStatus.MISMATCH
			|| payoutAccountStatus == PayoutAccountStatus.LOOKUP_FAILED;
	}

	// 조회 실패로 남은 대기 신청만 다시 조회한다
	public void recheckBusiness(BusinessStatusLookup lookup, LocalDateTime now) {
		if (!isRecheckable()) {
			throw new StoreSellerBusinessRecheckNotAllowedException();
		}
		applyLookup(lookup, now);
	}

	// 대기 중이면서 국세청이 정상이라고 답한 신청만 승인한다 (CRC-35 M02). 조회 실패는 재조회로 정상이 된 뒤 승인한다
	public void approve(long adminId, LocalDateTime now) {
		requirePending();
		if (businessStatus != BusinessStatus.NORMAL) {
			throw new StoreSellerNotReviewableException("국세청이 정상 사업자라고 답한 신청만 승인할 수 있습니다.");
		}
		review(adminId, now);
		this.status = StoreSellerApplicationStatus.APPROVED;
	}

	// 반려는 사업자 상태와 상관없이 대기 중이면 할 수 있다. 사유는 신청자가 내 신청 조회로 본다
	public void reject(long adminId, String reason, LocalDateTime now) {
		requirePending();
		review(adminId, now);
		this.status = StoreSellerApplicationStatus.REJECTED;
		this.rejectReason = reason;
	}

	// 스토어 상품을 등록·판매할 수 있는 판매자인지. 판매 정지는 M04에서 더한다
	public boolean isSellable() {
		return status == StoreSellerApplicationStatus.APPROVED;
	}

	// 신청자가 탈퇴하면 대기 신청을 반려한다. 심사한 관리자는 없어 reviewedBy는 비워 둔다
	public void rejectByWithdrawal(LocalDateTime now) {
		if (status != StoreSellerApplicationStatus.PENDING) {
			throw new IllegalStateException("대기 중 신청만 탈퇴 반려할 수 있습니다.");
		}
		this.status = StoreSellerApplicationStatus.REJECTED;
		this.reviewedAt = now;
		this.rejectReason = WITHDRAWN_REJECT_REASON;
	}

	public boolean isRecheckable() {
		return status == StoreSellerApplicationStatus.PENDING && businessStatus == BusinessStatus.LOOKUP_FAILED;
	}

	private void requirePending() {
		if (status != StoreSellerApplicationStatus.PENDING) {
			throw new StoreSellerNotReviewableException("이미 심사했거나 끝난 스토어 입점 신청입니다.");
		}
	}

	private void review(long adminId, LocalDateTime now) {
		this.reviewedBy = adminId;
		this.reviewedAt = now;
	}

	private void applyLookup(BusinessStatusLookup lookup, LocalDateTime now) {
		this.businessStatus = lookup.status();
		this.businessLookupFailure = lookup.failureCode();
		this.businessCheckedAt = now;
		if (lookup.status().isIneligible()) {
			this.status = StoreSellerApplicationStatus.INELIGIBLE;
		}
	}

	// 하이픈 유무와 상관없이 123-45-67890 모양으로 저장한다 (형식 검사는 요청 DTO에서 끝남)
	static String formatBusinessNumber(String businessNumber) {
		String digits = businessNumber.replace("-", "");
		return digits.substring(0, 3) + "-" + digits.substring(3, 5) + "-" + digits.substring(5);
	}

	public String businessNumberDigits() {
		return businessNumber.replace("-", "");
	}

	@Override
	public LocalDateTime getCreateDate() {
		return requestedAt;
	}

	@Override
	public LocalDateTime getModifyDate() {
		LocalDateTime latest = businessCheckedAt;
		if (reviewedAt != null && reviewedAt.isAfter(latest)) {
			latest = reviewedAt;
		}
		if (payoutAccountCheckedAt != null && payoutAccountCheckedAt.isAfter(latest)) {
			latest = payoutAccountCheckedAt;
		}
		return latest;
	}
}
