package com.bukang.order.store.in;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "order.clients.product.store-mode=http")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ApiV1StoreCartTest {
	private static final String REQUEST_CONTRACT = "contracts/store-cart-options/v1/request.json";
	private static final String RESPONSE_CONTRACT = "contracts/store-cart-options/v1/response.json";
	private static final String SEARCH_PATH = "/internal/v1/product/store/cart-options/search";
	private static final AtomicReference<RecordedRequest> RECORDED_REQUEST = new AtomicReference<>();

	private static HttpServer productServer;

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private ObjectMapper objectMapper;

	@DynamicPropertySource
	static void productConnection(DynamicPropertyRegistry properties) throws IOException {
		productServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		productServer.createContext(SEARCH_PATH, exchange -> {
			try (exchange) {
				String method = exchange.getRequestMethod();
				String path = exchange.getRequestURI().getPath();
				String requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
				RECORDED_REQUEST.set(new RecordedRequest(method, path, requestBody));

				byte[] body = new ClassPathResource(RESPONSE_CONTRACT).getContentAsByteArray();
				exchange.getResponseHeaders().add("Content-Type", "application/json");
				exchange.sendResponseHeaders(200, body.length);
				exchange.getResponseBody().write(body);
			}
		});
		productServer.start();
		properties.add("order.clients.product.base-url", () -> "http://127.0.0.1:" + productServer.getAddress().getPort());
	}

	@AfterAll
	static void stopProductServer() {
		if (productServer != null) {
			productServer.stop(0);
		}
	}

	@BeforeEach
	void clearRecordedRequest() {
		RECORDED_REQUEST.set(null);
	}

	@Test
	@DisplayName("같은 상품을 같은 수량으로 다시 담으면 한 줄을 유지하고 상품 서비스는 호출하지 않는다")
	void addsStoreCartItemWithoutCallingProductService() throws Exception {
		String request = """
			{"productId":101,"quantity":2}
			""";
		String response = mockMvc.perform(post("/api/v1/order/store/cart/items").header("X-Member-Id", 1)
				.contentType(MediaType.APPLICATION_JSON).content(request))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.data.productId").value("101"))
			.andExpect(jsonPath("$.data.quantity").value(2))
			.andReturn().getResponse().getContentAsString();
		String itemId = objectMapper.readTree(response).get("data").get("cartItemId").stringValue();

		mockMvc.perform(post("/api/v1/order/store/cart/items").header("X-Member-Id", 1)
				.contentType(MediaType.APPLICATION_JSON).content(request))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.cartItemId").value(itemId))
			.andExpect(jsonPath("$.data.quantity").value(2));
		mockMvc.perform(post("/api/v1/order/store/cart/items").header("X-Member-Id", 1)
				.contentType(MediaType.APPLICATION_JSON).content("""
					{"productId":101,"quantity":3}
					"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.cartItemId").value(itemId))
			.andExpect(jsonPath("$.data.quantity").value(3));
		assertThat(RECORDED_REQUEST.get()).isNull();
	}

	@Test
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	@DisplayName("같은 구매자가 상품을 동시에 처음 담아도 같은 장바구니 항목을 반환한다")
	void firstConcurrentAddsKeepOneItem() throws Exception {
		long memberId = 700;
		CountDownLatch start = new CountDownLatch(1);
		try (var executor = Executors.newFixedThreadPool(2)) {
			var first = executor.submit(() -> addAfterStart(memberId, start));
			var second = executor.submit(() -> addAfterStart(memberId, start));
			start.countDown();
			var firstResponse = first.get(10, TimeUnit.SECONDS);
			var secondResponse = second.get(10, TimeUnit.SECONDS);
			assertThat(new int[] {firstResponse.getStatus(), secondResponse.getStatus()})
				.containsExactlyInAnyOrder(201, 200);
			JsonNode firstItem = objectMapper.readTree(firstResponse.getContentAsString()).get("data");
			JsonNode secondItem = objectMapper.readTree(secondResponse.getContentAsString()).get("data");
			assertThat(firstItem).isEqualTo(secondItem);
		} finally {
			jdbc.update("delete from order_store_cart_item where member_id = ?", memberId);
			jdbc.update("delete from order_store_cart where member_id = ?", memberId);
		}
	}

	@Test
	@DisplayName("만료 항목은 50줄 한도에 포함하지 않으며 한도에 도달하면 새 옵션을 거절한다")
	void excludesExpiredItemsFromTheCartLimit() throws Exception {
		LocalDateTime expiredAt = LocalDateTime.now().minusDays(31);
		jdbc.update("""
			insert into order_store_cart_item (member_id, product_id, option_id, quantity, create_date)
			values (1, 101, 11, 1, ?)
			""", expiredAt);
		mockMvc.perform(get("/api/v1/order/store/cart").header("X-Member-Id", 1))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.items.length()").value(0));

		for (int optionId = 100; optionId < 149; optionId++) {
			jdbc.update("""
				insert into order_store_cart_item (member_id, product_id, option_id, quantity, create_date)
				values (1, 101, ?, 1, current_timestamp)
				""", optionId);
		}
		mockMvc.perform(post("/api/v1/order/store/cart/items").header("X-Member-Id", 1)
				.contentType(MediaType.APPLICATION_JSON).content("""
					{"productId":101,"optionId":11,"quantity":1}
					"""))
			.andExpect(status().isCreated());
		mockMvc.perform(post("/api/v1/order/store/cart/items").header("X-Member-Id", 1)
				.contentType(MediaType.APPLICATION_JSON).content("""
					{"productId":101,"optionId":11,"quantity":2}
					"""))
			.andExpect(status().isOk());
		mockMvc.perform(post("/api/v1/order/store/cart/items").header("X-Member-Id", 1)
				.contentType(MediaType.APPLICATION_JSON).content("""
					{"productId":101,"optionId":12,"quantity":1}
					"""))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ORDER_STORE_CART_ITEM_LIMIT"));
		assertThat(RECORDED_REQUEST.get()).isNull();
	}

	@Test
	@DisplayName("스토어 장바구니는 구매 불가 상품을 남기고 선택할 수 없는 이유를 보여준다")
	void showsUnavailableOptionsInTheBuyersCart() throws Exception {
		jdbc.update("""
			insert into order_store_cart_item (id, member_id, product_id, option_id, quantity, create_date)
			values (501, 1, 101, 11, 2, current_timestamp), (502, 1, 102, 12, 1, current_timestamp),
				(503, 2, 101, 11, 1, current_timestamp), (504, 1, 103, 13, 1, current_timestamp),
				(505, 1, 104, null, 3, current_timestamp)
			""");

		mockMvc.perform(get("/api/v1/order/store/cart").header("X-Member-Id", 1))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.items.length()").value(4))
			.andExpect(jsonPath("$.data.items[?(@.cartItemId == '501')].sellerId").value("201"))
			.andExpect(jsonPath("$.data.items[?(@.cartItemId == '501')].quantity").value(2))
			.andExpect(jsonPath("$.data.items[?(@.cartItemId == '501')].unitPrice").value(30000))
			.andExpect(jsonPath("$.data.items[?(@.cartItemId == '501')].purchasableQuantity").value(5))
			.andExpect(jsonPath("$.data.items[?(@.cartItemId == '501')].selectable").value(true))
			.andExpect(jsonPath("$.data.items[?(@.cartItemId == '502')].productName").value("러닝 벨트"))
			.andExpect(jsonPath("$.data.items[?(@.cartItemId == '502')].purchasableQuantity").value(0))
			.andExpect(jsonPath("$.data.items[?(@.cartItemId == '502')].selectable").value(false))
			.andExpect(jsonPath("$.data.items[?(@.cartItemId == '502')].unavailableReason").value("OUT_OF_STOCK"))
			.andExpect(jsonPath("$.data.items[?(@.cartItemId == '504')].selectable").value(false))
			.andExpect(jsonPath("$.data.items[?(@.cartItemId == '504')].unavailableReason").value("NOT_FOR_SALE"))
			.andExpect(jsonPath("$.data.items[?(@.cartItemId == '505')].quantity").value(3))
			.andExpect(jsonPath("$.data.items[?(@.cartItemId == '505')].purchasableQuantity").value(2))
			.andExpect(jsonPath("$.data.items[?(@.cartItemId == '505')].selectable").value(false))
			.andExpect(jsonPath("$.data.items[?(@.cartItemId == '505')].unavailableReason")
				.value("INSUFFICIENT_STOCK"));

		RecordedRequest captured = RECORDED_REQUEST.get();
		assertThat(captured).isNotNull();
		assertThat(captured.method()).isEqualTo("POST");
		assertThat(captured.path()).isEqualTo(SEARCH_PATH);

		JsonNode actualRequest = objectMapper.readTree(captured.body());
		JsonNode expectedRequest = objectMapper.readTree(
			new ClassPathResource(REQUEST_CONTRACT).getContentAsString(StandardCharsets.UTF_8)
		);
		assertThat(actualRequest.isObject()).isTrue();
		assertThat(actualRequest.propertyNames())
			.containsExactlyInAnyOrderElementsOf(expectedRequest.propertyNames());
		assertThat(actualRequest.get("items").isArray()).isTrue();
		assertThat(actualRequest.get("items"))
			.containsExactlyInAnyOrderElementsOf(expectedRequest.get("items"));
	}

	private MockHttpServletResponse addAfterStart(long memberId, CountDownLatch start) throws Exception {
		start.await();
		return mockMvc.perform(post("/api/v1/order/store/cart/items").header("X-Member-Id", memberId)
				.contentType(MediaType.APPLICATION_JSON).content("""
					{"productId":101,"quantity":2}
					"""))
			.andReturn().getResponse();
	}

	private record RecordedRequest(String method, String path, String body) {
	}
}
