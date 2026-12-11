package com.bukang.cash.in;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import com.bukang.cash.domain.charge.ChargeStatus;
import com.bukang.cash.domain.charge.WalletCharge;
import com.bukang.cash.domain.member.CashMember;
import com.bukang.cash.domain.wallet.Wallet;
import com.bukang.cash.out.charge.WalletChargeRepository;
import com.bukang.cash.out.member.CashMemberRepository;
import com.bukang.cash.out.member.MemberAdminPort;
import com.bukang.cash.out.wallet.WalletLedgerRepository;
import com.bukang.cash.out.wallet.WalletRepository;
import com.bukang.common.global.notify.SlackNotifier;
import com.bukang.common.shared.member.web.MemberIdHeader;

// 30분 넘게 결과를 몰라 알림이 간 충전을 관리자가 보고 정리하는 API
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiV1AdminUnresolvedChargeTest {
	private static final String URL = "/api/v1/cash/admin/unresolved-charges";
	private static final long ADMIN_ID = 1L;
	private static final long CUSTOMER_ID = 21L;

	@Autowired
	private MockMvc mockMvc;
	@Autowired
	private CashMemberRepository cashMemberRepository;
	@Autowired
	private WalletRepository walletRepository;
	@Autowired
	private WalletChargeRepository walletChargeRepository;
	@Autowired
	private WalletLedgerRepository walletLedgerRepository;
	@Autowired
	private TransactionTemplate transactionTemplate;

	@MockitoBean
	private MemberAdminPort memberAdminPort;
	@MockitoBean
	private SlackNotifier slackNotifier;

	@BeforeEach
	void setUp() {
		given(memberAdminPort.isAdmin(ADMIN_ID)).willReturn(true);
		LocalDateTime now = LocalDateTime.now();
		CashMember member = cashMemberRepository.save(new CashMember(CUSTOMER_ID, now.minusDays(10), now, "러너21"));
		walletRepository.save(new Wallet(member));
	}

	@AfterEach
	void tearDown() {
		walletChargeRepository.deleteAll();
		walletLedgerRepository.deleteAll();
		walletRepository.deleteAll();
		cashMemberRepository.deleteAll();
	}

	@Test
	@DisplayName("목록에는 알림이 갔고 아직 정리되지 않은 충전만 먼저 알린 순으로 나온다")
	void listsOnlyAlertedAndUnresolvedCharges() throws Exception {
		LocalDateTime now = LocalDateTime.now();
		createCharge("order_late", ChargeStatus.UNCERTAIN, now.minusMinutes(10));
		createCharge("order_early", ChargeStatus.IN_PROGRESS, now.minusMinutes(20));
		createCharge("order_not_alerted", ChargeStatus.UNCERTAIN, null);
		createCharge("order_resolved", ChargeStatus.COMPLETED, now.minusMinutes(30));

		mockMvc.perform(get(URL).header(MemberIdHeader.NAME, String.valueOf(ADMIN_ID)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.length()").value(2))
			.andExpect(jsonPath("$.data[0].orderId").value("order_early"))
			.andExpect(jsonPath("$.data[0].memberId").value(CUSTOMER_ID))
			.andExpect(jsonPath("$.data[0].amount").value(10_000))
			.andExpect(jsonPath("$.data[0].status").value("IN_PROGRESS"))
			.andExpect(jsonPath("$.data[1].orderId").value("order_late"));
	}

	@Test
	@DisplayName("승인됨으로 정리하면 충전을 완료로 바꾸고 신청 금액을 예치금에 넣고, 결제 키를 남기고, 슬랙에 정리됐다고 알린다")
	void resolveAsCompleted() throws Exception {
		createCharge("order_1", ChargeStatus.UNCERTAIN, LocalDateTime.now().minusMinutes(5));

		mockMvc.perform(post(URL + "/order_1/resolve")
				.header(MemberIdHeader.NAME, String.valueOf(ADMIN_ID))
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
					{"result": "COMPLETED", "pgPaymentKey": "toss_key_1"}
					"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.orderId").value("order_1"))
			.andExpect(jsonPath("$.data.status").value("COMPLETED"));

		WalletCharge charge = walletChargeRepository.findByIdempotencyKey("order_1").orElseThrow();
		assertThat(charge.getPgPaymentKey()).isEqualTo("toss_key_1");
		assertThat(walletRepository.findById(CUSTOMER_ID).orElseThrow().getBalance()).isEqualTo(10_000);
		verify(slackNotifier).sendAfterCommit(argThat(text -> text.contains("[충전 정리됨]") && text.contains("order_1")));
	}

	@Test
	@DisplayName("승인 안 됨으로 정리하면 충전을 실패로 바꾸고 예치금은 그대로 둔다")
	void resolveAsFailed() throws Exception {
		createCharge("order_1", ChargeStatus.IN_PROGRESS, LocalDateTime.now().minusMinutes(5));

		resolve("order_1", """
			{"result": "FAILED"}
			""")
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("FAILED"));

		assertThat(walletChargeRepository.findByIdempotencyKey("order_1").orElseThrow().getStatus())
			.isEqualTo(ChargeStatus.FAILED);
		assertThat(walletRepository.findById(CUSTOMER_ID).orElseThrow().getBalance()).isZero();
	}

	@Test
	@DisplayName("알림이 가지 않은 충전은 아직 확정이나 재확인이 처리 중일 수 있어 409로 거절한다")
	void rejectsNotAlertedCharge() throws Exception {
		createCharge("order_1", ChargeStatus.UNCERTAIN, null);

		resolve("order_1", """
			{"result": "FAILED"}
			""")
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("CHARGE_NOT_ALERTED"));

		assertThat(walletChargeRepository.findByIdempotencyKey("order_1").orElseThrow().getStatus())
			.isEqualTo(ChargeStatus.UNCERTAIN);
	}

	@Test
	@DisplayName("이미 정리된 충전을 다시 정리하면 409로 거절해 예치금이 두 번 들어가지 않는다")
	void rejectsAlreadyResolvedCharge() throws Exception {
		createCharge("order_1", ChargeStatus.UNCERTAIN, LocalDateTime.now().minusMinutes(5));
		String body = """
			{"result": "COMPLETED", "pgPaymentKey": "toss_key_1"}
			""";
		resolve("order_1", body).andExpect(status().isOk());

		resolve("order_1", body).andExpect(status().isConflict());

		assertThat(walletRepository.findById(CUSTOMER_ID).orElseThrow().getBalance()).isEqualTo(10_000);
	}

	@Test
	@DisplayName("승인됨인데 토스 결제 키가 없으면 400으로 거절한다")
	void rejectsCompletedWithoutPaymentKey() throws Exception {
		createCharge("order_1", ChargeStatus.UNCERTAIN, LocalDateTime.now().minusMinutes(5));

		resolve("order_1", """
			{"result": "COMPLETED"}
			""")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("CHARGE_PAYMENT_KEY_REQUIRED"));
	}

	@Test
	@DisplayName("없는 충전이면 404를 돌려준다")
	void rejectsUnknownCharge() throws Exception {
		resolve("order_none", """
			{"result": "FAILED"}
			""")
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("CHARGE_NOT_FOUND"));
	}

	@Test
	@DisplayName("관리자가 아니면 정리하지 않고 403을 돌려준다")
	void rejectsNonAdmin() throws Exception {
		createCharge("order_1", ChargeStatus.UNCERTAIN, LocalDateTime.now().minusMinutes(5));
		given(memberAdminPort.isAdmin(ADMIN_ID)).willReturn(false);

		resolve("order_1", """
			{"result": "FAILED"}
			""")
			.andExpect(status().isForbidden());

		assertThat(walletChargeRepository.findByIdempotencyKey("order_1").orElseThrow().getStatus())
			.isEqualTo(ChargeStatus.UNCERTAIN);
		verify(slackNotifier, never()).sendAfterCommit(anyString());
	}

	private ResultActions resolve(String orderId, String body) throws Exception {
		return mockMvc.perform(post(URL + "/" + orderId + "/resolve")
			.header(MemberIdHeader.NAME, String.valueOf(ADMIN_ID))
			.contentType(MediaType.APPLICATION_JSON)
			.content(body));
	}

	private void createCharge(String orderId, ChargeStatus status, LocalDateTime alertedAt) {
		transactionTemplate.executeWithoutResult(tx -> {
			Wallet wallet = walletRepository.findById(CUSTOMER_ID).orElseThrow();
			WalletCharge charge = new WalletCharge(wallet, 10_000, "TOSS", orderId);
			ReflectionTestUtils.setField(charge, "status", status);
			ReflectionTestUtils.setField(charge, "unresolvedAlertedAt", alertedAt);
			walletChargeRepository.save(charge);
		});
	}
}
