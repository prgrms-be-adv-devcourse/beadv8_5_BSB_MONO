package com.bukang.member.store.out.business;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import com.bukang.member.store.domain.BusinessStatus;
import com.bukang.member.store.domain.BusinessStatusLookup;

/**
 * 테스트용 국세청 조회. 넣어 둔 결과를 차례로 돌려주고, 다 쓰면 정상으로 답한다. 부른 횟수를 센다
 * @Import(StubBusinessStatusChecker.Config.class)로 바꿔 끼운다
 */
public class StubBusinessStatusChecker implements BusinessStatusChecker {
	private final Deque<BusinessStatusLookup> results = new ArrayDeque<>();
	private final AtomicInteger calls = new AtomicInteger();

	@Override
	public synchronized BusinessStatusLookup check(String businessNumber) {
		calls.incrementAndGet();
		BusinessStatusLookup next = results.poll();
		return next != null ? next : BusinessStatusLookup.of(BusinessStatus.NORMAL);
	}

	public synchronized void willReturn(BusinessStatusLookup... lookups) {
		for (BusinessStatusLookup lookup : lookups) {
			results.add(lookup);
		}
	}

	public int calls() {
		return calls.get();
	}

	public synchronized void reset() {
		results.clear();
		calls.set(0);
	}

	@TestConfiguration
	public static class Config {
		@Bean
		@Primary
		public StubBusinessStatusChecker stubBusinessStatusChecker() {
			return new StubBusinessStatusChecker();
		}
	}
}
