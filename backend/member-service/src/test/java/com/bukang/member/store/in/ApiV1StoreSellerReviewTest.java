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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.bukang.common.global.exception.BusinessException;
import com.bukang.common.shared.member.web.MemberIdHeader;
import com.bukang.member.app.MemberFacade;
import com.bukang.member.app.SellerFacade;
import com.bukang.member.domain.Member;
import com.bukang.member.out.MemberRepository;
import com.bukang.member.out.SellerRepository;
import com.bukang.member.out.TermsAgreementRepository;
import com.bukang.member.out.identity.InMemoryIdentityVerificationStore;
import com.bukang.member.out.payoutaccount.InMemoryPayoutAccountVerifyLimiter;
import com.bukang.member.store.app.StoreSellerFacade;
import com.bukang.member.store.domain.BusinessStatusLookup;
import com.bukang.member.store.domain.StoreSellerApplication;
import com.bukang.member.store.domain.StoreSellerApplicationStatus;
import com.bukang.member.store.dto.StoreSellerApplyRequestDto;
import com.bukang.member.store.out.StoreSellerApplicationRepository;
import com.bukang.member.store.out.business.StubBusinessStatusChecker;
import com.bukang.member.support.MemberFixture;

// 스토어 입점 신청 심사와 스토어 판매자 판정 (CRC-35 M02). X-Member-Id 헤더는 테스트에서 직접 넣는다
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({InMemoryIdentityVerificationStore.Config.class, InMemoryPayoutAccountVerifyLimiter.Config.class,
	StubBusinessStatusChecker.Config.class})
class ApiV1StoreSellerReviewTest {
	private static final String ADMIN = "/api/v1/member/admin/store/seller-applications";
	private static final String MINE = "/api/v1/member/store/seller-applications/me";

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
	@DisplayName("승인하면 스토어 판매자가 되고, 승인 전에는 판매할 수 없다")
	void approveMakesSellable() throws Exception {
		long applicationId = applyNormal();
		storeSeller(memberId)
			.andExpect(jsonPath("$.data.status").value("PENDING"))
			.andExpect(jsonPath("$.data.sellable").value(false));

		approve(adminId, applicationId)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.message").value("스토어 입점 신청을 승인했습니다."))
			.andExpect(jsonPath("$.data.status").value("APPROVED"))
			.andExpect(jsonPath("$.data.reviewedAt").isNotEmpty());

		storeSeller(memberId)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.applicationId").value(applicationId))
			.andExpect(jsonPath("$.data.status").value("APPROVED"))
			.andExpect(jsonPath("$.data.sellable").value(true));
		assertThat(applicationRepository.findById(applicationId).orElseThrow().getReviewedBy()).isEqualTo(adminId);
	}

	@Test
	@DisplayName("반려하면 사유를 신청자가 보고, 판매할 수 없으며, 다시 심사하면 409다")
	void rejectShowsReasonToApplicant() throws Exception {
		long applicationId = applyNormal();

		reject(adminId, applicationId, "통신판매업 신고번호를 확인할 수 없습니다.")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.message").value("스토어 입점 신청을 반려했습니다."))
			.andExpect(jsonPath("$.data.status").value("REJECTED"));

		mockMvc.perform(get(MINE).header(MemberIdHeader.NAME, memberId))
			.andExpect(jsonPath("$.data.status").value("REJECTED"))
			.andExpect(jsonPath("$.data.rejectReason").value("통신판매업 신고번호를 확인할 수 없습니다."));
		storeSeller(memberId).andExpect(jsonPath("$.data.sellable").value(false));
		approve(adminId, applicationId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("STORE_SELLER_NOT_REVIEWABLE"));
	}

	@Test
	@DisplayName("국세청 조회에 실패한 신청은 승인할 수 없지만 반려는 할 수 있다")
	void lookupFailedCannotBeApproved() throws Exception {
		checker.willReturn(BusinessStatusLookup.failed(BusinessStatusLookup.TIMEOUT));
		long applicationId = storeSellerFacade.apply(memberId, request()).id();

		approve(adminId, applicationId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.message").value("국세청이 정상 사업자라고 답한 신청만 승인할 수 있습니다."));
		reject(adminId, applicationId, "사업자 상태를 확인할 수 없습니다.")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("REJECTED"));
	}

