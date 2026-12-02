package com.bukang.order.in;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.stream.LongStream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import com.bukang.common.shared.notification.NotificationKafkaSender;
import com.bukang.common.shared.notification.NotificationKind;
import com.bukang.common.shared.notification.event.NotificationRequestedEvent;
import com.bukang.order.domain.Participation;
import com.bukang.order.domain.ParticipationStatus;
import com.bukang.order.domain.Party;
import com.bukang.order.domain.PartyStatus;
import com.bukang.order.domain.event.QueueAdmissionUsedEvent;
import com.bukang.order.domain.exception.ExternalServiceUnavailableException;
import com.bukang.order.domain.exception.ParticipationNotPayableException;
import com.bukang.order.out.ParticipationRepository;
import com.bukang.order.out.PartyMemberRepository;
import com.bukang.order.out.PartyRepository;
import com.bukang.order.out.seat.CrewSeatHoldPort;
import com.bukang.order.out.seat.CrewSeatHoldPort.CrewSeatHoldResult;
import com.bukang.order.out.seat.CrewSeatHoldPort.Shortage;
import com.bukang.order.out.seat.FakeCrewSeatHoldAdapter;
import com.bukang.order.support.StubCrewPort;
import com.bukang.order.support.StubCrewPortConfig;
import com.bukang.order.support.StubQueueAdmissionPort;
import com.bukang.order.support.StubQueueAdmissionPortConfig;
import com.bukang.order.support.StubRaceCoursePort;
import com.bukang.order.support.StubRaceCoursePortConfig;
import com.jayway.jsonpath.JsonPath;

// 파티장 [신청] (BUK-37). 크루 자리는 가짜 어댑터(종목마다 20석)를 감싸 부른 횟수를 본다
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({StubRaceCoursePortConfig.class, StubCrewPortConfig.class, StubQueueAdmissionPortConfig.class})
@RecordApplicationEvents
class ApiV1PartyApplyTest {
	private static final String BASE_URL = "/api/v1/order/parties";
	private static final long LEADER = 1;
	private static final List<Long> MEMBERS = List.of(2L, 3L, 4L);
	private static final long OUTSIDER = 9;
	private static final long CREW_ID = 7;
	private static final long COURSE_ID = 301;
	private static final long RACE_ID = 300;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private PartyRepository partyRepository;

	@Autowired
	private PartyMemberRepository partyMemberRepository;

	@Autowired
	private ParticipationRepository participationRepository;

	// 대기열 입장 해제(커밋 뒤 다른 쓰레드)를 확인하려고 감싼다
	@MockitoSpyBean
	private StubQueueAdmissionPort queueAdmissionPort;

	// 이 테스트 쓰레드에서 발행한 이벤트 (MockMvc 요청도 같은 쓰레드)
	@Autowired
	private ApplicationEvents applicationEvents;

	@Autowired
	private StubRaceCoursePort raceCoursePort;

	@Autowired
	private StubCrewPort crewPort;

	@MockitoSpyBean
	private CrewSeatHoldPort crewSeatHoldPort;

	@Autowired
	private FakeCrewSeatHoldAdapter fakeCrewSeatHoldAdapter;

	@MockitoSpyBean
	private NotificationKafkaSender notificationSender;

	private LocalDateTime crewSaleStartAt;

	@BeforeEach
	void setUp() {
		crewSaleStartAt = LocalDateTime.now().minusDays(1);
		putCourse(crewSaleStartAt, LocalDateTime.now().plusDays(20), 4, 10);
	}

	@AfterEach
	void tearDown() {
		participationRepository.deleteAll();
		partyMemberRepository.deleteAll();
		partyRepository.deleteAll();
		queueAdmissionPort.clear();
		fakeCrewSeatHoldAdapter.clear();
		raceCoursePort.clear();
		crewPort.clear();
	}

	@Test
	@DisplayName("파티장이 신청하면 자리를 한꺼번에 잡고, 파티는 결제 진행 중, 신청서는 결제 대기, 파티원 모두에게 결제 알림이 간다")
	void apply() throws Exception {
		long partyId = partyWith(MEMBERS);
		// DB는 마이크로초까지 남기므로 맞춰 비교한다 (Linux CI는 나노초)
		LocalDateTime before = LocalDateTime.now().truncatedTo(ChronoUnit.MICROS);

		apply(LEADER, partyId)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("PAYING"))
			.andExpect(jsonPath("$.data.paymentDueAt").isNotEmpty());

