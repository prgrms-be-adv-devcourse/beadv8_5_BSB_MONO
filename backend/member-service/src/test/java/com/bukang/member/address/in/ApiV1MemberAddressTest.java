package com.bukang.member.address.in;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.bukang.common.shared.member.web.MemberIdHeader;
import com.bukang.member.address.app.MemberAddressCommand;
import com.bukang.member.address.domain.exception.MemberAddressLimitExceededException;
import com.bukang.member.address.dto.MemberAddressRequestDto;
import com.bukang.member.app.MemberFacade;
import com.bukang.member.out.MemberRepository;
import com.bukang.member.out.TermsAgreementRepository;
import com.bukang.member.out.identity.InMemoryIdentityVerificationStore;
import com.bukang.member.support.MemberFixture;
import com.jayway.jsonpath.JsonPath;

// 구매자 배송지 (CRC-38 M05): 10개 제한, 기본 배송지 하나, 동시 요청, 남의 배송지 거절, 주문용 내부 조회
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(InMemoryIdentityVerificationStore.Config.class)
class ApiV1MemberAddressTest {
	private static final String ADDRESSES = "/api/v1/member/store/addresses";
	private static final String ADDRESS = ADDRESSES + "/{addressId}";
	private static final String DEFAULT = ADDRESS + "/default";
	private static final String INTERNAL = "/internal/v1/member/store/members/{memberId}/addresses/{addressId}";

	@Autowired
	private InMemoryIdentityVerificationStore identityStore;
	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private MemberFacade memberFacade;
	@Autowired
	private MemberAddressCommand command;
	@Autowired
	private MemberRepository memberRepository;
	@Autowired
	private TermsAgreementRepository termsAgreementRepository;
	@Autowired
	private JdbcTemplate jdbcTemplate;

	private long memberId;
	private long otherId;

	@BeforeEach
	void setUp() {
		memberId = memberFacade.join(MemberFixture.joinRequest().build(identityStore)).getId();
		otherId = memberFacade.join(MemberFixture.joinRequest().build(identityStore)).getId();
	}

	@AfterEach
	void tearDown() {
		jdbcTemplate.update("delete from member_address");
		termsAgreementRepository.deleteAll();
		memberRepository.deleteAll();
	}

	@Test
	@DisplayName("등록하면 201이고 첫 배송지는 기본 배송지가 된다. 연락처는 맞춘 형식으로 주고 DB에는 암호문으로 둔다")
	void createFirstIsDefault() throws Exception {
		mockMvc.perform(post(ADDRESSES).header(MemberIdHeader.NAME, memberId)
				.contentType(MediaType.APPLICATION_JSON).content(body("01012345678", false)))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.message").value("배송지를 등록했습니다."))
			.andExpect(jsonPath("$.data.recipientPhone").value("010-1234-5678"))
			.andExpect(jsonPath("$.data.deliveryRequest").value("문 앞에 놓아 주세요"))
			.andExpect(jsonPath("$.data.defaultAddress").value(true));

		String stored = jdbcTemplate.queryForObject("select recipient_phone from member_address", String.class);
		assertThat(stored).isNotEqualTo("010-1234-5678");
	}