	@Test
	@DisplayName("승인된 대회 판매자라도 스토어 승인이 없으면 스토어 판매자가 아니다")
	void raceSellerIsNotStoreSeller() throws Exception {
		long sellerId = sellerFacade.apply(memberId, MemberFixture.sellerApplyRequest()).getId();
		sellerFacade.approve(adminId, sellerId);

		storeSeller(memberId)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.applicationId").isEmpty())
			.andExpect(jsonPath("$.data.status").isEmpty())
			.andExpect(jsonPath("$.data.sellable").value(false));
	}

	@Test
	@DisplayName("관리자가 아니면 승인·반려할 수 없고, 반려 사유가 비면 400이다")
	void guards() throws Exception {
		long applicationId = applyNormal();

		approve(memberId, applicationId)
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("MEMBER_NOT_ADMIN"));
		reject(memberId, applicationId, "사유")
			.andExpect(status().isForbidden());
		reject(adminId, applicationId, " ")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value("반려 사유를 작성해주세요."));
		approve(adminId, 999_999L)
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("STORE_SELLER_APPLICATION_NOT_FOUND"));
		storeSeller(999_999L)
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
		assertThat(applicationRepository.findById(applicationId).orElseThrow().getStatus())
			.isEqualTo(StoreSellerApplicationStatus.PENDING);
	}

	@Test
	@DisplayName("신청자가 탈퇴했으면 승인하지 않고 404이며, 내부 조회도 404다")
	void withdrawnApplicantCannotBeApproved() throws Exception {
		long applicationId = applyNormal();
		Member member = memberRepository.findById(memberId).orElseThrow();
		member.withdraw(LocalDateTime.now());
		memberRepository.save(member);

		approve(adminId, applicationId)
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("MEMBER_NOT_FOUND"));
		storeSeller(memberId)
			.andExpect(status().isNotFound());
		assertThat(applicationRepository.findById(applicationId).orElseThrow().getStatus())
			.isEqualTo(StoreSellerApplicationStatus.PENDING);
	}

	@Test
	@DisplayName("같은 신청을 동시에 승인·반려하면 하나만 반영되고 나머지는 409다")
	void concurrentReview() throws Exception {
		long applicationId = applyNormal();
		CountDownLatch start = new CountDownLatch(1);
		ExecutorService executor = Executors.newFixedThreadPool(2);
		List<Future<Boolean>> results = new ArrayList<>();
		results.add(executor.submit(attempt(start, () -> storeSellerFacade.approve(adminId, applicationId))));
		results.add(executor.submit(attempt(start,
			() -> storeSellerFacade.reject(adminId, applicationId, "동시 반려"))));
		start.countDown();
		int success = 0;
		for (Future<Boolean> result : results) {
			success += result.get() ? 1 : 0;
		}
		executor.shutdown();

		assertThat(success).isEqualTo(1);
		StoreSellerApplication application = applicationRepository.findById(applicationId).orElseThrow();
		assertThat(application.getStatus()).isIn(StoreSellerApplicationStatus.APPROVED,
			StoreSellerApplicationStatus.REJECTED);
	}

	private static Callable<Boolean> attempt(CountDownLatch start, Runnable review) {
		return () -> {
			start.await();
			try {
				review.run();
				return true;
			} catch (BusinessException exception) {
				return false;
			}
		};
	}

	private long applyNormal() {
		return storeSellerFacade.apply(memberId, request()).id();
	}

	private ResultActions approve(long id, long applicationId) throws Exception {
		return mockMvc.perform(post(ADMIN + "/" + applicationId + "/approval").header(MemberIdHeader.NAME, id));
	}

	private ResultActions reject(long id, long applicationId, String reason) throws Exception {
		return mockMvc.perform(post(ADMIN + "/" + applicationId + "/rejection")
			.header(MemberIdHeader.NAME, id)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"reason\": \"%s\"}".formatted(reason)));
	}

	private ResultActions storeSeller(long id) throws Exception {
		return mockMvc.perform(get("/internal/v1/member/members/" + id + "/store-seller"));
	}

	private static StoreSellerApplyRequestDto request() {
		return new StoreSellerApplyRequestDto("1234567890", "2026-서울강남-01234", "크루런 스포츠", "김러너", "004",
			"1101230000678");
	}
}
