package com.bukang.member.store.in;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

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
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.bukang.common.shared.member.web.MemberIdHeader;
import com.bukang.common.shared.notification.NotificationKind;
import com.bukang.common.shared.notification.event.NotificationRequestedEvent;
import com.bukang.member.app.MemberFacade;
import com.bukang.member.domain.PayoutAccountHolderType;
import com.bukang.member.domain.exception.SellerAccountNotVerifiedException;
import com.bukang.member.domain.exception.SellerAccountVerifyUnavailableException;
import com.bukang.member.out.MemberRepository;
import com.bukang.member.out.TermsAgreementRepository;
import com.bukang.member.out.identity.InMemoryIdentityVerificationStore;
import com.bukang.member.out.payoutaccount.InMemoryPayoutAccountVerifyLimiter;
import com.bukang.member.out.payoutaccount.PayoutAccountInquiry;
import com.bukang.member.out.payoutaccount.StubPayoutAccountVerifier;
import com.bukang.member.store.app.StoreSellerApplyUseCase;
import com.bukang.member.store.app.StoreSellerFacade;
import com.bukang.member.store.domain.BusinessStatus;
import com.bukang.member.store.domain.BusinessStatusLookup;
import com.bukang.member.store.domain.PayoutAccountStatus;
import com.bukang.member.store.out.StoreSellerApplicationRepository;
import com.bukang.member.store.out.business.StubBusinessStatusChecker;
import com.bukang.member.support.MemberFixture;
import com.jayway.jsonpath.JsonPath;

// 스토어 정산 계좌 예금주 확인과 지급 보류 사유 (CRC-36 M03). X-Member-Id 헤더는 테스트에서 직접 넣는다
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@RecordApplicationEvents
@Import({InMemoryIdentityVerificationStore.Config.class, InMemoryPayoutAccountVerifyLimiter.Config.class,
	StubBusinessStatusChecker.Config.class, StubPayoutAccountVerifier.Config.class})
