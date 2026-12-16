package com.bukang.inquiry.store.in;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import com.bukang.inquiry.store.app.StoreDisputeFacade;
import com.bukang.inquiry.store.domain.StoreDisputeDecision;
import com.bukang.inquiry.store.domain.StoreDisputeStatus;
import com.bukang.inquiry.store.domain.StoreDisputeType;
import com.bukang.inquiry.store.domain.exception.StoreDisputeDuplicateException;
import com.bukang.inquiry.store.domain.exception.StoreDisputeEvidenceConflictException;
import com.bukang.inquiry.store.domain.exception.StoreDisputeEvidenceForbiddenException;
import com.bukang.inquiry.store.domain.exception.StoreDisputeEvidenceNotFoundException;
import com.bukang.inquiry.store.domain.exception.StoreDisputeStateConflictException;
import com.bukang.inquiry.store.dto.StoreDisputeCreateRequestDto;
import com.bukang.inquiry.store.dto.StoreDisputeDecisionRequestDto;
import com.bukang.inquiry.store.dto.StoreDisputeSellerResponseRequestDto;
import com.bukang.inquiry.store.out.StoreDisputeFilePort;
import com.bukang.inquiry.store.out.StoreDisputeRepository;
import com.bukang.inquiry.store.out.StoreOrderItem;
import com.bukang.inquiry.support.InquiryTestBase;
import com.bukang.inquiry.support.StubStoreDisputeFilePort;
import com.bukang.inquiry.support.StubStoreOrderItemLookupPort;
import com.jayway.jsonpath.JsonPath;

// 스토어 반품 거절 이의·미수취 분쟁 (CRC-43 M10). 회원 1(ME)이 판매자 10(SELLER)에게 산 주문 상품 7001로 확인한다
class ApiV1StoreDisputeTest extends InquiryTestBase {
	private static final String STORE = BASE + "/store";
	private static final long ITEM = 7001L;
	private static final long NOT_SHIPPED_ITEM = 7002L;

	@Autowired
	private StubStoreOrderItemLookupPort orderItemLookupPort;
	@Autowired
	private StubStoreDisputeFilePort disputeFilePort;
	@Autowired
	private StoreDisputeRepository disputeRepository;
	@Autowired
	private StoreDisputeFacade disputeFacade;

	@BeforeEach
	void setUpItems() {
		disputeRepository.deleteAll();
		orderItemLookupPort.clear();
		disputeFilePort.clear();
		orderItemLookupPort.item(ITEM, new StoreOrderItem(ME, SELLER, 30_000L, true, true));
		orderItemLookupPort.item(NOT_SHIPPED_ITEM, new StoreOrderItem(ME, SELLER, 30_000L, false, false));
	}

