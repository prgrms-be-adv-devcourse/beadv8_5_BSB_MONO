package com.bukang.member.store.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.bukang.member.out.InternalHttpClients;
import com.bukang.member.store.out.business.BusinessStatusChecker;
import com.bukang.member.store.out.business.FakeBusinessStatusChecker;
import com.bukang.member.store.out.business.NtsBusinessStatusChecker;

// 키가 있으면 국세청에 묻고, 없으면 운영을 포함해 가짜 조회를 쓴다 (계좌 확인 PayoutAccountConfig와 같은 방식)
@Configuration
public class BusinessStatusConfig {
	@Bean
	public BusinessStatusChecker businessStatusChecker(BusinessStatusProperties properties) {
		if (properties.hasKey()) {
			return new NtsBusinessStatusChecker(
				InternalHttpClients.create(properties.baseUrl(), properties.timeout()), properties.serviceKey());
		}
		return new FakeBusinessStatusChecker();
	}
}
