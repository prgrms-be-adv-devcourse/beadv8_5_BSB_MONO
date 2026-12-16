package com.bukang.inquiry.out.file;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.bukang.inquiry.out.InternalHttpClients;
import com.bukang.inquiry.store.out.HttpStoreDisputeFileAdapter;

/**
 * 파일 서비스를 실제 HTTP로 부를 때만 켠다 (inquiry.clients.file.mode=http). fake이면 FakeStoreDisputeFileAdapter가 답한다
 */
@Configuration
@ConditionalOnProperty(prefix = "inquiry.clients.file", name = "mode", havingValue = "http")
public class FileClientConfig {
	@Bean
	public HttpStoreDisputeFileAdapter httpStoreDisputeFileAdapter(
		@Value("${inquiry.clients.file.base-url}") String baseUrl,
		@Value("${inquiry.clients.timeout}") Duration timeout
	) {
		return new HttpStoreDisputeFileAdapter(InternalHttpClients.create(baseUrl, timeout));
	}
}