	@Test
	@DisplayName("구매자 접수 → 판매자 소명 → 관리자 환불 판단. 판단은 환불 대기로 남아 실제 환불과 구분되고 양쪽에 알린다")
	void fullFlow() throws Exception {
		long disputeId = idOf(create(ME, ITEM, "RETURN_REJECTED")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.message").value("분쟁을 접수했습니다."))
			.andExpect(jsonPath("$.data.status").value("SUBMITTED"))
			.andExpect(jsonPath("$.data.sellerMemberId").value(SELLER))
			.andExpect(jsonPath("$.data.buyerEvidenceFileIds[0]").value(31)));
		verify(kafkaTemplate, timeout(3000).times(1)).send(any(ProducerRecord.class));

		postAs(STORE + "/seller/disputes/" + disputeId + "/response", SELLER,
			"{\"statement\": \"착용 흔적이 있습니다.\", \"evidenceFileIds\": [41]}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("SELLER_RESPONDED"))
			.andExpect(jsonPath("$.data.sellerEvidenceFileIds[0]").value(41));

		decide(ADMIN, disputeId, "REFUND", 30000L)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("DECIDED"))
			.andExpect(jsonPath("$.data.decision").value("REFUND"))
			.andExpect(jsonPath("$.data.refundAmount").value(30000))
			.andExpect(jsonPath("$.data.refundStatus").value("PENDING"));
		@SuppressWarnings("unchecked")
		ArgumentCaptor<ProducerRecord<String, String>> captor = ArgumentCaptor.forClass(ProducerRecord.class);
		verify(kafkaTemplate, timeout(3000).times(3)).send(captor.capture());
		List<ProducerRecord<String, String>> sent = captor.getAllValues();
		assertThat(sent.get(0).key()).isEqualTo(String.valueOf(SELLER));
		assertThat(sent.get(0).value()).contains("INQUIRY_RECEIVED")
			.contains("/seller/store/disputes/" + disputeId);
		assertThat(sent.subList(1, 3)).extracting(ProducerRecord::key)
			.containsExactlyInAnyOrder(String.valueOf(ME), String.valueOf(SELLER));
		assertThat(sent.subList(1, 3)).allSatisfy(record ->
			assertThat(record.value()).contains("INQUIRY_ANSWERED"));

		getAs(STORE + "/disputes/" + disputeId, ME)
			.andExpect(jsonPath("$.data.decisionReason").value("개봉만으로는 사용으로 보지 않습니다."));

		assertThat(disputeFilePort.linkCalls()).containsExactly(
			new StubStoreDisputeFilePort.LinkCall(StoreDisputeFilePort.BUYER_REF_TYPE, disputeId, ME,
				List.of(31L, 32L)),
			new StubStoreDisputeFilePort.LinkCall(StoreDisputeFilePort.SELLER_REF_TYPE, disputeId, SELLER,
				List.of(41L)));
	}

	@Test
	@DisplayName("증빙 보기 주소는 구매자·그 판매자·관리자에게만 이 분쟁의 파일로 대리 발급하고, 남이나 다른 파일은 404다")
	void evidenceViewUrlGuards() throws Exception {
		long disputeId = idOf(create(ME, ITEM, "RETURN_REJECTED").andExpect(status().isCreated()));
		postAs(STORE + "/seller/disputes/" + disputeId + "/response", SELLER,
			"{\"statement\": \"소명합니다.\", \"evidenceFileIds\": [41]}").andExpect(status().isOk());

		getAs(STORE + "/disputes/" + disputeId + "/evidence/31/view-url", ME)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.fileId").value(31))
			.andExpect(jsonPath("$.data.url").value("http://stub-file/files/31?X-Amz-Signature=stub-get"));
		getAs(STORE + "/disputes/" + disputeId + "/evidence/31/view-url", SELLER)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.url").isNotEmpty());
		getAs(STORE + "/disputes/" + disputeId + "/evidence/41/view-url", ADMIN)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.fileId").value(41));

		disputeFilePort.clear();
		getAs(STORE + "/disputes/" + disputeId + "/evidence/31/view-url", OTHER)
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORE_DISPUTE_NOT_FOUND"));
		getAs(STORE + "/disputes/" + disputeId + "/evidence/31/view-url", OTHER_SELLER)
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORE_DISPUTE_NOT_FOUND"));
		getAs(STORE + "/disputes/" + disputeId + "/evidence/999/view-url", ME)
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORE_DISPUTE_EVIDENCE_NOT_FOUND"));
		getAs(STORE + "/disputes/" + disputeId + "/evidence/999/view-url", ADMIN)
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORE_DISPUTE_EVIDENCE_NOT_FOUND"));
		assertThat(disputeFilePort.viewCalls()).isEmpty();

		disputeFilePort.setUnavailable(true);
		getAs(STORE + "/disputes/" + disputeId + "/evidence/31/view-url", SELLER)
			.andExpect(status().isServiceUnavailable());

		disputeFilePort.failViewWith(StoreDisputeEvidenceNotFoundException::new);
		getAs(STORE + "/disputes/" + disputeId + "/evidence/31/view-url", SELLER)
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORE_DISPUTE_EVIDENCE_NOT_FOUND"));

		mockMvc.perform(get(STORE + "/disputes/" + disputeId + "/evidence/31/view-url"))
			.andExpect(status().isUnauthorized());

		// 다른 분쟁에 실제로 첨부된 증빙 ID도 이 분쟁 경로로는 404로 막는다
		disputeFilePort.clear();
		postAs(STORE + "/disputes", ME, """
			{"orderItemId": %d, "type": "NOT_RECEIVED", "statement": "다른 분쟁", "evidenceFileIds": [77]}"""
			.formatted(ITEM))
			.andExpect(status().isCreated());
		disputeFilePort.clear();
		getAs(STORE + "/disputes/" + disputeId + "/evidence/77/view-url", ME)
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORE_DISPUTE_EVIDENCE_NOT_FOUND"));
		assertThat(disputeFilePort.viewCalls()).isEmpty();
	}

