package com.bukang.order.store.out.product;

import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.bukang.common.global.rsdata.RsData;
import com.bukang.order.domain.exception.ExternalServiceUnavailableException;
import com.bukang.order.out.InternalHttpClients;
import com.bukang.order.store.domain.StoreProductSaleStatus;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@Component
@ConditionalOnProperty(prefix = "order.clients.product", name = "store-mode", havingValue = "http")
class HttpStoreCartProductAdapter implements StoreCartProductPort {
	private static final String PATH = "/internal/v1/product/store/cart-options/search";
	private static final String UNAVAILABLE_MESSAGE = "스토어 상품 정보를 확인하지 못했습니다. 잠시 뒤 다시 시도해주세요.";
	private static final ParameterizedTypeReference<RsData<ProductOptionsResponse>> RESPONSE_TYPE =
		new ParameterizedTypeReference<>() {
		};

	private final RestClient restClient;

	HttpStoreCartProductAdapter(
		@Value("${order.clients.product.base-url}") String baseUrl,
		@Value("${order.clients.timeout}") Duration timeout
	) {
		this.restClient = InternalHttpClients.create(baseUrl, timeout);
	}

	@Override
	public Map<ProductOption, ProductOptionInfo> findOptions(List<ProductOption> options) {
		RsData<ProductOptionsResponse> response;
		try {
			response = restClient.post()
				.uri(PATH)
				.body(new ProductOptionsRequest(options))
				.retrieve()
				.body(RESPONSE_TYPE);
		} catch (RestClientException exception) {
			throw new ExternalServiceUnavailableException(UNAVAILABLE_MESSAGE);
		}
		if (response == null || response.data() == null || response.data().items() == null) {
			throw new ExternalServiceUnavailableException(UNAVAILABLE_MESSAGE);
		}

		Map<ProductOption, ProductOptionInfo> results = new HashMap<>();
		for (ProductOptionBody item : response.data().items()) {
			if (item == null || !item.isComplete()
				|| results.putIfAbsent(new ProductOption(item.productId(), item.optionId()), item.toInfo()) != null) {
				throw new ExternalServiceUnavailableException(UNAVAILABLE_MESSAGE);
			}
		}
		if (!results.keySet().equals(Set.copyOf(options))) {
			throw new ExternalServiceUnavailableException(UNAVAILABLE_MESSAGE);
		}
		return results;
	}

	private record ProductOptionsRequest(List<ProductOption> items) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	private record ProductOptionsResponse(List<ProductOptionBody> items) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	private record ProductOptionBody(
		Long productId,
		Long optionId,
		Long sellerId,
		String productName,
		String optionName,
		Long unitPrice,
		Integer purchasableQuantity,
		StoreProductSaleStatus saleStatus
	) {
		ProductOptionInfo toInfo() {
			return new ProductOptionInfo(sellerId, productName, optionName, unitPrice, purchasableQuantity, saleStatus);
		}

		boolean isComplete() {
			return productId != null && sellerId != null && productName != null
				&& unitPrice != null && unitPrice >= 0 && purchasableQuantity != null && purchasableQuantity >= 0
				&& saleStatus != null;
		}
	}
}
