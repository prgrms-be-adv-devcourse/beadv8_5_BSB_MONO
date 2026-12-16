package com.bukang.inquiry.store.in;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.apache.kafka.clients.producer.ProducerRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import com.bukang.inquiry.domain.Inquiry;
import com.bukang.inquiry.support.InquiryTestBase;
import com.bukang.inquiry.support.StubStoreProductSellerPort;
import com.jayway.jsonpath.JsonPath;

// 스토어 상품 비공개 문의 (CRC-42 M09). 상품 300은 판매자 10(SELLER)의 상품이다. 회원 1(ME)은 구매 이력이 없다
class ApiV1StoreProductInquiryTest extends InquiryTestBase {
	private static final long PRODUCT = 300L;
	private static final String CREATE_URL = BASE + "/store/products/" + PRODUCT + "/inquiries";

	@Autowired
	private StubStoreProductSellerPort productSellerPort;

	@BeforeEach
	void setUpProducts() {
		productSellerPort.clear();
		productSellerPort.product(PRODUCT, SELLER);
	}

	@Test
	@DisplayName("구매 이력이 없어도 상품 문의를 남기고, 그 상품 판매자에게 알린다")
	void createWithoutPurchase() throws Exception {
		create(ME)
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.message").value("문의를 남겼습니다."))
			.andExpect(jsonPath("$.data.type").value("STORE_PRODUCT"))
			.andExpect(jsonPath("$.data.assignee").value("SELLER"))
			.andExpect(jsonPath("$.data.productId").value(PRODUCT))
			.andExpect(jsonPath("$.data.raceId").isEmpty())
			.andExpect(jsonPath("$.data.orderId").isEmpty());

		Inquiry saved = inquiryRepository.findAll().getFirst();
		assertThat(saved.getSellerMemberId()).isEqualTo(SELLER);
		verify(kafkaTemplate, timeout(3000).times(1)).send(any(ProducerRecord.class));
	}

	@Test
	@DisplayName("본문은 문의자·그 상품 판매자·관리자만 보고, 다른 회원·다른 판매자에게는 404다")
	void bodyIsPrivate() throws Exception {
		long inquiryId = idOf(create(ME));

		getAs(BASE + "/inquiries/" + inquiryId, ME).andExpect(status().isOk());
		getAs(BASE + "/seller/inquiries/" + inquiryId, SELLER).andExpect(status().isOk());
		getAs(BASE + "/admin/inquiries/" + inquiryId, ADMIN).andExpect(status().isOk());
		getAs(BASE + "/inquiries/" + inquiryId, OTHER)
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("INQUIRY_NOT_FOUND"));
		getAs(BASE + "/seller/inquiries/" + inquiryId, OTHER_SELLER).andExpect(status().isNotFound());
		postAs(BASE + "/seller/inquiries/" + inquiryId + "/answer", OTHER_SELLER, answerJson("가로채기"))
			.andExpect(status().isNotFound());
	}

	@Test
	@DisplayName("답변 전에는 수정·삭제할 수 있고, 판매자가 답한 뒤에는 수정·삭제가 409다")
	void editDeleteOnlyBeforeAnswer() throws Exception {
		long editable = idOf(create(ME));
		patchAs(BASE + "/inquiries/" + editable, ME, editJson("새 제목", "새 본문"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.title").value("새 제목"));
		deleteAs(BASE + "/inquiries/" + editable, ME).andExpect(status().isOk());
		// 지운 문의는 어느 화면에도 보이지 않지만 행은 남는다 (3년 보관)
		assertThat(inquiryRepository.findById(editable)).get().satisfies(inquiry ->
			assertThat(inquiry.getDeletedAt()).isNotNull());

		long answered = idOf(create(ME));
		postAs(BASE + "/seller/inquiries/" + answered + "/answer", SELLER, answerJson("정사이즈입니다."))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.data.status").value("ANSWERED"));
		patchAs(BASE + "/inquiries/" + answered, ME, editJson("다시", "다시"))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("INQUIRY_ALREADY_ANSWERED"));
		deleteAs(BASE + "/inquiries/" + answered, ME).andExpect(status().isConflict());
	}

	@Test
	@DisplayName("없는 상품은 404, 상품 ID가 0이면 400, 상품 서비스 장애는 503이고 저장하지 않는다")
	void productGuards() throws Exception {
		postAs(BASE + "/store/products/9999/inquiries", ME, json())
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("INQUIRY_STORE_PRODUCT_NOT_FOUND"));
		postAs(BASE + "/store/products/0/inquiries", ME, json())
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_REQUEST"));
		productSellerPort.setUnavailable(true);
		create(ME).andExpect(status().isServiceUnavailable());
		assertThat(inquiryRepository.count()).isZero();
	}

	@Test
	@DisplayName("기존 문의 남기기로는 스토어 상품 문의를 만들 수 없다(400)")
	void oldCreateRejectsStoreProduct() throws Exception {
		postAs(BASE + "/inquiries", ME, createJson(RACE, "STORE_PRODUCT", "제목", "본문"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value("스토어 상품 문의는 상품 문의로 보내주세요."));
		assertThat(inquiryRepository.count()).isZero();
	}

	private ResultActions create(long memberId) throws Exception {
		return postAs(CREATE_URL, memberId, json());
	}

	private static String json() {
		return """
			{"title": "사이즈가 정사이즈인가요", "body": "평소 270을 신는데 어떤 사이즈를 고르면 될까요?"}""";
	}

	private static long idOf(ResultActions actions) throws Exception {
		String body = actions.andReturn().getResponse().getContentAsString();
		return ((Number)JsonPath.read(body, "$.data.id")).longValue();
	}
}