	@Test
	@DisplayName("중복 증빙은 400이고, 증빙 연결이 실패하면 접수·소명이 롤백되고 알림도 보내지 않는다")
	void evidenceLinkGuardsAndRollback() throws Exception {
		postAs(STORE + "/disputes", ME, """
			{"orderItemId": %d, "type": "RETURN_REJECTED", "statement": "중복 증빙", "evidenceFileIds": [31, 31]}"""
			.formatted(ITEM))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("STORE_DISPUTE_EVIDENCE_INVALID"));
		assertThat(disputeRepository.count()).isZero();
		assertThat(disputeFilePort.linkCalls()).isEmpty();

		disputeFilePort.failLinkWith(StoreDisputeEvidenceForbiddenException::new);
		create(ME, ITEM, "RETURN_REJECTED")
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("STORE_DISPUTE_EVIDENCE_FORBIDDEN"));
		assertThat(disputeRepository.count()).isZero();
		verify(kafkaTemplate, never()).send(any(ProducerRecord.class));

		disputeFilePort.failLinkWith(StoreDisputeEvidenceConflictException::new);
		create(ME, ITEM, "RETURN_REJECTED")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("STORE_DISPUTE_EVIDENCE_CONFLICT"));
		assertThat(disputeRepository.count()).isZero();

		disputeFilePort.setUnavailable(true);
		create(ME, ITEM, "RETURN_REJECTED").andExpect(status().isServiceUnavailable());
		assertThat(disputeRepository.count()).isZero();

		disputeFilePort.clear();
		long disputeId = idOf(postAs(STORE + "/disputes", ME, """
			{"orderItemId": %d, "type": "RETURN_REJECTED", "statement": "증빙 없음", "evidenceFileIds": []}"""
			.formatted(ITEM))
			.andExpect(status().isCreated()));
		assertThat(disputeFilePort.linkCalls()).isEmpty();

		disputeFilePort.setUnavailable(true);
		postAs(STORE + "/seller/disputes/" + disputeId + "/response", SELLER,
			"{\"statement\": \"증빙 연결 실패\", \"evidenceFileIds\": [41]}")
			.andExpect(status().isServiceUnavailable());
		assertThat(disputeRepository.findById(disputeId).orElseThrow().getStatus())
			.isEqualTo(StoreDisputeStatus.SUBMITTED);

		disputeFilePort.clear();
		postAs(STORE + "/seller/disputes/" + disputeId + "/response", SELLER,
			"{\"statement\": \"중복 증빙\", \"evidenceFileIds\": [41, 41]}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("STORE_DISPUTE_EVIDENCE_INVALID"));
		assertThat(disputeRepository.findById(disputeId).orElseThrow().getStatus())
			.isEqualTo(StoreDisputeStatus.SUBMITTED);
		assertThat(disputeFilePort.linkCalls()).isEmpty();

		disputeFilePort.failLinkWith(StoreDisputeEvidenceForbiddenException::new);
		postAs(STORE + "/seller/disputes/" + disputeId + "/response", SELLER,
			"{\"statement\": \"남의 증빙\", \"evidenceFileIds\": [41]}")
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("STORE_DISPUTE_EVIDENCE_FORBIDDEN"));
		assertThat(disputeRepository.findById(disputeId).orElseThrow().getSellerStatement()).isNull();

		disputeFilePort.clear();
		postAs(STORE + "/seller/disputes/" + disputeId + "/response", SELLER,
			"{\"statement\": \"증빙 없는 소명\", \"evidenceFileIds\": []}")
			.andExpect(status().isOk());
		assertThat(disputeFilePort.linkCalls()).isEmpty();
	}

	@Test
	@DisplayName("남의 주문 상품·없는 주문 상품은 404이고, 접수 조건이 아니면 409, 같은 분쟁을 두 번 접수하면 409다")
	void createGuards() throws Exception {
		create(OTHER, ITEM, "RETURN_REJECTED")
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORE_DISPUTE_ORDER_ITEM_NOT_FOUND"));
		create(ME, 9999L, "NOT_RECEIVED").andExpect(status().isNotFound());
		create(ME, NOT_SHIPPED_ITEM, "RETURN_REJECTED")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("STORE_DISPUTE_NOT_ALLOWED"));
		create(ME, NOT_SHIPPED_ITEM, "NOT_RECEIVED").andExpect(status().isConflict());

		create(ME, ITEM, "NOT_RECEIVED").andExpect(status().isCreated());
		create(ME, ITEM, "NOT_RECEIVED")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("STORE_DISPUTE_DUPLICATE"));
		create(ME, ITEM, "RETURN_REJECTED").andExpect(status().isCreated());
	}

	@Test
	@DisplayName("진술·증빙은 구매자·그 판매자·관리자만 보고, 다른 회원·다른 판매자는 404다")
	void evidenceIsPrivate() throws Exception {
		long disputeId = idOf(create(ME, ITEM, "RETURN_REJECTED"));

		getAs(STORE + "/disputes/" + disputeId, ME).andExpect(status().isOk());
		getAs(STORE + "/disputes/" + disputeId, SELLER).andExpect(status().isOk());
		getAs(STORE + "/disputes/" + disputeId, ADMIN).andExpect(status().isOk());
		getAs(STORE + "/disputes/" + disputeId, OTHER)
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORE_DISPUTE_NOT_FOUND"));
		getAs(STORE + "/disputes/" + disputeId, OTHER_SELLER).andExpect(status().isNotFound());
		postAs(STORE + "/seller/disputes/" + disputeId + "/response", OTHER_SELLER, "{\"statement\": \"남의 분쟁\"}")
			.andExpect(status().isNotFound());
		getAs(STORE + "/seller/disputes", OTHER_SELLER).andExpect(jsonPath("$.data.length()").value(0));
		getAs(STORE + "/disputes/me", OTHER).andExpect(jsonPath("$.data.length()").value(0));
	}

	@Test
	@DisplayName("관리자만 판단하고, 환불 금액은 1원 이상 결제액 이하이며, 기각은 환불 없음이고 다시 판단하면 409다")
	void decisionGuards() throws Exception {
		long disputeId = idOf(create(ME, ITEM, "NOT_RECEIVED"));

		decide(SELLER, disputeId, "REFUND", 1000L)
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("INQUIRY_ADMIN_FORBIDDEN"));
		decide(ADMIN, disputeId, "REFUND", 30001L)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("STORE_DISPUTE_REFUND_AMOUNT_INVALID"));
		decide(ADMIN, disputeId, "REFUND", null).andExpect(status().isBadRequest());
		decide(ADMIN, disputeId, "DISMISS", 1000L)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("STORE_DISPUTE_REFUND_AMOUNT_INVALID"));

		decide(ADMIN, disputeId, "DISMISS", null)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.refundAmount").isEmpty())
			.andExpect(jsonPath("$.data.refundStatus").value("NOT_NEEDED"));
		decide(ADMIN, disputeId, "REFUND", 1000L)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("STORE_DISPUTE_STATE_CONFLICT"));
		postAs(STORE + "/seller/disputes/" + disputeId + "/response", SELLER, "{\"statement\": \"늦은 소명\"}")
			.andExpect(status().isConflict());
		getAs(STORE + "/admin/disputes?status=DECIDED", ADMIN).andExpect(jsonPath("$.data.length()").value(1));
		getAs(STORE + "/admin/disputes", SELLER).andExpect(status().isForbidden());
	}

	@Test
	@DisplayName("주문 서비스에 닿지 못하면 503이고 저장하지 않는다")
	void orderServiceDown() throws Exception {
		orderItemLookupPort.setUnavailable(true);

		create(ME, ITEM, "RETURN_REJECTED").andExpect(status().isServiceUnavailable());
		assertThat(disputeRepository.count()).isZero();
	}

	@RepeatedTest(3)
	@DisplayName("같은 주문 상품에 같은 분쟁을 동시에 접수해도 하나만 저장된다")
	void concurrentCreate() throws Exception {
		CyclicBarrier start = new CyclicBarrier(2);
		ExecutorService pool = Executors.newFixedThreadPool(2);
		try {
			List<Future<Boolean>> results = new ArrayList<>();
			Callable<Boolean> task = () -> {
				start.await();
				try {
					disputeFacade.create(ME, new StoreDisputeCreateRequestDto(ITEM, StoreDisputeType.NOT_RECEIVED,
						"받지 못했습니다.", List.of(31L)));
					return true;
				} catch (StoreDisputeDuplicateException exception) {
					return false;
				}
			};
			results.add(pool.submit(task));
			results.add(pool.submit(task));
			int success = 0;
			for (Future<Boolean> result : results) {
				success += result.get() ? 1 : 0;
			}

			assertThat(success).isEqualTo(1);
			assertThat(disputeRepository.count()).isEqualTo(1);
			assertThat(disputeFilePort.linkCalls()).hasSize(1);
		} finally {
			pool.shutdown();
		}
	}

	@RepeatedTest(3)
	@DisplayName("판매자 소명과 관리자 판단이 동시에 와도 행 잠금으로 판단 상태가 덮이지 않는다")
	void concurrentRespondAndDecide() throws Exception {
		long disputeId = idOf(create(ME, ITEM, "RETURN_REJECTED").andExpect(status().isCreated()));
		CyclicBarrier start = new CyclicBarrier(2);
		ExecutorService pool = Executors.newFixedThreadPool(2);
		try {
			Future<Boolean> sellerRespond = pool.submit(() -> {
				start.await();
				try {
					disputeFacade.respondBySeller(SELLER, disputeId,
						new StoreDisputeSellerResponseRequestDto("소명합니다.", List.of()));
					return true;
				} catch (StoreDisputeStateConflictException exception) {
					return false;
				}
			});
			Future<Boolean> adminDecide = pool.submit(() -> {
				start.await();
				disputeFacade.decide(ADMIN, disputeId,
					new StoreDisputeDecisionRequestDto(StoreDisputeDecision.DISMISS, null, "기각합니다."));
				return true;
			});

			boolean responded = sellerRespond.get();
			assertThat(adminDecide.get()).isTrue();
			var saved = disputeRepository.findById(disputeId).orElseThrow();
			assertThat(saved.getStatus()).isEqualTo(StoreDisputeStatus.DECIDED);
			if (responded) {
				assertThat(saved.getSellerStatement()).isEqualTo("소명합니다.");
			} else {
				assertThat(saved.getSellerStatement()).isNull();
			}
		} finally {
			pool.shutdown();
		}
	}

	private ResultActions create(long memberId, long orderItemId, String type) throws Exception {
		return postAs(STORE + "/disputes", memberId, """
			{"orderItemId": %d, "type": "%s", "statement": "사용 흔적이 없는데 반품을 거절당했습니다.", "evidenceFileIds": [31, 32]}"""
			.formatted(orderItemId, type));
	}

	private ResultActions decide(long memberId, long disputeId, String decision, Long amount) throws Exception {
		return postAs(STORE + "/admin/disputes/" + disputeId + "/decision", memberId, """
			{"decision": "%s", "refundAmount": %s, "reason": "개봉만으로는 사용으로 보지 않습니다."}"""
			.formatted(decision, amount));
	}

	private static long idOf(ResultActions actions) throws Exception {
		String body = actions.andReturn().getResponse().getContentAsString();
		return ((Number)JsonPath.read(body, "$.data.id")).longValue();
	}
}
