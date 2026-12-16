package com.bukang.inquiry.store.app;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bukang.common.global.eventpublisher.EventPublisher;
import com.bukang.inquiry.store.domain.StoreDispute;
import com.bukang.inquiry.store.domain.exception.StoreDisputeDuplicateException;
import com.bukang.inquiry.store.domain.exception.StoreDisputeNotFoundException;
import com.bukang.inquiry.store.dto.StoreDisputeDecisionRequestDto;
import com.bukang.inquiry.store.dto.StoreDisputeDto;
import com.bukang.inquiry.store.dto.StoreDisputeSellerResponseRequestDto;
import com.bukang.inquiry.store.out.StoreDisputeRepository;

import lombok.RequiredArgsConstructor;

// 스토어 분쟁의 저장 (CRC-43 M10). 다른 서비스 확인은 StoreDisputeFacade가 트랜잭션 밖에서 끝낸다
@Service
@Transactional
@RequiredArgsConstructor
public class StoreDisputeCommand {
	private final Clock clock;
	private final StoreDisputeRepository disputeRepository;
	private final EventPublisher eventPublisher;

	// 같은 주문 상품·종류는 유일 제약으로 한 번만 저장한다. 동시에 두 번 접수해도 하나만 남는다
	public StoreDisputeDto create(StoreDispute dispute) {
		StoreDispute saved;
		try {
			saved = disputeRepository.saveAndFlush(dispute);
		} catch (DataIntegrityViolationException exception) {
			if (isDuplicateConstraint(exception)) {
				throw new StoreDisputeDuplicateException();
			}
			throw exception;
		}
		eventPublisher.publish(StoreDisputeNotifications.received(saved));
		return StoreDisputeDto.from(saved);
	}

	// 그 분쟁의 판매자만 소명한다. 남의 분쟁은 없는 분쟁처럼 404다
	public StoreDisputeDto respondBySeller(long sellerMemberId, long disputeId,
		StoreDisputeSellerResponseRequestDto request) {
		StoreDispute dispute = findForUpdate(disputeId);
		if (dispute.getSellerMemberId() != sellerMemberId) {
			throw new StoreDisputeNotFoundException();
		}
		dispute.respondBySeller(request.statement(), request.evidenceFileIds(), now());
		return StoreDisputeDto.from(dispute);
	}

	public StoreDisputeDto decide(long adminId, long disputeId, StoreDisputeDecisionRequestDto request) {
		StoreDispute dispute = findForUpdate(disputeId);
		dispute.decide(adminId, request.decision(), request.refundAmount(), request.reason(), now());
		eventPublisher.publish(StoreDisputeNotifications.decidedToBuyer(dispute));
		eventPublisher.publish(StoreDisputeNotifications.decidedToSeller(dispute));
		return StoreDisputeDto.from(dispute);
	}

	private StoreDispute findForUpdate(long disputeId) {
		return disputeRepository.findByIdForUpdate(disputeId).orElseThrow(StoreDisputeNotFoundException::new);
	}

	private LocalDateTime now() {
		return LocalDateTime.now(clock);
	}

	// 다른 무결성 오류(길이·NOT NULL 등)를 중복 접수로 가리지 않도록 유니크 제약 이름만 409로 바꾼다
	private static boolean isDuplicateConstraint(DataIntegrityViolationException exception) {
		String message = exception.getMostSpecificCause().getMessage();
		return message != null && message.toLowerCase(Locale.ROOT).contains("uk_store_dispute_item_type");
	}
}
