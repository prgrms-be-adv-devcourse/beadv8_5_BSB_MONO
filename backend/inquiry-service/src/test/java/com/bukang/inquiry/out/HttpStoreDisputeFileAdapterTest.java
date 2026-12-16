package com.bukang.inquiry.out;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.bukang.inquiry.domain.exception.InquiryExternalServiceUnavailableException;
import com.bukang.inquiry.store.domain.exception.StoreDisputeEvidenceConflictException;
import com.bukang.inquiry.store.domain.exception.StoreDisputeEvidenceForbiddenException;
import com.bukang.inquiry.store.domain.exception.StoreDisputeEvidenceInvalidException;
import com.bukang.inquiry.store.domain.exception.StoreDisputeEvidenceNotFoundException;
import com.bukang.inquiry.store.out.HttpStoreDisputeFileAdapter;
import com.bukang.inquiry.store.out.StoreDisputeFilePort;

/**
 * 파일 서비스 내부 API(연결 PUT /internal/v1/file/refs/{refType}/{refId}/files,
 * 보기 주소 GET /internal/v1/file/files/{fileId}/view-url)와 계약이 맞는지 확인한다 (CRC-102)
 */
class HttpStoreDisputeFileAdapterTest {
	private static final String LINK_URL = "http://file/internal/v1/file/refs/StoreDisputeBuyer/12/files";
	private static final String VIEW_URL = "http://file/internal/v1/file/files/31/view-url";

