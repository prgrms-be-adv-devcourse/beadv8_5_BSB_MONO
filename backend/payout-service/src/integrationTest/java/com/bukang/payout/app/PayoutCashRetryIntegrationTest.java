package com.bukang.payout.app;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.web.server.context.WebServerApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

import com.bukang.cash.CashApplication;
import com.bukang.cash.config.CashWalletProperties;
import com.bukang.cash.domain.member.CashMember;
import com.bukang.cash.domain.payout.PayoutTransfer;
import com.bukang.cash.domain.payout.PayoutTransferStatus;
import com.bukang.cash.domain.payout.PayoutTransferType;
import com.bukang.cash.domain.seller.CashSeller;
import com.bukang.cash.domain.wallet.Wallet;
import com.bukang.cash.out.bank.BankTransferClient;
import com.bukang.cash.out.bank.BankTransferResult;
import com.bukang.cash.out.member.CashMemberRepository;
import com.bukang.cash.out.payout.PayoutTransferRepository;
import com.bukang.cash.out.seller.CashSellerRepository;
import com.bukang.cash.out.wallet.WalletRepository;
import com.bukang.common.global.eventpublisher.EventPublisher;
import com.bukang.payout.domain.BusinessDayCalendar;
import com.bukang.payout.domain.Payout;
import com.bukang.payout.domain.PayoutStatus;
import com.bukang.payout.out.CashPayoutTransferAdapter;
import com.bukang.payout.out.PayoutCreateFailureRepository;
import com.bukang.payout.out.PayoutItemRepository;
import com.bukang.payout.out.PayoutRepository;
import com.bukang.payout.out.PayoutStatusHistoryRepository;

@DataJpaTest
@ActiveProfiles("test")
@Import({PayoutPayStepUseCase.class, PayoutRaceCancelUseCase.class, PayoutLedgerUseCase.class,
	PayoutHoldUseCase.class, EventPublisher.class, BusinessDayCalendar.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class PayoutCashRetryIntegrationTest {
	private static final LocalDateTime PAY_TIME = LocalDateTime.of(2026, 11, 20, 4, 0);
	private static final long SELLER_ID = 50;
	private static final long SELLER_MEMBER_ID = 10;
	private static final String INTERNAL_KEY = "payout-cash-retry-test";

	@Autowired
	private PayoutPayStepUseCase payStep;
	@Autowired
	private PayoutRepository payouts;
	@Autowired
	private PayoutItemRepository items;
	@Autowired
	private PayoutStatusHistoryRepository history;
	@Autowired
	private PayoutCreateFailureRepository failures;

	@AfterEach
	void cleanUp() {
		failures.deleteAllInBatch();
		items.deleteAllInBatch();
		history.deleteAllInBatch();
		payouts.deleteAllInBatch();
	}

	@Test
	@DisplayName("캐시가 지급을 커밋하고 응답만 유실되면, 재시도로 정산을 완료하고 돈은 한 번만 옮긴다")
	void retryAfterCommittedCashResponseIsLost() {
		LocalDate raceDate = LocalDate.of(2026, 10, 17);
		Payout payout = Payout.finalStage(SELLER_ID, 10, "테스트 대회", raceDate,
			raceDate.plusDays(1).atTime(3, 0), new BusinessDayCalendar());
		payout.addItem(100, 50_000L, new BigDecimal("0.0550"), raceDate.minusDays(1));
		long payoutId = payouts.save(payout).getId();

		try (var cash = new SpringApplicationBuilder(CashApplication.class, TestBank.class)
			.profiles("test")
			.registerShutdownHook(false)
			.run("--spring.config.location=classpath:/payout-cash-test/",
				"--server.address=127.0.0.1", "--server.port=0",
				"--internal.api-key=" + INTERNAL_KEY)) {
			var members = cash.getBean(CashMemberRepository.class);
			var wallets = cash.getBean(WalletRepository.class);
			var walletProperties = cash.getBean(CashWalletProperties.class);
			for (long id : new long[] {walletProperties.holdingMemberId(), walletProperties.systemMemberId(),
				SELLER_MEMBER_ID}) {
				var member = members.save(new CashMember(id, PAY_TIME, PAY_TIME, "테스트 회원 " + id));
				wallets.save(new Wallet(member));
			}
			cash.getBean(CashSellerRepository.class)
				.save(new CashSeller(SELLER_ID, members.findById(SELLER_MEMBER_ID).orElseThrow()));
			var bank = cash.getBean(BankTransferClient.class);
			when(bank.transfer(anyString(), eq(SELLER_ID), eq(47_250L))).thenReturn(BankTransferResult.COMPLETED);

			int port = ((WebServerApplicationContext)cash).getWebServer().getPort();
			var successfulResponses = new AtomicInteger();
			var builder = RestClient.builder().requestInterceptor((request, body, execution) -> {
				var response = execution.execute(request, body);
				if (response.getStatusCode().is2xxSuccessful() && successfulResponses.getAndIncrement() == 0) {
					// 실제 캐시 서버가 2xx를 돌려준 뒤 첫 응답만 정산 쪽에 전달하지 않는다
					response.close();
					throw new SocketTimeoutException("지급 커밋 후 응답 유실");
				}
				return response;
			});
			var adapter = new CashPayoutTransferAdapter(builder, "http://127.0.0.1:" + port, INTERNAL_KEY);
			var pay = new PayoutPayUseCase(payStep, adapter);
			var transfers = cash.getBean(PayoutTransferRepository.class);

			assertThat(pay.run(PAY_TIME.toLocalDate(), PAY_TIME).unknown()).isEqualTo(1);
			assertThat(payouts.findById(payoutId).orElseThrow().getStatus()).isEqualTo(PayoutStatus.지급_중);
			assertThat(transfers.count()).isEqualTo(2); // 대금 하나와 수수료 하나가 이미 커밋됐다

			LocalDateTime retryTime = PAY_TIME.plusDays(1);
			assertThat(pay.run(retryTime.toLocalDate(), retryTime).paid()).isEqualTo(1);
			assertThat(payouts.findById(payoutId).orElseThrow().getStatus()).isEqualTo(PayoutStatus.지급_완료);
			assertThat(successfulResponses.get()).isEqualTo(2);
			assertThat(transfers.findAll())
				.extracting(PayoutTransfer::getPayoutId, PayoutTransfer::getTransferType,
					PayoutTransfer::getAmount, PayoutTransfer::getStatus)
				.containsExactlyInAnyOrder(
					tuple(payoutId, PayoutTransferType.SETTLEMENT, 47_250L, PayoutTransferStatus.COMPLETED),
					tuple(payoutId, PayoutTransferType.FEE, 2_750L, PayoutTransferStatus.COMPLETED));
			verify(bank).transfer(anyString(), eq(SELLER_ID), eq(47_250L));
			verifyNoMoreInteractions(bank);
			assertThat(wallets.findById(walletProperties.holdingMemberId()).orElseThrow().getBalance())
				.isEqualTo(-50_000);
			assertThat(wallets.findById(walletProperties.systemMemberId()).orElseThrow().getBalance())
				.isEqualTo(2_750);
		}
	}

	@TestConfiguration(proxyBeanMethods = false)
	static class TestBank {
		@Bean
		@Primary
		BankTransferClient testBankTransferClient() {
			return mock(BankTransferClient.class);
		}
	}
}