class ApiV1StoreSellerPayoutAccountTest {
	private static final String APPLICATIONS = "/api/v1/member/store/seller-applications";

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private ApplicationEvents events;
	@Autowired
	private InMemoryIdentityVerificationStore identityStore;
	@Autowired
	private InMemoryPayoutAccountVerifyLimiter limiter;
	@Autowired
	private StubPayoutAccountVerifier verifier;
	@Autowired
	private StubBusinessStatusChecker businessChecker;
	@Autowired
	private MemberFacade memberFacade;
	@Autowired
	private StoreSellerFacade storeSellerFacade;
	@Autowired
	private StoreSellerApplyUseCase applyUseCase;
	@Autowired
	private StoreSellerApplicationRepository applicationRepository;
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
		verifier.reset();
		limiter.clear();
		businessChecker.reset();
		memberId = memberFacade.join(MemberFixture.joinRequest().build(identityStore)).getId();
		adminId = memberFacade.join(MemberFixture.joinRequest().email("admin@crewrun.com").build(identityStore))
			.getId();
		memberFacade.grantAdmin("admin@crewrun.com");
	}

	@AfterEach
	void tearDown() {
		applicationRepository.deleteAll();
		termsAgreementRepository.deleteAll();
		memberRepository.deleteAll();
	}

	@Test
	@DisplayName("예금주가 대표자와 같으면 확인됨이고, 승인되면 정산금을 지급할 수 있다. 은행은 트랜잭션 밖에서 사업자 명의로 묻는다")
	void verifiedThenPayable() throws Exception {
		verifier.answer(inquiry -> "김 러너");

		long applicationId = idOf(apply(memberId)
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.data.payoutAccountStatus").value("VERIFIED"))
			.andExpect(jsonPath("$.data.payoutAccountRecheckable").value(false))
			.andExpect(jsonPath("$.data.accountNumber").doesNotExist()));
		storeSeller(memberId)
			.andExpect(jsonPath("$.data.payable").value(false))
			.andExpect(jsonPath("$.data.payoutHoldReason").value("NOT_STORE_SELLER"));

		storeSellerFacade.approve(adminId, applicationId);

		storeSeller(memberId)
			.andExpect(jsonPath("$.data.payoutAccountStatus").value("VERIFIED"))
			.andExpect(jsonPath("$.data.payable").value(true))
			.andExpect(jsonPath("$.data.payoutHoldReason").isEmpty());
		PayoutAccountInquiry inquiry = verifier.inquiries().getFirst();
		assertThat(inquiry.holderType()).isEqualTo(PayoutAccountHolderType.BUSINESS);
		assertThat(inquiry.holderInfo()).isEqualTo("1234567890");
		assertThat(verifier.transactionActive()).containsOnly(false);
		assertThat(heldNotifications()).isEmpty();
	}

	@Test
	@DisplayName("예금주가 대표자·상호와 다르면 불일치로 신청은 받되 지급을 보류하고 알리며, 다시 확인할 수 없다")
	void mismatchHoldsPayout() throws Exception {
		verifier.answer(inquiry -> "다른사람");

		long applicationId = idOf(apply(memberId)
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.data.status").value("PENDING"))
			.andExpect(jsonPath("$.data.payoutAccountStatus").value("MISMATCH")));
		storeSellerFacade.approve(adminId, applicationId);

		storeSeller(memberId)
			.andExpect(jsonPath("$.data.sellable").value(true))
			.andExpect(jsonPath("$.data.payable").value(false))
			.andExpect(jsonPath("$.data.payoutHoldReason").value("PAYOUT_ACCOUNT_MISMATCH"));
		assertThat(heldNotifications()).singleElement()
			.satisfies(event -> assertThat(event.memberId()).isEqualTo(memberId));
		recheck(memberId, applicationId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("STORE_SELLER_PAYOUT_ACCOUNT_RECHECK_NOT_ALLOWED"));
	}

	@Test
	@DisplayName("은행이 맞지 않다고 답해도 불일치로 남는다")
	void bankRejectIsMismatch() throws Exception {
		verifier.answer(inquiry -> {
			throw new SellerAccountNotVerifiedException();
		});

		apply(memberId)
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.data.payoutAccountStatus").value("MISMATCH"));
	}

	@Test
	@DisplayName("은행에 닿지 못하면 조회 실패로 남고 횟수를 돌려주며, 다시 확인해 확인됨이 될 수 있다")
	void lookupFailedThenRecheck() throws Exception {
		verifier.answer(inquiry -> {
			throw new SellerAccountVerifyUnavailableException();
		});
		long applicationId = idOf(apply(memberId)
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.data.payoutAccountStatus").value("LOOKUP_FAILED"))
			.andExpect(jsonPath("$.data.payoutAccountRecheckable").value(true)));
		assertThat(heldNotifications()).hasSize(1);

		verifier.answer(PayoutAccountInquiry::applicantName);
		recheck(memberId, applicationId)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.message").value("정산 계좌를 다시 확인했습니다."))
			.andExpect(jsonPath("$.data.payoutAccountStatus").value("VERIFIED"))
			.andExpect(jsonPath("$.data.payoutAccountRecheckable").value(false));

		// 조회 실패는 횟수를 돌려줘 신청·재확인 두 번 중 한 번만 쓴 셈이다
		for (int i = 0; i < 4; i++) {
			assertThat(limiter.tryAcquire(memberId)).isTrue();
		}
		assertThat(limiter.tryAcquire(memberId)).isFalse();
	}

	@Test
	@DisplayName("휴업·폐업으로 끝난 신청은 계좌 조회에 실패해도 지급 보류 알림을 보내지 않고 다시 확인할 수 없다")
	void ineligibleApplicationIsNotNotified() throws Exception {
		businessChecker.willReturn(BusinessStatusLookup.of(BusinessStatus.CLOSED));
		verifier.answer(inquiry -> {
			throw new SellerAccountVerifyUnavailableException();
		});

		long applicationId = idOf(apply(memberId)
			.andExpect(jsonPath("$.data.status").value("INELIGIBLE"))
			.andExpect(jsonPath("$.data.payoutAccountStatus").value("LOOKUP_FAILED"))
			.andExpect(jsonPath("$.data.payoutAccountRecheckable").value(false)));

		assertThat(heldNotifications()).isEmpty();
		recheck(memberId, applicationId).andExpect(status().isConflict());
	}

	@Test
	@DisplayName("남의 신청 계좌는 다시 확인할 수 없다(404)")
	void othersApplication() throws Exception {
		verifier.answer(inquiry -> {
			throw new SellerAccountVerifyUnavailableException();
		});
		long applicationId = idOf(apply(memberId));
		long otherId = memberFacade.join(MemberFixture.joinRequest().build(identityStore)).getId();

		recheck(otherId, applicationId)
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORE_SELLER_APPLICATION_NOT_FOUND"));
	}

	@Test
	@DisplayName("계좌 확인 하루 횟수를 넘으면 429이고, 국세청에 묻지 않고 신청도 저장하지 않는다")
	void tooManyAccountChecks() throws Exception {
		for (int i = 0; i < 5; i++) {
			limiter.tryAcquire(memberId);
		}

		apply(memberId)
			.andExpect(status().isTooManyRequests())
			.andExpect(jsonPath("$.code").value("SELLER_ACCOUNT_VERIFY_TOO_MANY_REQUESTS"));
		assertThat(businessChecker.calls()).isZero();
		assertThat(applicationRepository.count()).isZero();
	}

	@Test
	@DisplayName("불일치 계좌를 바꾸면 다시 확인해 확인됨이 되고 지급 보류가 풀린다. 새 계좌로 은행에 묻는다 (CRC-101)")
	void changeAccountResolvesMismatch() throws Exception {
		verifier.answer(inquiry -> "다른사람");
		long applicationId = idOf(apply(memberId));
		storeSellerFacade.approve(adminId, applicationId);

		verifier.answer(inquiry -> "김러너");
		changeAccount(memberId, applicationId, "088", "5559994321")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.message").value("정산 계좌를 바꿨습니다."))
			.andExpect(jsonPath("$.data.payoutAccountStatus").value("VERIFIED"))
			.andExpect(jsonPath("$.data.bankCode").value("088"))
			.andExpect(jsonPath("$.data.accountNumberLast4").value("4321"))
			.andExpect(jsonPath("$.data.accountNumber").doesNotExist());

		storeSeller(memberId)
			.andExpect(jsonPath("$.data.payable").value(true))
			.andExpect(jsonPath("$.data.payoutHoldReason").isEmpty());
		PayoutAccountInquiry last = verifier.inquiries().getLast();
		assertThat(last.accountNumber()).isEqualTo("5559994321");
		assertThat(last.bankCode()).isEqualTo("088");
		assertThat(verifier.transactionActive()).containsOnly(false);
		// 처음 불일치 때 한 번만 알리고, 확인됨으로 바뀔 때는 알리지 않는다
		assertThat(heldNotifications()).hasSize(1);
		String stored = jdbcTemplate.queryForObject(
			"select payout_account_number from member_store_seller_application", String.class);
		assertThat(stored).isNotEqualTo("5559994321");
	}

	@Test
	@DisplayName("바꾼 계좌도 불일치면 보류 알림을 다시 보내고, 남의 신청은 404, 반려된 신청은 409다 (CRC-101)")
	void changeAccountGuards() throws Exception {
		long applicationId = idOf(apply(memberId));
		long otherId = memberFacade.join(MemberFixture.joinRequest().build(identityStore)).getId();

		changeAccount(otherId, applicationId, "088", "5559994321")
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORE_SELLER_APPLICATION_NOT_FOUND"));

		verifier.answer(inquiry -> "다른사람");
		changeAccount(memberId, applicationId, "088", "5559994321")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.payoutAccountStatus").value("MISMATCH"));
		assertThat(heldNotifications()).hasSize(1);

		storeSellerFacade.reject(adminId, applicationId, "서류 미비");
		changeAccount(memberId, applicationId, "088", "5559994321")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("STORE_SELLER_PAYOUT_ACCOUNT_CHANGE_NOT_ALLOWED"));
		changeAccount(memberId, applicationId, "088", "12")
			.andExpect(status().isBadRequest());
	}

	@Test
	@DisplayName("계좌 재확인 중 계좌가 바뀌면 옛 계좌의 확인됨 결과로 새 계좌를 덮어쓰지 않는다 (CRC-101)")
	void staleRecheckDoesNotOverwriteChangedAccount() throws Exception {
		verifier.answer(inquiry -> {
			throw new SellerAccountVerifyUnavailableException();
		});
		long applicationId = idOf(apply(memberId));
		storeSellerFacade.approve(adminId, applicationId);

		// 새 계좌로 바꿨는데 은행 장애로 여전히 조회 실패 상태
		changeAccount(memberId, applicationId, "088", "5559994321")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.payoutAccountStatus").value("LOOKUP_FAILED"));

		// 옛 계좌(004/1101230000678)의 늦은 VERIFIED 재확인 결과가 도착해도 새 계좌 상태를 덮어쓰지 않는다
		var after = applyUseCase.recheckPayoutAccount(memberId, applicationId, "004", "1101230000678",
			PayoutAccountStatus.VERIFIED, LocalDateTime.now());
		assertThat(after.getPayoutBankCode()).isEqualTo("088");
		assertThat(after.getPayoutAccountNumber()).isEqualTo("5559994321");
		assertThat(after.getPayoutAccountStatus()).isEqualTo(PayoutAccountStatus.LOOKUP_FAILED);
		assertThat(after.isPayable()).isFalse();
	}

	@Test
	@DisplayName("탈퇴한 판매자는 계좌 재확인·변경 모두 404 MEMBER_NOT_FOUND다")
	void withdrawnCannotRecheckOrChangeAccount() throws Exception {
		verifier.answer(inquiry -> {
			throw new SellerAccountVerifyUnavailableException();
		});
		long applicationId = idOf(apply(memberId));
		storeSellerFacade.approve(adminId, applicationId);
		var member = memberRepository.findById(memberId).orElseThrow();
		member.withdraw(LocalDateTime.now());
		memberRepository.save(member);

		recheck(memberId, applicationId)
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
		changeAccount(memberId, applicationId, "088", "5559994321")
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
	}

	private ResultActions changeAccount(long id, long applicationId, String bankCode, String accountNumber)
		throws Exception {
		return mockMvc.perform(put(APPLICATIONS + "/" + applicationId + "/payout-account")
			.header(MemberIdHeader.NAME, id)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"bankCode\": \"%s\", \"accountNumber\": \"%s\"}".formatted(bankCode, accountNumber)));
	}

	private List<NotificationRequestedEvent> heldNotifications() {
		return events.stream(NotificationRequestedEvent.class)
			.filter(event -> event.kind() == NotificationKind.PAYOUT_HELD)
			.toList();
	}

	private ResultActions apply(long id) throws Exception {
		return mockMvc.perform(post(APPLICATIONS)
			.header(MemberIdHeader.NAME, id)
			.contentType(MediaType.APPLICATION_JSON)
			.content("""
				{
					"businessNumber": "123-45-67890",
					"mailOrderNumber": "2026-서울강남-01234",
					"businessName": "크루런 스포츠",
					"representativeName": "김러너",
					"bankCode": "004",
					"accountNumber": "1101230000678"
				}
				"""));
	}

	private ResultActions recheck(long id, long applicationId) throws Exception {
		return mockMvc.perform(post(APPLICATIONS + "/" + applicationId + "/payout-account-check")
			.header(MemberIdHeader.NAME, id));
	}

	private ResultActions storeSeller(long id) throws Exception {
		return mockMvc.perform(get("/internal/v1/member/members/" + id + "/store-seller"));
	}

	private static long idOf(ResultActions actions) throws Exception {
		String body = actions.andReturn().getResponse().getContentAsString();
		return ((Number)JsonPath.read(body, "$.data.id")).longValue();
	}
}