		Party party = partyRepository.findById(partyId).orElseThrow();
		assertThat(party.getStatus()).isEqualTo(PartyStatus.PAYING);
		assertThat(party.getAppliedAt()).isNotNull();
		// 크루 마감(20일 뒤)·접수 마감(30일 뒤)보다 신청 뒤 24시간이 이르다
		assertThat(party.getPaymentDueAt())
			.isBetween(before.plusHours(24), LocalDateTime.now().plusHours(24));
		assertThat(participationRepository.findByPartyIdIn(List.of(partyId)))
			.hasSize(4)
			.allSatisfy(participation -> {
				assertThat(participation.getStatus()).isEqualTo(ParticipationStatus.APPLIED);
				assertThat(participation.getPaymentDueAt().truncatedTo(ChronoUnit.MILLIS))
					.isEqualTo(party.getPaymentDueAt().truncatedTo(ChronoUnit.MILLIS));
			});
		ArgumentCaptor<NotificationRequestedEvent> sent = ArgumentCaptor.forClass(NotificationRequestedEvent.class);
		verify(notificationSender, times(4)).send(sent.capture());
		assertThat(sent.getAllValues())
			.extracting(NotificationRequestedEvent::memberId, NotificationRequestedEvent::kind)
			.containsExactlyInAnyOrder(tuple(1L, NotificationKind.PARTY_PAYMENT_REQUESTED),
				tuple(2L, NotificationKind.PARTY_PAYMENT_REQUESTED),
				tuple(3L, NotificationKind.PARTY_PAYMENT_REQUESTED),
				tuple(4L, NotificationKind.PARTY_PAYMENT_REQUESTED));

		// 같은 파티는 다시 신청할 수 없다. 상품도 다시 부르지 않는다
		apply(LEADER, partyId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_PARTY_NOT_RECRUITING"))
			.andExpect(jsonPath("$.data.partyStatus").value("PAYING"));
		// 크루 마감이 지난 뒤 다시 눌러도 「이미 신청함」이다 (기간 확인보다 먼저 거른다)
		putCourse(crewSaleStartAt, LocalDateTime.now().minusMinutes(1), 4, 10);
		apply(LEADER, partyId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_PARTY_NOT_RECRUITING"));
		verify(crewSeatHoldPort, times(1)).holdAll(eq(partyId), eq(CREW_ID), eq(RACE_ID), any(), any());
		// 파티 입장은 신청에만 필요하다(파티원 결제는 대기열을 보지 않는다). 결제 기간을 열면 커밋 뒤 푼다 (CRU-158)
		// 앞 테스트의 해제가 알림 전송에 밀려 늦게 닿을 수 있어 한 번 이상으로 본다
		verify(queueAdmissionPort, timeout(3_000).atLeastOnce()).releasePartyAdmission(LEADER, RACE_ID, COURSE_ID);
		// 결제 진행 중에는 합류·나가기도 막힌다
		post(MEMBERS.getFirst(), partyId, "/leave").andExpect(status().isConflict());
	}

	@Test
	@DisplayName("상품은 자리를 잡았는데 응답이 늦어 503으로 끝나면, 그사이 파티원을 바꿀 수 없고 다시 신청하면 처음 자리로 신청된다")
	void retryAfterTimeout() throws Exception {
		long partyId = partyWith(MEMBERS);
		String token = partyRepository.findById(partyId).orElseThrow().getJoinToken();
		// 상품은 자리를 잡고(가짜 어댑터가 기억) 주문은 응답을 못 받는다
		doAnswer(invocation -> {
			invocation.callRealMethod();
			throw new ExternalServiceUnavailableException("상품 서비스에 연결하지 못했습니다. 잠시 뒤 다시 시도해주세요.");
		}).doCallRealMethod().when(crewSeatHoldPort).holdAll(anyLong(), anyLong(), anyLong(), any(), any());

		apply(LEADER, partyId).andExpect(status().isServiceUnavailable());
		assertThat(partyRepository.findById(partyId).orElseThrow().getStatus()).isEqualTo(PartyStatus.RECRUITING);
		// 다시 신청하려면 파티 입장이 필요하므로 풀지 않는다 (해제 이벤트를 발행하지 않는다)
		assertThat(applicationEvents.stream(QueueAdmissionUsedEvent.class)).isEmpty();

		// 상품에 잡힌 자리 목록이 바뀌면 다시 신청할 수 없으므로 나가기·합류를 막는다
		post(MEMBERS.getFirst(), partyId, "/leave")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_PARTY_CREW_HOLD_IN_PROGRESS"));
		join(OUTSIDER, token)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_PARTY_CREW_HOLD_IN_PROGRESS"));

		apply(LEADER, partyId)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("PAYING"));
		verify(crewSeatHoldPort, times(2)).holdAll(eq(partyId), eq(CREW_ID), eq(RACE_ID), any(), any());
	}

