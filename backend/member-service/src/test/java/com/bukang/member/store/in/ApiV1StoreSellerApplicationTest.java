package com.bukang.member.store.in;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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
import org.springframework.test.web.servlet.ResultActions;

import com.bukang.common.global.exception.BusinessException;
import com.bukang.common.shared.member.web.MemberIdHeader;
import com.bukang.member.app.MemberFacade;
import com.bukang.member.app.SellerFacade;
import com.bukang.member.out.MemberRepository;
import com.bukang.member.out.SellerRepository;
import com.bukang.member.out.TermsAgreementRepository;
import com.bukang.member.out.identity.InMemoryIdentityVerificationStore;
import com.bukang.member.out.payoutaccount.InMemoryPayoutAccountVerifyLimiter;
import com.bukang.member.store.app.StoreSellerFacade;
import com.bukang.member.store.domain.BusinessStatus;
import com.bukang.member.store.domain.BusinessStatusLookup;
import com.bukang.member.store.dto.StoreSellerApplyRequestDto;
import com.bukang.member.store.out.StoreSellerApplicationRepository;
import com.bukang.member.store.out.business.StubBusinessStatusChecker;
import com.bukang.member.support.MemberFixture;
import com.jayway.jsonpath.JsonPath;

// 스토어 입점 신청과 사업자 상태 확인 (CRC-34 M01). X-Member-Id 헤더는 테스트에서 직접 넣는다
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({InMemoryIdentityVerificationStore.Config.class, InMemoryPayoutAccountVerifyLimiter.Config.class,
	StubBusinessStatusChecker.Config.class})
class ApiV1StoreSellerApplicationTest {
	private static final String APPLICATIONS = "/api/v1/member/store/seller-applications";
	private static final String MINE = APPLICATIONS + "/me";
	private static final String ADMIN_TARGETS = "/api/v1/member/admin/store/seller-applications";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private InMemoryIdentityVerificationStore identityStore;
	@Autowired
	private StubBusinessStatusChecker checker;
	@Autowired
	private MemberFacade memberFacade;
	@Autowired
	private SellerFacade sellerFacade;
	@Autowired
	private StoreSellerFacade storeSellerFacade;
	@Autowired
	private StoreSellerApplicationRepository applicationRepository;
	@Autowired
	private SellerRepository sellerRepository;
	@Autowired
	private TermsAgreementRepository termsAgreementRepository;
	@Autowired
	private MemberRepository memberRepository;
	@Autowired
	private JdbcTemplate jdbcTemplate;

	private long memberId;
	private long adminId;

	@BeforeEach
	void setUp() {
		checker.reset();
		memberId = memberFacade.join(MemberFixture.joinRequest().build(identityStore)).getId();
		adminId = memberFacade.join(MemberFixture.joinRequest().email("admin@crewrun.com").build(identityStore))
			.getId();
		memberFacade.grantAdmin("admin@crewrun.com");
	}

	@AfterEach
	void tearDown() {
		applicationRepository.deleteAll();
		sellerRepository.deleteAll();
		termsAgreementRepository.deleteAll();
		memberRepository.deleteAll();
	}

	@Test
	@DisplayName("정상 사업자면 심사 대기로 저장하고, 계좌번호는 끝 4자리만 돌려주고 DB에는 암호화해 둔다")
	void applyNormal() throws Exception {
		apply(memberId, "1234567890")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.message").value("스토어 입점을 신청했습니다."))
			.andExpect(jsonPath("$.data.id").isNumber())
			.andExpect(jsonPath("$.data.status").value("PENDING"))
			.andExpect(jsonPath("$.data.businessStatus").value("NORMAL"))
			.andExpect(jsonPath("$.data.businessLookupFailure").isEmpty())
			.andExpect(jsonPath("$.data.businessRecheckable").value(false))
			.andExpect(jsonPath("$.data.businessNumber").value("123-45-67890"))
			.andExpect(jsonPath("$.data.mailOrderNumber").value("2026-서울강남-01234"))
			.andExpect(jsonPath("$.data.accountNumberLast4").value("0678"))
			.andExpect(jsonPath("$.data.accountNumber").doesNotExist());

		String stored = jdbcTemplate.queryForObject(
			"select payout_account_number from member_store_seller_application", String.class);
		assertThat(stored).isNotEqualTo("1101230000678");
	}

	@Test
	@DisplayName("사업자번호 형식 오류는 400이고 국세청에 묻지 않는다")
	void invalidBusinessNumber() throws Exception {
		apply(memberId, "12345")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_REQUEST"))
			.andExpect(jsonPath("$.message").value("사업자등록번호는 숫자 10자리로 작성해주세요."));
		assertThat(checker.calls()).isZero();
		assertThat(applicationRepository.count()).isZero();
	}

	@Test
	@DisplayName("국세청 시간 초과는 부적격이 아니라 조회 실패로 남고, 승인 대상에 없다가 재조회로 정상이 되면 나온다")
	void lookupTimeoutThenRecheck() throws Exception {
		checker.willReturn(BusinessStatusLookup.failed(BusinessStatusLookup.TIMEOUT));
		long applicationId = idOf(apply(memberId, "1234567890")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.data.status").value("PENDING"))
			.andExpect(jsonPath("$.data.businessStatus").value("LOOKUP_FAILED"))
			.andExpect(jsonPath("$.data.businessLookupFailure").value("TIMEOUT"))
			.andExpect(jsonPath("$.data.businessRecheckable").value(true)));

		adminTargets().andExpect(jsonPath("$.data.length()").value(0));

		recheck(memberId, applicationId)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.message").value("사업자 상태를 다시 조회했습니다."))
			.andExpect(jsonPath("$.data.businessStatus").value("NORMAL"))
			.andExpect(jsonPath("$.data.businessLookupFailure").isEmpty());

		adminTargets()
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.length()").value(1))
			.andExpect(jsonPath("$.data[0].id").value(applicationId));
	}

