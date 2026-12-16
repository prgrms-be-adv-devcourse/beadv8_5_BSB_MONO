package com.bukang.inquiry.store.app;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.bukang.inquiry.domain.exception.InquiryAdminForbiddenException;
import com.bukang.inquiry.out.member.MemberAdminPort;
import com.bukang.inquiry.store.domain.StoreDispute;
import com.bukang.inquiry.store.domain.StoreDisputeStatus;
import com.bukang.inquiry.store.domain.StoreDisputeType;
import com.bukang.inquiry.store.domain.exception.StoreDisputeEvidenceNotFoundException;
import com.bukang.inquiry.store.domain.exception.StoreDisputeNotAllowedException;
import com.bukang.inquiry.store.domain.exception.StoreDisputeNotFoundException;
import com.bukang.inquiry.store.domain.exception.StoreDisputeOrderItemNotFoundException;
import com.bukang.inquiry.store.dto.StoreDisputeCreateRequestDto;
import com.bukang.inquiry.store.dto.StoreDisputeDecisionRequestDto;
import com.bukang.inquiry.store.dto.StoreDisputeDto;
import com.bukang.inquiry.store.dto.StoreDisputeEvidenceViewDto;
import com.bukang.inquiry.store.dto.StoreDisputeSellerResponseRequestDto;
import com.bukang.inquiry.store.out.StoreDisputeFilePort;
import com.bukang.inquiry.store.out.StoreDisputeRepository;
import com.bukang.inquiry.store.out.StoreOrderItem;
import com.bukang.inquiry.store.out.StoreOrderItemLookupPort;

import lombok.RequiredArgsConstructor;

/**
 * 스토어 반품 거절 이의·미수취 분쟁 입구 (CRC-43 M10)
 * 주문·회원 서비스 확인은 DB 트랜잭션 밖에서 끝내고, 저장은 StoreDisputeCommand의 트랜잭션에서 한다
 * 분쟁은 구매자 본인, 그 판매자, 관리자만 본다. 진술·증빙은 공개하지 않는다
 */
@Service
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@RequiredArgsConstructor
public class StoreDisputeFacade {
	private final StoreOrderItemLookupPort orderItemLookupPort;
	private final MemberAdminPort memberAdminPort;
	private final StoreDisputeFilePort disputeFilePort;
	private final StoreDisputeRepository disputeRepository;
	private final StoreDisputeCommand command;

	// 본인 주문 상품만 접수한다(남의 것은 없는 것처럼 404). 반품 거절 이의는 거절된 반품만, 미수취는 배송이 시작된 것만 받는다
	public StoreDisputeDto create(long buyerMemberId, StoreDisputeCreateRequestDto request) {
		StoreDispute.validateEvidenceFileIds(request.evidenceFileIds());
		StoreOrderItem item = orderItemLookupPort.findOrderItem(request.orderItemId())
			.filter(found -> found.buyerMemberId() == buyerMemberId)
			.orElseThrow(StoreDisputeOrderItemNotFoundException::new);
		boolean allowed = switch (request.type()) {
			case RETURN_REJECTED -> item.returnRejected();
			case NOT_RECEIVED -> item.shipped();
		};
		if (!allowed) {
			throw new StoreDisputeNotAllowedException();
		}
		return command.create(StoreDispute.submit(request.orderItemId(), buyerMemberId, item.sellerMemberId(),
			item.paymentAmount(), request.type(), request.statement(), request.evidenceFileIds()));
	}

	public List<StoreDisputeDto> findMine(long buyerMemberId) {
		return toDtos(disputeRepository.findAllByBuyerMemberIdOrderByIdDesc(buyerMemberId));
	}

	// 구매자·판매자는 자기 분쟁만, 관리자는 모든 분쟁을 본다
	public StoreDisputeDto findOne(long memberId, long disputeId) {
		StoreDispute dispute = findVisibleDispute(memberId, disputeId);
		return StoreDisputeDto.from(dispute);
	}

	// 구매자·판매자·관리자에게만 이 분쟁에 첨부된 증빙 파일의 30분 보기 주소를 대리 발급한다 (CRC-102)
	public StoreDisputeEvidenceViewDto evidenceViewUrl(long memberId, long disputeId, long fileId) {
		StoreDispute dispute = findVisibleDispute(memberId, disputeId);
		if (!dispute.hasEvidenceFile(fileId)) {
			throw new StoreDisputeEvidenceNotFoundException();
		}
		return new StoreDisputeEvidenceViewDto(fileId, disputeFilePort.viewUrl(fileId));
	}

	private StoreDispute findVisibleDispute(long memberId, long disputeId) {
		StoreDispute dispute = disputeRepository.findById(disputeId).orElseThrow(StoreDisputeNotFoundException::new);
		if (!dispute.isPartyOf(memberId) && !memberAdminPort.isAdmin(memberId)) {
			throw new StoreDisputeNotFoundException();
		}
		return dispute;
	}

	public List<StoreDisputeDto> findForSeller(long sellerMemberId) {
		return toDtos(disputeRepository.findAllBySellerMemberIdOrderByIdDesc(sellerMemberId));
	}

	public StoreDisputeDto respondBySeller(long sellerMemberId, long disputeId,
		StoreDisputeSellerResponseRequestDto request) {
		StoreDispute.validateEvidenceFileIds(request.evidenceFileIds());
		return command.respondBySeller(sellerMemberId, disputeId, request);
	}

	// shortcut: 관리자 목록에 페이지가 없다, 분쟁이 쌓이면 문의 관리자 목록처럼 페이지를 붙인다
	public List<StoreDisputeDto> findForAdmin(long adminId, StoreDisputeStatus status) {
		requireAdmin(adminId);
		return toDtos(status == null ? disputeRepository.findAllByOrderByIdDesc()
			: disputeRepository.findAllByStatusOrderByIdDesc(status));
	}

	public StoreDisputeDto decide(long adminId, long disputeId, StoreDisputeDecisionRequestDto request) {
		requireAdmin(adminId);
		return command.decide(adminId, disputeId, request);
	}

	private void requireAdmin(long memberId) {
		if (!memberAdminPort.isAdmin(memberId)) {
			throw new InquiryAdminForbiddenException();
		}
	}

	private static List<StoreDisputeDto> toDtos(List<StoreDispute> disputes) {
		return disputes.stream().map(StoreDisputeDto::from).toList();
	}
}
