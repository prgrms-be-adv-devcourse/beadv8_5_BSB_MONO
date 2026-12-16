package com.bukang.inquiry.store.domain;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Collectors;

import com.bukang.common.global.jpa.entity.BaseIdAndTime;
import com.bukang.inquiry.store.domain.exception.StoreDisputeEvidenceInvalidException;
import com.bukang.inquiry.store.domain.exception.StoreDisputeRefundAmountInvalidException;
import com.bukang.inquiry.store.domain.exception.StoreDisputeStateConflictException;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 스토어 주문 상품의 반품 거절 이의·미수취 분쟁 (CRC-43 M10)
 * 구매자 진술·증빙 → 판매자 소명·증빙 → 관리자 판단과 사유를 한 행에 남긴다
 * 소비자 분쟁 기록이라 3년 보관한다(정책 13장 1-b). 지우는 API를 두지 않는다
 */
@Entity
@Table(name = "inquiry_store_dispute",
	uniqueConstraints = @UniqueConstraint(name = "uk_store_dispute_item_type", columnNames = {"order_item_id", "type"}),
	indexes = {
		@Index(name = "idx_store_dispute_buyer", columnList = "buyer_member_id, id"),
		@Index(name = "idx_store_dispute_seller", columnList = "seller_member_id, id"),
		@Index(name = "idx_store_dispute_status", columnList = "status, id")
	})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StoreDispute extends BaseIdAndTime {
	public static final int MAX_STATEMENT_LENGTH = 1000;
	public static final int MAX_REASON_LENGTH = 500;
	public static final int MAX_EVIDENCE_FILES = 5;

	@Column(name = "order_item_id", nullable = false)
	private long orderItemId;

	@Column(name = "buyer_member_id", nullable = false)
	private long buyerMemberId;

	// 접수할 때 주문 서비스에서 받아 둔다. 판매자 권한은 「요청한 회원 = 이 값」으로 확인한다
	@Column(name = "seller_member_id", nullable = false)
	private long sellerMemberId;

	// 접수할 때 주문 상품 결제액. 관리자 환불 금액의 상한이다
	@Column(name = "payment_amount", nullable = false)
	private long paymentAmount;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private StoreDisputeType type;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private StoreDisputeStatus status;

	@Column(name = "buyer_statement", nullable = false, length = MAX_STATEMENT_LENGTH)
	private String buyerStatement;

	// 파일 서비스의 파일 ID를 쉼표로 이어 둔다. 비공개라 당사자와 관리자만 본다
	@Column(name = "buyer_evidence_file_ids", length = 200)
	private String buyerEvidenceFileIds;

	@Column(name = "seller_statement", length = MAX_STATEMENT_LENGTH)
	private String sellerStatement;

	@Column(name = "seller_evidence_file_ids", length = 200)
	private String sellerEvidenceFileIds;

	@Column(name = "seller_responded_at")
	private LocalDateTime sellerRespondedAt;

	@Enumerated(EnumType.STRING)
	@Column(length = 10)
	private StoreDisputeDecision decision;

	@Column(name = "refund_amount")
	private Long refundAmount;

	@Column(name = "decision_reason", length = MAX_REASON_LENGTH)
	private String decisionReason;

	@Column(name = "decided_by")
	private Long decidedBy;

	@Column(name = "decided_at")
	private LocalDateTime decidedAt;

	@Enumerated(EnumType.STRING)
	@Column(name = "refund_status", nullable = false, length = 20)
	private StoreDisputeRefundStatus refundStatus;

	public static StoreDispute submit(long orderItemId, long buyerMemberId, long sellerMemberId, long paymentAmount,
		StoreDisputeType type, String statement, List<Long> evidenceFileIds) {
		StoreDispute dispute = new StoreDispute();
		dispute.orderItemId = orderItemId;
		dispute.buyerMemberId = buyerMemberId;
		dispute.sellerMemberId = sellerMemberId;
		dispute.paymentAmount = paymentAmount;
		dispute.type = type;
		dispute.status = StoreDisputeStatus.SUBMITTED;
		dispute.buyerStatement = statement;
		dispute.buyerEvidenceFileIds = join(evidenceFileIds);
		dispute.refundStatus = StoreDisputeRefundStatus.NOT_NEEDED;
		return dispute;
	}

	// 판매자 소명은 판단 전에 한 번만 받는다
	public void respondBySeller(String statement, List<Long> evidenceFileIds, LocalDateTime now) {
		if (status != StoreDisputeStatus.SUBMITTED) {
			throw new StoreDisputeStateConflictException();
		}
		this.sellerStatement = statement;
		this.sellerEvidenceFileIds = join(evidenceFileIds);
		this.sellerRespondedAt = now;
		this.status = StoreDisputeStatus.SELLER_RESPONDED;
	}

	// 판단은 한 번만 한다. 환불이면 금액이 결제액 이하여야 하고, 기각에는 환불 금액을 받지 않는다
	public void decide(long adminId, StoreDisputeDecision decision, Long refundAmount, String reason,
		LocalDateTime now) {
		if (decision == null) {
			throw new IllegalArgumentException("판단은 비울 수 없습니다.");
		}
		if (status == StoreDisputeStatus.DECIDED) {
			throw new StoreDisputeStateConflictException();
		}
		boolean refund = decision == StoreDisputeDecision.REFUND;
		if (refund && (refundAmount == null || refundAmount < 1 || refundAmount > paymentAmount)) {
			throw new StoreDisputeRefundAmountInvalidException();
		}
		if (!refund && refundAmount != null) {
			throw new StoreDisputeRefundAmountInvalidException("기각 판단에는 환불 금액을 입력할 수 없습니다.");
		}
		this.decision = decision;
		this.refundAmount = refund ? refundAmount : null;
		this.decisionReason = reason;
		this.decidedBy = adminId;
		this.decidedAt = now;
		this.status = StoreDisputeStatus.DECIDED;
		this.refundStatus = refund ? StoreDisputeRefundStatus.PENDING : StoreDisputeRefundStatus.NOT_NEEDED;
	}

	public boolean isPartyOf(long memberId) {
		return buyerMemberId == memberId || sellerMemberId == memberId;
	}

	// 이 분쟁의 구매자·판매자 증빙 중 하나인지 확인한다 (다른 분쟁·기록증 파일 대리 조회 차단)
	public boolean hasEvidenceFile(long fileId) {
		return buyerEvidenceFileIdList().contains(fileId) || sellerEvidenceFileIdList().contains(fileId);
	}

	public static void validateEvidenceFileIds(List<Long> fileIds) {
		if (fileIds == null || fileIds.isEmpty()) {
			return;
		}
		if (new HashSet<>(fileIds).size() != fileIds.size()) {
			throw new StoreDisputeEvidenceInvalidException("같은 증빙 파일을 두 번 첨부할 수 없습니다.");
		}
	}

	public List<Long> buyerEvidenceFileIdList() {
		return split(buyerEvidenceFileIds);
	}

	public List<Long> sellerEvidenceFileIdList() {
		return split(sellerEvidenceFileIds);
	}

	private static String join(List<Long> fileIds) {
		if (fileIds == null || fileIds.isEmpty()) {
			return null;
		}
		validateEvidenceFileIds(fileIds);
		return fileIds.stream().map(String::valueOf).collect(Collectors.joining(","));
	}

	private static List<Long> split(String fileIds) {
		if (fileIds == null || fileIds.isBlank()) {
			return List.of();
		}
		return Arrays.stream(fileIds.split(",")).map(Long::valueOf).toList();
	}
}