	@Test
	@DisplayName("미존재·휴업·폐업이면 부적격으로 끝나 승인 대상에 없고, 새로 신청할 수 있다")
	void ineligibleThenReapply() throws Exception {
		checker.willReturn(BusinessStatusLookup.of(BusinessStatus.CLOSED));
		long applicationId = idOf(apply(memberId, "1234567890")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.data.status").value("INELIGIBLE"))
			.andExpect(jsonPath("$.data.businessStatus").value("CLOSED")));

		adminTargets().andExpect(jsonPath("$.data.length()").value(0));
		recheck(memberId, applicationId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("STORE_SELLER_BUSINESS_RECHECK_NOT_ALLOWED"));

		apply(memberId, "2234567890")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.data.status").value("PENDING"));
	}

	@Test
	@DisplayName("심사 대기 신청이 있으면 409이고, 국세청에 다시 묻지 않는다")
	void duplicate() throws Exception {
		apply(memberId, "1234567890").andExpect(status().isCreated());

		apply(memberId, "1234567890")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("STORE_SELLER_ALREADY_APPLIED"));
		assertThat(checker.calls()).isEqualTo(1);
	}

	@Test
	@DisplayName("같은 회원이 동시에 두 번 신청하면 하나만 저장된다")
	void concurrentApply() throws Exception {
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService executor = Executors.newFixedThreadPool(2);
		List<Future<Boolean>> results = new ArrayList<>();
		Callable<Boolean> task = () -> {
			start.await();
			try {
				storeSellerFacade.apply(memberId, request("1234567890"));
				return true;
			} catch (BusinessException exception) {
				return false;
			}
		};
		results.add(executor.submit(task));
		results.add(executor.submit(task));
		start.countDown();
		int success = 0;
		for (Future<Boolean> result : results) {
			success += result.get() ? 1 : 0;
		}
		executor.shutdown();

		assertThat(success).isEqualTo(1);
		assertThat(applicationRepository.count()).isEqualTo(1);
	}

	@Test
	@DisplayName("승인된 대회 판매자도 스토어 입점 신청이 없으면 스토어 신청 내역이 없고, 따로 신청할 수 있다")
	void raceSellerNeedsSeparateApplication() throws Exception {
		long sellerId = sellerFacade.apply(memberId, MemberFixture.sellerApplyRequest()).getId();
		sellerFacade.approve(adminId, sellerId);

		mockMvc.perform(get(MINE).header(MemberIdHeader.NAME, memberId))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORE_SELLER_APPLICATION_NOT_FOUND"));
		apply(memberId, "1234567890")
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.data.status").value("PENDING"));
	}

	@Test
	@DisplayName("남의 신청 재조회는 404, 정상으로 끝난 신청 재조회는 409다")
	void recheckGuards() throws Exception {
		long applicationId = idOf(apply(memberId, "1234567890"));
		long otherId = memberFacade.join(MemberFixture.joinRequest().build(identityStore)).getId();

		recheck(otherId, applicationId)
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORE_SELLER_APPLICATION_NOT_FOUND"));
		recheck(memberId, applicationId)
			.andExpect(status().isConflict());
		assertThat(checker.calls()).isEqualTo(1);
	}

	@Test
	@DisplayName("관리자가 아니면 승인 대상 목록을 볼 수 없다")
	void adminOnly() throws Exception {
		mockMvc.perform(get(ADMIN_TARGETS).header(MemberIdHeader.NAME, memberId))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("MEMBER_NOT_ADMIN"));
	}

	@Test
	@DisplayName("탈퇴한 회원은 내 신청을 조회할 수 없다")
	void withdrawnCannotReadMine() throws Exception {
		apply(memberId, "1234567890").andExpect(status().isCreated());
		var member = memberRepository.findById(memberId).orElseThrow();
		member.withdraw(LocalDateTime.now());
		memberRepository.save(member);

		mockMvc.perform(get(MINE).header(MemberIdHeader.NAME, memberId))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
	}

	private ResultActions apply(long id, String businessNumber) throws Exception {
		return mockMvc.perform(post(APPLICATIONS)
			.header(MemberIdHeader.NAME, id)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
				{
					"businessNumber": "%s",
					"mailOrderNumber": "2026-서울강남-01234",
					"businessName": "크루런 스포츠",
					"representativeName": "김러너",
					"bankCode": "004",
					"accountNumber": "1101230000678"
				}
				""".formatted(businessNumber)));
	}

	private ResultActions recheck(long id, long applicationId) throws Exception {
		return mockMvc.perform(post(APPLICATIONS + "/" + applicationId + "/business-status-check")
			.header(MemberIdHeader.NAME, id));
	}

	private ResultActions adminTargets() throws Exception {
		return mockMvc.perform(get(ADMIN_TARGETS).header(MemberIdHeader.NAME, adminId));
	}

	private static StoreSellerApplyRequestDto request(String businessNumber) {
		return new StoreSellerApplyRequestDto(businessNumber, "2026-서울강남-01234", "크루런 스포츠", "김러너", "004",
			"1101230000678");
	}

	private static long idOf(ResultActions actions) throws Exception {
		String body = actions.andReturn().getResponse().getContentAsString();
		return ((Number)JsonPath.read(body, "$.data.id")).longValue();
	}
}
