package com.bukang.notification.in;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.bukang.common.global.json.JsonConverter;
import com.bukang.common.shared.member.web.MemberIdHeader;
import com.bukang.common.shared.notification.NotificationKind;
import com.bukang.common.shared.notification.event.NotificationRequestedEvent;
import com.bukang.notification.app.NotificationSettingUseCase;
import com.bukang.notification.domain.Notification;
import com.bukang.notification.domain.NotificationGroup;
import com.bukang.notification.domain.NotificationSetting;
import com.bukang.notification.out.NotificationRepository;
import com.bukang.notification.out.NotificationSettingRepository;

/**
 * 알림 설정을 저장·조회하고, 끈 칸의 알림만 저장하지 않는지 확인한다 (CRU-167)
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiV1NotificationSettingTest {
	private static final String URL = "/api/v1/notification/settings";
	private static final long ME = 1L;
	private static final long OTHER = 2L;

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private NotificationKafkaListener listener;
	@Autowired
	private NotificationRepository notificationRepository;
	@Autowired
	private NotificationSettingRepository notificationSettingRepository;
	@Autowired
	private NotificationSettingUseCase notificationSettingUseCase;
	@Autowired
	private JsonConverter jsonConverter;

	@BeforeEach
	void setUp() {
		notificationRepository.deleteAll();
		notificationSettingRepository.deleteAll();
	}

	@Test
	@DisplayName("저장한 적 없는 회원은 모두 켜져 있고 크루 소식도 받는다")
	void defaults() throws Exception {
		expectSetting(ME, true, true);

		receive(ME, NotificationKind.CREW_JOINED);

		assertThat(notificationRepository.count()).isEqualTo(1);
	}

	@Test
	@DisplayName("저장한 값이 조회되고, 다시 저장하면 바뀌며, 다른 회원 설정은 그대로다")
	void saveAndFind() throws Exception {
		save("{\"raceNews\":false,\"crewNews\":true}")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.raceNews").value(false))
			.andExpect(jsonPath("$.data.crewNews").value(true));
		expectSetting(ME, false, true);

		save("{\"raceNews\":true,\"crewNews\":false}").andExpect(status().isOk());
		expectSetting(ME, true, false);
		expectSetting(OTHER, true, true);
	}

	@ParameterizedTest
	@EnumSource(NotificationKind.class)
	@DisplayName("둘 다 끄면 항상 보내는 종류만 저장한다")
	void allOff(NotificationKind kind) {
		notificationSettingUseCase.save(ME, false, false);

		receive(ME, kind);

		assertThat(notificationRepository.count())
			.isEqualTo(NotificationGroup.of(kind) == NotificationGroup.ALWAYS ? 1 : 0);
	}

	@Test
	@DisplayName("끌 수 있는 종류는 크루 가입, 파티 초대, 파티 합류뿐이다")
	void switchableKinds() {
		assertThat(NotificationKind.values())
			.filteredOn(kind -> NotificationGroup.of(kind) != NotificationGroup.ALWAYS)
			.containsExactlyInAnyOrder(NotificationKind.CREW_JOINED, NotificationKind.PARTY_INVITED,
				NotificationKind.PARTY_JOINED);
	}

	@Test
	@DisplayName("크루 소식을 꺼도 이미 쌓인 알림과 다른 회원의 알림은 그대로이고, 다시 켜면 새 알림부터 받는다")
	void crewOff() {
		receive(ME, NotificationKind.CREW_JOINED);
		notificationSettingUseCase.save(ME, true, false);
		receive(ME, NotificationKind.PARTY_INVITED);
		receive(OTHER, NotificationKind.PARTY_INVITED);

		assertThat(notificationRepository.findAll()).extracting(Notification::getMemberId)
			.containsExactlyInAnyOrder(ME, OTHER);

		notificationSettingUseCase.save(ME, true, true);
		receive(ME, NotificationKind.PARTY_INVITED);
		assertThat(notificationRepository.count()).isEqualTo(3);
	}

	@Test
	@DisplayName("크루 소식을 끈 파티장에게는 파티 합류 알림이 쌓이지 않는다")
	void partyJoinedOff() {
		notificationSettingUseCase.save(ME, true, false);

		receive(ME, NotificationKind.PARTY_JOINED);

		assertThat(notificationRepository.count()).isZero();
	}

	@Test
	@DisplayName("대회 소식과 크루 소식은 서로의 스위치를 따르지 않는다")
	void allows() {
		notificationSettingUseCase.save(ME, false, true);
		NotificationSetting setting = notificationSettingRepository.findById(ME).orElseThrow();

		assertThat(setting.allows(NotificationGroup.RACE)).isFalse();
		assertThat(setting.allows(NotificationGroup.CREW)).isTrue();
	}

	@Test
	@DisplayName("종류가 빠진 메시지는 예외 없이 버린다")
	void missingKind() {
		listener.handleRequested("{\"eventId\":\"m-1\",\"memberId\":1,\"title\":\"t\",\"body\":\"b\",\"href\":\"/\","
			+ "\"occurredAt\":\"2026-12-08T10:00:00\"}", null);

		assertThat(notificationRepository.count()).isZero();
	}

	@RepeatedTest(10)
	@DisplayName("같은 회원의 첫 저장이 동시에 와도 모두 성공하고 행은 하나다")
	void concurrentFirstSave() throws Exception {
		int threads = 4;
		CountDownLatch ready = new CountDownLatch(threads);
		CountDownLatch go = new CountDownLatch(1);
		List<Future<?>> futures = new ArrayList<>();
		try (ExecutorService executor = Executors.newFixedThreadPool(threads)) {
			for (int i = 0; i < threads; i++) {
				boolean on = i % 2 == 0;
				futures.add(executor.submit(() -> {
					ready.countDown();
					go.await();
					return notificationSettingUseCase.save(ME, on, on);
				}));
			}
			ready.await();
			go.countDown();
			for (Future<?> future : futures) {
				future.get(30, TimeUnit.SECONDS);
			}
		}

		assertThat(notificationSettingRepository.findAll()).singleElement()
			.satisfies(setting -> assertThat(setting.isRaceNews()).isEqualTo(setting.isCrewNews()));
	}

	@ParameterizedTest
	@ValueSource(strings = {"{\"raceNews\":false}", "{\"crewNews\":false}", "{not json"})
	@DisplayName("칸이 빠지거나 본문이 깨지면 400이고 저장하지 않는다")
	void invalidBody(String body) throws Exception {
		save(body).andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("INVALID_REQUEST"));

		assertThat(notificationSettingRepository.count()).isZero();
	}

	@Test
	@DisplayName("회원 ID 헤더가 없으면 401")
	void noMember() throws Exception {
		mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
		mockMvc.perform(put(URL).contentType(MediaType.APPLICATION_JSON)
			.content("{\"raceNews\":true,\"crewNews\":true}")).andExpect(status().isUnauthorized());
	}

	private ResultActions save(String body) throws Exception {
		return mockMvc.perform(put(URL).header(MemberIdHeader.NAME, ME)
			.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private void expectSetting(long memberId, boolean raceNews, boolean crewNews) throws Exception {
		mockMvc.perform(get(URL).header(MemberIdHeader.NAME, memberId))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.raceNews").value(raceNews))
			.andExpect(jsonPath("$.data.crewNews").value(crewNews));
	}

	private void receive(long memberId, NotificationKind kind) {
		listener.handleRequested(jsonConverter.toJson(NotificationRequestedEvent.of(memberId, kind, "제목", "내용",
			"/notifications")), UUID.randomUUID().toString());
	}
}