	@Test
	@DisplayName("503 뒤 크루 예매가 끝나도 표시가 남은 파티는 다시 누르면 상품의 처음 결과로 신청된다 (영호님 리뷰)")
	void retryAfterSaleClosed() throws Exception {
		long partyId = partyWith(MEMBERS);
		doAnswer(invocation -> {
			invocation.callRealMethod();
			throw new ExternalServiceUnavailableException("상품 서비스에 연결하지 못했습니다. 잠시 뒤 다시 시도해주세요.");
		}).doCallRealMethod().when(crewSeatHoldPort).holdAll(anyLong(), anyLong(), anyLong(), any(), any());
		apply(LEADER, partyId).andExpect(status().isServiceUnavailable());

		// 크루 예매가 끝났고 대기열 입장도 끝났다
		putCourse(crewSaleStartAt, LocalDateTime.now().minusMinutes(1), 4, 10);
		queueAdmissionPort.notAdmittedToParty(COURSE_ID);

		apply(LEADER, partyId)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("PAYING"));
	}

	@Test
	@DisplayName("503 뒤 크루 예매가 끝나 다시 눌렀는데 상품에도 자리가 없으면(거절) 표시를 지워 파티원이 나갈 수 있다")
	void retryAfterSaleClosedRejected() throws Exception {
		long partyId = partyWith(MEMBERS);
		doThrow(new ExternalServiceUnavailableException("상품 서비스에 연결하지 못했습니다. 잠시 뒤 다시 시도해주세요."))
			.doThrow(new ParticipationNotPayableException("크루 예매 기간이 아닙니다."))
			.when(crewSeatHoldPort).holdAll(anyLong(), anyLong(), anyLong(), any(), any());
		apply(LEADER, partyId).andExpect(status().isServiceUnavailable());
		putCourse(crewSaleStartAt, LocalDateTime.now().minusMinutes(1), 4, 10);

		apply(LEADER, partyId).andExpect(status().isConflict());
		post(MEMBERS.getFirst(), partyId, "/leave").andExpect(status().isOk());
	}

	@Test
	@DisplayName("첫 요청이 상품에 닿지 않은 채 크루 마감일 다음 날 0시가 지나도, 재시도는 지난 기한을 보내지 않는다 (영호님 리뷰)")
	void retryAfterCrewCloseSendsFutureExpiresAt() throws Exception {
		long partyId = partyWith(MEMBERS);
		doThrow(new ExternalServiceUnavailableException("상품 서비스에 연결하지 못했습니다. 잠시 뒤 다시 시도해주세요."))
			.doCallRealMethod()
			.when(crewSeatHoldPort).holdAll(anyLong(), anyLong(), anyLong(), any(), any());
		apply(LEADER, partyId).andExpect(status().isServiceUnavailable());
		// 크루 마감이 이틀 전이라 크루 자리 닫는 시각(마감일 다음 날 0시)도 지났다
		putCourse(crewSaleStartAt.minusDays(5), LocalDateTime.now().minusDays(2), 4, 10);

		// 가짜 어댑터도 상품처럼 지난 끝 시각을 거절한다. 미래 기한을 보내야 상품이 확정 답(여기서는 새로 확보)을 준다
		apply(LEADER, partyId).andExpect(status().isOk());
		ArgumentCaptor<LocalDateTime> sentExpiresAt = ArgumentCaptor.forClass(LocalDateTime.class);
		verify(crewSeatHoldPort, times(2)).holdAll(anyLong(), anyLong(), anyLong(), sentExpiresAt.capture(), any());
		assertThat(sentExpiresAt.getAllValues().getLast()).isAfter(LocalDateTime.now());
	}

	@Test
	@DisplayName("표시가 남아도 크루 예매가 열려 있으면 재시도도 파티 대기열·인원을 확인한다 (상품에 닿지 않았으면 새로 잡히므로)")
	void retryWhileSaleOpenChecksQueue() throws Exception {
		long partyId = partyWith(MEMBERS);
		doThrow(new ExternalServiceUnavailableException("상품 서비스에 연결하지 못했습니다. 잠시 뒤 다시 시도해주세요."))
			.doCallRealMethod()
			.when(crewSeatHoldPort).holdAll(anyLong(), anyLong(), anyLong(), any(), any());
		apply(LEADER, partyId).andExpect(status().isServiceUnavailable());

		queueAdmissionPort.notAdmittedToParty(COURSE_ID);
		apply(LEADER, partyId)
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("ORDER_QUEUE_NOT_ADMITTED"));
		queueAdmissionPort.clear();
		putCourse(crewSaleStartAt, LocalDateTime.now().plusDays(20), 6, 10);
		apply(LEADER, partyId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_PARTY_SIZE_OUT_OF_RANGE"));
		verify(crewSeatHoldPort, times(1)).holdAll(anyLong(), anyLong(), anyLong(), any(), any());
	}

	@Test
	@DisplayName("표시가 없는 파티는 크루 예매가 끝나면 상품을 부르지 않고 409다")
	void saleClosedWithoutHold() throws Exception {
		long partyId = partyWith(MEMBERS);
		putCourse(crewSaleStartAt, LocalDateTime.now().minusMinutes(1), 4, 10);

		apply(LEADER, partyId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_PARTY_SALE_CLOSED"));
		verify(crewSeatHoldPort, never()).holdAll(anyLong(), anyLong(), anyLong(), any(), any());
	}

	@Test
	@DisplayName("자리가 모자라 한 석도 잡지 않았으면 파티원을 다시 바꿀 수 있다")
	void membersChangeableAfterShortage() throws Exception {
		long partyId = partyWith(MEMBERS);
		doReturn(CrewSeatHoldResult.shortOf(Map.of(COURSE_ID, new Shortage(4, 1))))
			.when(crewSeatHoldPort).holdAll(anyLong(), anyLong(), anyLong(), any(), any());

		apply(LEADER, partyId).andExpect(status().isConflict());
		post(MEMBERS.getFirst(), partyId, "/leave").andExpect(status().isOk());
	}

	@Test
	@DisplayName("크루 자리가 모자라면 한 석도 잡지 않고 409와 모자란 종목을 주며, 파티는 모집 중으로 남는다")
	void shortage() throws Exception {
		long partyId = partyWith(MEMBERS);
		doReturn(CrewSeatHoldResult.shortOf(Map.of(COURSE_ID, new Shortage(4, 1))))
			.when(crewSeatHoldPort).holdAll(anyLong(), anyLong(), anyLong(), any(), any());

		apply(LEADER, partyId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_PARTY_CREW_SEAT_SHORTAGE"))
			.andExpect(jsonPath("$.data.partyId").value(partyId))
			.andExpect(jsonPath("$.data.raceCourseId").value(COURSE_ID))
			.andExpect(jsonPath("$.data.needed").value(4))
			.andExpect(jsonPath("$.data.remaining").value(1));

		assertThat(partyRepository.findById(partyId).orElseThrow().getStatus()).isEqualTo(PartyStatus.RECRUITING);
		assertThat(participationRepository.findByPartyIdIn(List.of(partyId)))
			.extracting(Participation::getStatus)
			.containsOnly(ParticipationStatus.PENDING);
		verify(notificationSender, never()).send(any());
	}

	@Test
	@DisplayName("상품이 처음 잡은 기한을 돌려주면(응답을 못 받고 다시 신청) 그 기한을 파티·신청서 결제 기한으로 쓴다")
	void usesHeldExpiresAt() throws Exception {
		long partyId = partyWith(MEMBERS);
		LocalDateTime firstDueAt = LocalDateTime.now().plusHours(23).truncatedTo(ChronoUnit.MICROS);
		doReturn(CrewSeatHoldResult.held(firstDueAt))
			.when(crewSeatHoldPort).holdAll(anyLong(), anyLong(), anyLong(), any(), any());

		apply(LEADER, partyId).andExpect(status().isOk());

		assertThat(partyRepository.findById(partyId).orElseThrow().getPaymentDueAt()).isEqualTo(firstDueAt);
		assertThat(participationRepository.findByPartyIdIn(List.of(partyId)))
			.extracting(Participation::getPaymentDueAt)
			.containsOnly(firstDueAt);
	}

	@Test
	@DisplayName("상품이 돌려준 처음 기한이 이미 지났으면 결제 기간을 열지 않고 409, 파티는 모집 중으로 남는다")
	void heldExpiresAtPassed() throws Exception {
		long partyId = partyWith(MEMBERS);
		doReturn(CrewSeatHoldResult.held(LocalDateTime.now().minusMinutes(1)))
			.when(crewSeatHoldPort).holdAll(anyLong(), anyLong(), anyLong(), any(), any());

		apply(LEADER, partyId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_PARTICIPATION_NOT_PAYABLE"));
		assertThat(partyRepository.findById(partyId).orElseThrow().getStatus()).isEqualTo(PartyStatus.RECRUITING);
		verify(notificationSender, never()).send(any());
		// 상품이 확정해서 답했으므로 「신청 중」 표시를 지운다. 파티원이 나가 새 파티를 만들 수 있어야 한다
		post(MEMBERS.getFirst(), partyId, "/leave").andExpect(status().isOk());
	}

	@Test
	@DisplayName("상품을 부르는 중에 같은 파티 신청이 또 오면 409 신청 중으로 막고 상품은 한 번만 부른다")
	void concurrentApply() throws Exception {
		long partyId = partyWith(MEMBERS);
		int[] secondStatus = new int[1];
		String[] secondBody = new String[1];
		doAnswer(invocation -> {
			try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
				executor.submit(() -> {
					var response = apply(LEADER, partyId).andReturn().getResponse();
					secondStatus[0] = response.getStatus();
					secondBody[0] = response.getContentAsString();
					return null;
				}).get();
			}
			return invocation.callRealMethod();
		}).doCallRealMethod().when(crewSeatHoldPort).holdAll(anyLong(), anyLong(), anyLong(), any(), any());

		apply(LEADER, partyId).andExpect(status().isOk());

		assertThat(secondStatus[0]).isEqualTo(409);
		assertThat(secondBody[0]).contains("ORDER_PARTY_CREW_HOLD_IN_PROGRESS");
		verify(crewSeatHoldPort, times(1)).holdAll(anyLong(), anyLong(), anyLong(), any(), any());
	}

	@Test
	@DisplayName("파티장이 아니거나 파티 대기열에 입장하지 않았으면 거절하고 상품을 부르지 않는다")
	void leaderAndQueue() throws Exception {
		long partyId = partyWith(MEMBERS);
		// 개인 대기열에는 입장 중이어도 파티 대기열에 입장하지 않았으면 막힌다
		queueAdmissionPort.notAdmittedToParty(COURSE_ID);

		apply(MEMBERS.getFirst(), partyId)
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("ORDER_PARTY_LEADER_ONLY"));
		// 파티원이 아니면 파티장만(403) 대신 없는 파티와 같은 404다 (CRU-91)
		String othersBody = apply(OUTSIDER, partyId)
			.andExpect(status().isNotFound())
			.andReturn().getResponse().getContentAsString();
		String missingBody = apply(OUTSIDER, partyId + 999)
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("ORDER_PARTY_NOT_FOUND"))
			.andReturn().getResponse().getContentAsString();
		assertThat(othersBody).isEqualTo(missingBody);
		apply(LEADER, partyId)
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("ORDER_QUEUE_NOT_ADMITTED"));
		verify(crewSeatHoldPort, never()).holdAll(anyLong(), anyLong(), anyLong(), any(), any());
	}

	@Test
	@DisplayName("파티원이 4명보다 적거나 판매자 최소·최대 인원 밖이면 거절하고 상품을 부르지 않는다")
	void size() throws Exception {
		long partyId = partyWith(MEMBERS.subList(0, 2));

		// 판매자 최소 인원이 2명이어도 4명은 있어야 한다 (11/05 회의 P3)
		putCourse(crewSaleStartAt, LocalDateTime.now().plusDays(20), 2, 10);
		apply(LEADER, partyId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_PARTY_SIZE_OUT_OF_RANGE"));

		putCourse(crewSaleStartAt, LocalDateTime.now().plusDays(20), 4, 2);
		apply(LEADER, partyId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_PARTY_SIZE_OUT_OF_RANGE"));
		verify(crewSeatHoldPort, never()).holdAll(anyLong(), anyLong(), anyLong(), any(), any());
	}

	@Test
	@DisplayName("크루를 떠난 파티원이나 파티 예매 시작 7일 전보다 늦게 가입한 파티원이 있으면 거절하고 상품을 부르지 않는다")
	void crewMembers() throws Exception {
		long partyId = partyWith(MEMBERS);

		crewPort.rejoinedCrewAt(MEMBERS.getLast(), crewSaleStartAt.minusDays(7).plusMinutes(1));
		apply(LEADER, partyId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_PARTY_MEMBER_JOINED_LATE"));

		// 딱 7일 전에 가입했으면 된다. 대신 크루를 떠난 사람이 있다
		crewPort.rejoinedCrewAt(MEMBERS.getLast(), crewSaleStartAt.minusDays(7));
		crewPort.notCrewMember(MEMBERS.getFirst());
		apply(LEADER, partyId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_PARTY_MEMBER_NOT_CREW"));
		verify(crewSeatHoldPort, never()).holdAll(anyLong(), anyLong(), anyLong(), any(), any());

		crewPort.clear();
		crewPort.rejoinedCrewAt(MEMBERS.getLast(), crewSaleStartAt.minusDays(7));
		apply(LEADER, partyId).andExpect(status().isOk());
	}

	@Test
	@DisplayName("파티 예매 기간(크루 예매 시작~마감) 밖이면 거절하고 상품을 부르지 않는다")
	void salePeriod() throws Exception {
		long partyId = partyWith(MEMBERS);

		putCourse(LocalDateTime.now().plusHours(1), LocalDateTime.now().plusDays(20), 4, 10);
		apply(LEADER, partyId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_PARTY_SALE_CLOSED"));

		putCourse(crewSaleStartAt, LocalDateTime.now().minusMinutes(1), 4, 10);
		apply(LEADER, partyId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_PARTY_SALE_CLOSED"));
		verify(crewSeatHoldPort, never()).holdAll(anyLong(), anyLong(), anyLong(), any(), any());
	}

	@Test
	@DisplayName("크루원을 확인한 뒤 잠그기 전에 누가 합류하면, 확인하지 않은 사람이 섞이므로 409로 다시 누르게 한다")
	void membersChanged() throws Exception {
		long partyId = partyWith(MEMBERS);
		String token = partyRepository.findById(partyId).orElseThrow().getJoinToken();
		crewPort.beforeNextLookup(() -> {
			// 다른 요청(다른 트랜잭션)으로 합류를 끝낸다
			try (ExecutorService executor = Executors.newSingleThreadExecutor()) {
				executor.submit(() -> join(OUTSIDER, token).andExpect(status().isCreated())).get();
			} catch (Exception exception) {
				throw new IllegalStateException(exception);
			}
		});

		apply(LEADER, partyId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_PARTY_MEMBERS_CHANGED"));
		verify(crewSeatHoldPort, never()).holdAll(anyLong(), anyLong(), anyLong(), any(), any());

		// 다시 누르면 새 파티원까지 확인해 신청된다
		apply(LEADER, partyId).andExpect(status().isOk());
	}

	@Test
	@DisplayName("취소된 대회는 신청할 수 없고 상품 자리를 부르지 않는다")
	void canceledRace() throws Exception {
		long partyId = partyWith(MEMBERS);
		raceCoursePort.put(StubRaceCoursePort.canceled(StubRaceCoursePort.openCourse(COURSE_ID, RACE_ID, 14, null)));

		apply(LEADER, partyId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_RACE_CANCELED"));
		verify(crewSeatHoldPort, never()).holdAll(anyLong(), anyLong(), anyLong(), any(), any());
	}

	@Test
	@DisplayName("판매자 최대 인원이 찼으면 합류할 수 없다")
	void joinFull() throws Exception {
		putCourse(crewSaleStartAt, LocalDateTime.now().plusDays(20), 4, 4);
		long partyId = partyWith(MEMBERS);
		String token = partyRepository.findById(partyId).orElseThrow().getJoinToken();

		join(OUTSIDER, token)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_PARTY_FULL"));

		// 한 명이 나가면 자리가 난다
		post(MEMBERS.getFirst(), partyId, "/leave").andExpect(status().isOk());
		join(OUTSIDER, token).andExpect(status().isCreated());
	}

	@Test
	@DisplayName("판매자가 최대 인원을 비우면 11명이 넘어도 합류·신청할 수 있다 (11/09 결정: 10명 상한 없음)")
	void noMaxCount() throws Exception {
		putCourse(crewSaleStartAt, LocalDateTime.now().plusDays(20), 4, null);
		List<Long> many = LongStream.rangeClosed(11, 21).boxed().toList();
		long partyId = partyWith(many);

		apply(LEADER, partyId)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("PAYING"));
		assertThat(participationRepository.findByPartyIdIn(List.of(partyId))).hasSize(12);
	}

	@Test
	@DisplayName("판매자 최대 인원이 6명이면 7번째는 합류할 수 없다")
	void maxCountSix() throws Exception {
		putCourse(crewSaleStartAt, LocalDateTime.now().plusDays(20), 4, 6);
		long partyId = partyWith(List.of(11L, 12L, 13L, 14L, 15L));
		String token = partyRepository.findById(partyId).orElseThrow().getJoinToken();

		join(16L, token)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_PARTY_FULL"));
		apply(LEADER, partyId).andExpect(status().isOk());
	}

	private void putCourse(LocalDateTime startAt, LocalDateTime endAt, int minCount, Integer maxCount) {
		raceCoursePort.put(StubRaceCoursePort.withCrewSale(StubRaceCoursePort.openCourse(COURSE_ID, RACE_ID, 14, null),
			startAt, endAt, minCount, maxCount));
	}

	// 파티장 + 파티원으로 파티를 만든다
	private long partyWith(List<Long> members) throws Exception {
		String created = mockMvc.perform(MockMvcRequestBuilders.post(BASE_URL)
				.header("X-Member-Id", LEADER)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{ "crewId": %d, "raceCourseId": %d, "participant": %s, "thirdPartyConsent": true }
					""".formatted(CREW_ID, COURSE_ID, participant())))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString();
		String token = JsonPath.read(created, "$.data.party.joinToken");
		for (long member : members) {
			join(member, token).andExpect(status().isCreated());
		}
		// 합류 알림(CRU-171)은 ApiV1PartyTest가 본다. 여기서는 신청 뒤 알림만 센다
		clearInvocations(notificationSender);
		return ((Number)JsonPath.read(created, "$.data.party.id")).longValue();
	}

	private ResultActions join(long memberId, String token) throws Exception {
		return mockMvc.perform(MockMvcRequestBuilders.post(BASE_URL + "/join")
			.header("X-Member-Id", memberId)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
				{ "joinToken": "%s", "participant": %s, "thirdPartyConsent": true }
				""".formatted(token, participant())));
	}

	private ResultActions apply(long memberId, long partyId) throws Exception {
		return post(memberId, partyId, "/apply");
	}

	private ResultActions post(long memberId, long partyId, String action) throws Exception {
		return mockMvc.perform(MockMvcRequestBuilders.post(BASE_URL + "/" + partyId + action)
			.header("X-Member-Id", memberId));
	}

	private static String participant() {
		return """
			{ "name": "김러너", "birth": "1994-06-25", "gender": "MALE", "phone": "010-1234-5678",
				"emergencyContactName": "김가족", "emergencyContactPhone": "010-9876-5432", "tshirtSize": "L",
				"shippingAddress": { "recipientName": "김러너", "recipientPhone": "010-1234-5678", "zipcode": "04700",
					"address": "서울 성동구 왕십리로 00", "addressDetail": "101동 1001호" } }
			""";
	}
}