	private MockRestServiceServer server;
	private HttpStoreDisputeFileAdapter adapter;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder().baseUrl("http://file");
		server = MockRestServiceServer.bindTo(builder).build();
		adapter = new HttpStoreDisputeFileAdapter(builder.build());
	}

	@Test
	@DisplayName("분쟁 증빙 연결은 DISPUTE_EVIDENCE 용도와 순서대로 PUT 요청을 보낸다")
	void linkEvidence() {
		server.expect(requestTo(LINK_URL))
			.andExpect(method(HttpMethod.PUT))
			.andExpect(content().contentType(MediaType.APPLICATION_JSON))
			.andExpect(jsonPath("$.ownerId").value(4))
			.andExpect(jsonPath("$.files.length()").value(2))
			.andExpect(jsonPath("$.files[0].fileId").value(31))
			.andExpect(jsonPath("$.files[0].fileType").value("DISPUTE_EVIDENCE"))
			.andExpect(jsonPath("$.files[0].sortNo").value(0))
			.andExpect(jsonPath("$.files[1].fileId").value(32))
			.andExpect(jsonPath("$.files[1].fileType").value("DISPUTE_EVIDENCE"))
			.andExpect(jsonPath("$.files[1].sortNo").value(1))
			.andRespond(withSuccess("{\"status\":200,\"message\":\"파일을 연결했습니다.\",\"data\":[]}",
				MediaType.APPLICATION_JSON));

		adapter.linkEvidence(StoreDisputeFilePort.BUYER_REF_TYPE, 12L, 4L, List.of(31L, 32L));
		server.verify();
	}

	@Test
	@DisplayName("연결할 파일이 없으면 파일 서비스를 부르지 않는다")
	void linkEmptySkipsRequest() {
		adapter.linkEvidence(StoreDisputeFilePort.BUYER_REF_TYPE, 12L, 4L, List.of());
		server.verify();
	}

	@Test
	@DisplayName("파일 연결의 400·403·404·409는 증빙 예외로 바꾸고, 경로 오류 404와 5xx는 503으로 던진다")
	void linkErrorMapping() {
		server.expect(requestTo(LINK_URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
			.body("{\"status\":400,\"message\":\"업로드할 때 정한 파일 용도(POST_IMAGE)와 다릅니다.\",\"data\":null}")
			.contentType(MediaType.APPLICATION_JSON));
		server.expect(requestTo(LINK_URL)).andRespond(withStatus(HttpStatus.FORBIDDEN)
			.body("{\"status\":403,\"message\":\"본인이 올린 파일만 처리할 수 있습니다.\",\"data\":null}")
			.contentType(MediaType.APPLICATION_JSON));
		server.expect(requestTo(LINK_URL)).andRespond(withStatus(HttpStatus.NOT_FOUND)
			.body("{\"status\":404,"
				+ "\"message\":\"존재하지 않는 파일입니다. (fileId: 31, fileType: DISPUTE_EVIDENCE, sortNo: 0)\","
				+ "\"data\":null}")
			.contentType(MediaType.APPLICATION_JSON));
		server.expect(requestTo(LINK_URL)).andRespond(withStatus(HttpStatus.CONFLICT)
			.body("{\"status\":409,\"message\":\"다른 대상에 연결된 파일입니다.\",\"data\":null}")
			.contentType(MediaType.APPLICATION_JSON));
		server.expect(requestTo(LINK_URL)).andRespond(withStatus(HttpStatus.NOT_FOUND));
		server.expect(requestTo(LINK_URL)).andRespond(withStatus(HttpStatus.NOT_FOUND)
			.body("{\"status\":404,\"message\":\"No static resource internal/v1/file/...\",\"data\":null}")
			.contentType(MediaType.APPLICATION_JSON));
		server.expect(requestTo(LINK_URL)).andRespond(withStatus(HttpStatus.BAD_REQUEST)
			.body("{\"status\":400,\"code\":\"INVALID_REQUEST\",\"message\":\"요청 값이 올바르지 않습니다.\",\"data\":null}")
			.contentType(MediaType.APPLICATION_JSON));
		server.expect(requestTo(LINK_URL)).andRespond(withStatus(HttpStatus.FORBIDDEN)
			.body("{\"status\":403,\"error\":\"Forbidden\"}")
			.contentType(MediaType.APPLICATION_JSON));
		server.expect(requestTo(LINK_URL)).andRespond(withServerError());

		assertThatThrownBy(() -> adapter.linkEvidence(StoreDisputeFilePort.BUYER_REF_TYPE, 12L, 4L, List.of(31L)))
			.isInstanceOf(StoreDisputeEvidenceInvalidException.class);
		assertThatThrownBy(() -> adapter.linkEvidence(StoreDisputeFilePort.BUYER_REF_TYPE, 12L, 4L, List.of(31L)))
			.isInstanceOf(StoreDisputeEvidenceForbiddenException.class);
		assertThatThrownBy(() -> adapter.linkEvidence(StoreDisputeFilePort.BUYER_REF_TYPE, 12L, 4L, List.of(31L)))
			.isInstanceOf(StoreDisputeEvidenceNotFoundException.class);
		assertThatThrownBy(() -> adapter.linkEvidence(StoreDisputeFilePort.BUYER_REF_TYPE, 12L, 4L, List.of(31L)))
			.isInstanceOf(StoreDisputeEvidenceConflictException.class);
		for (int i = 0; i < 5; i++) {
			assertThatThrownBy(() -> adapter.linkEvidence(StoreDisputeFilePort.BUYER_REF_TYPE, 12L, 4L, List.of(31L)))
				.isInstanceOf(InquiryExternalServiceUnavailableException.class);
		}
		server.verify();
	}

	@Test
	@DisplayName("보기 주소 발급은 data.url을 돌려준다")
	void viewUrl() {
		server.expect(requestTo(VIEW_URL))
			.andExpect(method(HttpMethod.GET))
			.andRespond(withSuccess("""
				{"status":200,"message":"파일 보기 주소를 발급했습니다.","data":{"id":31,"url":"https://s3.example/31?sig=1"}}
				""", MediaType.APPLICATION_JSON));

		assertThat(adapter.viewUrl(31L)).isEqualTo("https://s3.example/31?sig=1");
		server.verify();
	}

	@Test
	@DisplayName("보기 주소의 파일 없음 404는 증빙 없음(404), 경로 오류 404·주소 없음·5xx는 503으로 던진다")
	void viewUrlErrorMapping() {
		server.expect(requestTo(VIEW_URL)).andRespond(withStatus(HttpStatus.NOT_FOUND)
			.body("{\"status\":404,\"message\":\"존재하지 않는 파일입니다.\",\"data\":null}")
			.contentType(MediaType.APPLICATION_JSON));
		server.expect(requestTo(VIEW_URL)).andRespond(withStatus(HttpStatus.NOT_FOUND));
		server.expect(requestTo(VIEW_URL)).andRespond(withStatus(HttpStatus.NOT_FOUND)
			.body("{\"status\":404,\"message\":\"No static resource internal/v1/file/files/31/view-url\"}")
			.contentType(MediaType.APPLICATION_JSON));
		server.expect(requestTo(VIEW_URL)).andRespond(withSuccess(
			"{\"status\":200,\"message\":\"파일 보기 주소를 발급했습니다.\",\"data\":{\"id\":31,\"url\":null}}",
			MediaType.APPLICATION_JSON));
		server.expect(requestTo(VIEW_URL)).andRespond(withSuccess(
			"{\"status\":200,\"message\":\"파일 보기 주소를 발급했습니다.\",\"data\":{\"id\":31,\"url\":\"\"}}",
			MediaType.APPLICATION_JSON));
		server.expect(requestTo(VIEW_URL)).andRespond(withServerError());

		assertThatThrownBy(() -> adapter.viewUrl(31L)).isInstanceOf(StoreDisputeEvidenceNotFoundException.class);
		for (int i = 0; i < 5; i++) {
			assertThatThrownBy(() -> adapter.viewUrl(31L))
				.isInstanceOf(InquiryExternalServiceUnavailableException.class);
		}
		server.verify();
	}
}
