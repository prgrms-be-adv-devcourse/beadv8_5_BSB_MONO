package com.bukang.order.store.in;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class ApiV1StoreBuyNowTest {
	@Autowired
	private MockMvc mockMvc;

	@Test
	@DisplayName("바로 구매는 선택한 상품만 확인하고 기존 장바구니를 바꾸지 않는다")
	void previewsJustTheSelectedProduct() throws Exception {
		mockMvc.perform(post("/api/v1/order/store/cart/items").header("X-Member-Id", 1)
				.contentType(MediaType.APPLICATION_JSON).content("""
					{"productId":104,"quantity":1}
					"""))
			.andExpect(status().isCreated());

		mockMvc.perform(post("/api/v1/order/store/buy-now/preview").header("X-Member-Id", 1)
				.contentType(MediaType.APPLICATION_JSON).content("""
					{"productId":101,"optionId":11,"quantity":2}
					"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.productId").value("101"))
			.andExpect(jsonPath("$.data.optionId").value("11"))
			.andExpect(jsonPath("$.data.quantity").value(2))
			.andExpect(jsonPath("$.data.purchasableQuantity").value(5))
			.andExpect(jsonPath("$.data.unitPrice").value(30000))
			.andExpect(jsonPath("$.data.selectable").value(true));

		mockMvc.perform(get("/api/v1/order/store/cart").header("X-Member-Id", 1))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.items.length()").value(1))
			.andExpect(jsonPath("$.data.items[0].productId").value("104"))
			.andExpect(jsonPath("$.data.items[0].purchasableQuantity").value(2));
	}

	@Test
	@DisplayName("품절 옵션은 바로 구매 미리보기에서 선택할 수 없다")
	void showsSoldOutOptionAsUnavailable() throws Exception {
		mockMvc.perform(post("/api/v1/order/store/buy-now/preview").header("X-Member-Id", 1)
				.contentType(MediaType.APPLICATION_JSON).content("""
					{"productId":102,"optionId":12,"quantity":1}
					"""))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.productName").value("러닝 벨트"))
			.andExpect(jsonPath("$.data.selectable").value(false))
			.andExpect(jsonPath("$.data.unavailableReason").value("OUT_OF_STOCK"));
	}
}