	@Test
	@DisplayName("배송지가 10개면 11번째 등록은 409 MEMBER_ADDRESS_LIMIT_EXCEEDED이다")
	void limit() throws Exception {
		for (int i = 0; i < 10; i++) {
			create(memberId, false);
		}
		mockMvc.perform(post(ADDRESSES).header(MemberIdHeader.NAME, memberId)
				.contentType(MediaType.APPLICATION_JSON).content(body("010-1234-5678", false)))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("MEMBER_ADDRESS_LIMIT_EXCEEDED"));
		assertThat(count(memberId)).isEqualTo(10);
		// 다른 회원은 자기 몫이 따로 있다
		create(otherId, false);
	}

	@Test
	@DisplayName("새 배송지를 기본으로 등록하거나 기본 지정하면 원래 기본 배송지는 풀려 기본은 늘 하나다")
	void singleDefault() throws Exception {
		long first = create(memberId, false);
		long second = create(memberId, true);
		assertThat(defaultIds(memberId)).containsExactly(second);

		mockMvc.perform(put(DEFAULT, first).header(MemberIdHeader.NAME, memberId))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.defaultAddress").value(true));
		assertThat(defaultIds(memberId)).containsExactly(first);

		// 목록은 기본 배송지가 먼저다
		mockMvc.perform(get(ADDRESSES).header(MemberIdHeader.NAME, memberId))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.length()").value(2))
			.andExpect(jsonPath("$.data[0].addressId").value(first));
	}

	@Test
	@DisplayName("기본 배송지를 지우면 남은 것 중 가장 최근에 만든 배송지가 기본이 된다. 마지막 하나를 지우면 비어 있다")
	void deleteDefault() throws Exception {
		long first = create(memberId, false);
		long second = create(memberId, false);
		long third = create(memberId, false);

		mockMvc.perform(delete(ADDRESS, first).header(MemberIdHeader.NAME, memberId))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.message").value("배송지를 삭제했습니다."));
		assertThat(defaultIds(memberId)).containsExactly(third);

		mockMvc.perform(delete(ADDRESS, third).header(MemberIdHeader.NAME, memberId)).andExpect(status().isOk());
		assertThat(defaultIds(memberId)).containsExactly(second);

		mockMvc.perform(delete(ADDRESS, second).header(MemberIdHeader.NAME, memberId)).andExpect(status().isOk());
		assertThat(count(memberId)).isZero();
	}

	@Test
	@DisplayName("남의 배송지는 수정·삭제·기본 지정·내부 조회 모두 404이고 바뀌지 않으며, 목록에도 보이지 않는다")
	void otherMember() throws Exception {
		long mine = create(memberId, false);

		mockMvc.perform(put(ADDRESS, mine).header(MemberIdHeader.NAME, otherId)
				.contentType(MediaType.APPLICATION_JSON).content(body("010-9999-9999", false)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("MEMBER_ADDRESS_NOT_FOUND"))
			.andExpect(jsonPath("$.data").isEmpty());
		mockMvc.perform(put(DEFAULT, mine).header(MemberIdHeader.NAME, otherId))
			.andExpect(status().isNotFound());
		mockMvc.perform(delete(ADDRESS, mine).header(MemberIdHeader.NAME, otherId))
			.andExpect(status().isNotFound());
		mockMvc.perform(get(INTERNAL, otherId, mine))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("MEMBER_ADDRESS_NOT_FOUND"));
		mockMvc.perform(get(ADDRESSES).header(MemberIdHeader.NAME, otherId))
			.andExpect(jsonPath("$.data.length()").value(0));

		mockMvc.perform(get(INTERNAL, memberId, mine))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.recipientPhone").value("010-1234-5678"));
		assertThat(count(memberId)).isEqualTo(1);
	}

	@Test
	@DisplayName("내부 조회는 주문에 필요한 받는 사람·연락처·우편번호·주소·상세 주소·요청 사항을 준다. 수정하면 새 값을 준다")
	void internalLookup() throws Exception {
		long id = create(memberId, false);
		mockMvc.perform(get(INTERNAL, memberId, id))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.message").value("배송지를 조회했습니다."))
			.andExpect(jsonPath("$.data.addressId").value(id))
			.andExpect(jsonPath("$.data.recipientName").value("김러너"))
			.andExpect(jsonPath("$.data.recipientPhone").value("010-1234-5678"))
			.andExpect(jsonPath("$.data.zipcode").value("04700"))
			.andExpect(jsonPath("$.data.address").value("서울 성동구 왕십리로 00"))
			.andExpect(jsonPath("$.data.addressDetail").value("101동 1001호"))
			.andExpect(jsonPath("$.data.deliveryRequest").value("문 앞에 놓아 주세요"));

		mockMvc.perform(put(ADDRESS, id).header(MemberIdHeader.NAME, memberId)
				.contentType(MediaType.APPLICATION_JSON).content(body("010-2222-3333", false)))
			.andExpect(status().isOk());
		mockMvc.perform(get(INTERNAL, memberId, id))
			.andExpect(jsonPath("$.data.recipientPhone").value("010-2222-3333"));
	}

	@Test
	@DisplayName("입력 형식이 틀리면 400 INVALID_REQUEST이다")
	void invalid() throws Exception {
		mockMvc.perform(post(ADDRESSES).header(MemberIdHeader.NAME, memberId)
				.contentType(MediaType.APPLICATION_JSON).content(body("02-123-4567", false)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
			.andExpect(jsonPath("$.message").value("받는 사람 연락처 형식에 맞게 작성해주세요."));
	}

	@Test
	@DisplayName("탈퇴한 회원은 배송지 조회·등록 모두 404 MEMBER_NOT_FOUND다")
	void withdrawnMember() throws Exception {
		var member = memberRepository.findById(memberId).orElseThrow();
		member.withdraw(LocalDateTime.now());
		memberRepository.save(member);

		mockMvc.perform(get(ADDRESSES).header(MemberIdHeader.NAME, memberId))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
		mockMvc.perform(post(ADDRESSES).header(MemberIdHeader.NAME, memberId)
				.contentType(MediaType.APPLICATION_JSON).content(body("010-1234-5678", false)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
	}

	@Test
	@DisplayName("여러 배송지를 동시에 기본으로 지정해도 기본 배송지는 하나다")
	void concurrentDefault() throws Exception {
		List<Long> ids = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			ids.add(create(memberId, false));
		}
		int success = runTogether(ids.stream().<Runnable>map(id -> () -> command.makeDefault(memberId, id)).toList());
		assertThat(success).isEqualTo(6);
		assertThat(defaultIds(memberId)).hasSize(1).allMatch(ids::contains);
	}

	@Test
	@DisplayName("9개일 때 동시에 여러 개를 기본으로 등록해도 10개까지만 저장되고 기본 배송지는 하나다")
	void concurrentCreate() throws Exception {
		for (int i = 0; i < 9; i++) {
			create(memberId, false);
		}
		List<Runnable> tasks = new ArrayList<>();
		for (int i = 0; i < 5; i++) {
			tasks.add(() -> command.create(memberId, request("010-1234-5678", true)));
		}
		int success = runTogether(tasks);
		assertThat(success).isEqualTo(1);
		assertThat(count(memberId)).isEqualTo(10);
		assertThat(defaultIds(memberId)).hasSize(1);
	}

	// 성공한 요청 수를 돌려준다. 10개 제한 거절만 실패로 세고, 그 밖의 예외(잠금 시간 초과 등)는 테스트를 깨뜨린다
	private int runTogether(List<Runnable> tasks) throws Exception {
		ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
		CyclicBarrier start = new CyclicBarrier(tasks.size());
		try {
			List<Future<Boolean>> futures = new ArrayList<>();
			for (Runnable task : tasks) {
				futures.add(pool.submit(() -> {
					start.await();
					try {
						task.run();
						return true;
					} catch (MemberAddressLimitExceededException rejected) {
						return false;
					}
				}));
			}
			int success = 0;
			for (Future<Boolean> future : futures) {
				success += future.get(10, TimeUnit.SECONDS) ? 1 : 0;
			}
			return success;
		} finally {
			pool.shutdown();
		}
	}

	private long create(long owner, boolean makeDefault) throws Exception {
		String response = mockMvc.perform(post(ADDRESSES).header(MemberIdHeader.NAME, owner)
				.contentType(MediaType.APPLICATION_JSON).content(body("010-1234-5678", makeDefault)))
			.andExpect(status().isCreated())
			.andReturn().getResponse().getContentAsString();
		return ((Number)JsonPath.read(response, "$.data.addressId")).longValue();
	}

	private int count(long owner) {
		return jdbcTemplate.queryForObject("select count(*) from member_address where member_id = ?", Integer.class,
			owner);
	}

	private List<Long> defaultIds(long owner) {
		return jdbcTemplate.queryForList("select address_id from member_address where member_id = ? and is_default",
			Long.class, owner);
	}

	private static MemberAddressRequestDto request(String phone, boolean makeDefault) {
		return new MemberAddressRequestDto("김러너", phone, "04700", "서울 성동구 왕십리로 00", "101동 1001호",
			"문 앞에 놓아 주세요", makeDefault);
	}

	private static String body(String phone, boolean makeDefault) {
		return """
			{"recipientName":"김러너","recipientPhone":"%s","zipcode":"04700","address":"서울 성동구 왕십리로 00",\
			"addressDetail":"101동 1001호","deliveryRequest":"문 앞에 놓아 주세요","defaultAddress":%s}
			""".formatted(phone, makeDefault);
	}
}
