package com.bukang.inquiry.store.out;

import java.util.List;
import java.util.stream.IntStream;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.bukang.common.global.rsdata.RsData;
import com.bukang.common.shared.file.domain.FileType;
import com.bukang.inquiry.domain.exception.InquiryExternalServiceUnavailableException;
import com.bukang.inquiry.store.domain.exception.StoreDisputeEvidenceConflictException;
import com.bukang.inquiry.store.domain.exception.StoreDisputeEvidenceForbiddenException;
import com.bukang.inquiry.store.domain.exception.StoreDisputeEvidenceInvalidException;
import com.bukang.inquiry.store.domain.exception.StoreDisputeEvidenceNotFoundException;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 파일 서비스 내부 API로 분쟁 증빙을 연결하고 보기 주소를 대리 발급한다 (CRC-102)
 * - 연결: PUT /internal/v1/file/refs/{refType}/{refId}/files (400·403·404·409는 증빙 오류, 그 밖은 503)
 * - 보기: GET /internal/v1/file/files/{fileId}/view-url (파일 없음 404만 증빙 없음, 그 밖은 503)
 */
@Slf4j
@RequiredArgsConstructor
public class HttpStoreDisputeFileAdapter implements StoreDisputeFilePort {
	static final String LINK_PATH = "/internal/v1/file/refs/{refType}/{refId}/files";
	static final String VIEW_URL_PATH = "/internal/v1/file/files/{fileId}/view-url";
	static final String UNAVAILABLE_MESSAGE = "파일 서비스에 연결하지 못했습니다. 잠시 뒤 다시 시도해주세요.";
	private static final String FILE_NOT_FOUND_PREFIX = "존재하지 않는 파일입니다.";
	private static final ParameterizedTypeReference<RsData<ViewBody>> VIEW_RESPONSE_TYPE =
		new ParameterizedTypeReference<>() {
		};

	private final RestClient restClient;

	@Override
	public void linkEvidence(String refType, long disputeId, long ownerId, List<Long> fileIds) {
		if (fileIds == null || fileIds.isEmpty()) {
			return;
		}
		List<LinkItem> items = IntStream.range(0, fileIds.size())
			.mapToObj(index -> new LinkItem(fileIds.get(index), FileType.DISPUTE_EVIDENCE, index))
			.toList();
		try {
			restClient.put()
				.uri(LINK_PATH, refType, disputeId)
				.contentType(MediaType.APPLICATION_JSON)
				.body(new LinkRequest(ownerId, items))
				.retrieve()
				.toBodilessEntity();
		} catch (HttpClientErrorException exception) {
			throw mapLinkClientError(exception, refType, disputeId);
		} catch (RestClientException exception) {
			log.error("파일 서비스에 분쟁 증빙 연결을 보내지 못했습니다. refType={}, disputeId={}", refType, disputeId, exception);
			throw new InquiryExternalServiceUnavailableException(UNAVAILABLE_MESSAGE);
		}
	}

	@Override
	public String viewUrl(long fileId) {
		RsData<ViewBody> response;
		try {
			response = restClient.get()
				.uri(VIEW_URL_PATH, fileId)
				.retrieve()
				.body(VIEW_RESPONSE_TYPE);
		} catch (HttpClientErrorException.NotFound exception) {
			FileErrorResponse body = parseError(exception);
			if (isFileNotFound(body)) {
				throw new StoreDisputeEvidenceNotFoundException();
			}
			log.error("파일 서비스가 보기 주소 요청에 파일 없음이 아닌 404로 답했습니다. 계약(경로)을 확인해야 합니다. fileId={}",
				fileId, exception);
			throw new InquiryExternalServiceUnavailableException(UNAVAILABLE_MESSAGE);
		} catch (HttpClientErrorException exception) {
			log.error("파일 서비스가 보기 주소 요청을 거절했습니다. status={}, fileId={}",
				exception.getStatusCode(), fileId, exception);
			throw new InquiryExternalServiceUnavailableException(UNAVAILABLE_MESSAGE);
		} catch (RestClientException exception) {
			log.error("파일 서비스에서 분쟁 증빙 보기 주소를 받지 못했습니다. fileId={}", fileId, exception);
			throw new InquiryExternalServiceUnavailableException(UNAVAILABLE_MESSAGE);
		}
		if (response == null || response.data() == null
			|| response.data().url() == null || response.data().url().isBlank()) {
			log.error("파일 서비스의 보기 주소 응답에 주소가 없습니다. fileId={}", fileId);
			throw new InquiryExternalServiceUnavailableException(UNAVAILABLE_MESSAGE);
		}
		return response.data().url();
	}

	private RuntimeException mapLinkClientError(HttpClientErrorException exception, String refType, long disputeId) {
		FileErrorResponse body = parseError(exception);
		int statusCode = exception.getStatusCode().value();
		boolean hasDomainBody = body != null && Integer.valueOf(statusCode).equals(body.status())
			&& body.code() == null && body.message() != null && !body.message().isBlank();
		if (hasDomainBody) {
			if (statusCode == 400) {
				return new StoreDisputeEvidenceInvalidException(body.message());
			}
			if (statusCode == 403) {
				return new StoreDisputeEvidenceForbiddenException();
			}
			if (statusCode == 404 && isFileNotFound(body)) {
				return new StoreDisputeEvidenceNotFoundException();
			}
			if (statusCode == 409) {
				return new StoreDisputeEvidenceConflictException();
			}
		}
		log.error("파일 서비스가 분쟁 증빙 연결을 예기치 않게 거절했습니다. status={}, refType={}, disputeId={}",
			exception.getStatusCode(), refType, disputeId, exception);
		return new InquiryExternalServiceUnavailableException(UNAVAILABLE_MESSAGE);
	}

	private static boolean isFileNotFound(FileErrorResponse body) {
		return body != null && Integer.valueOf(404).equals(body.status()) && body.code() == null
			&& body.message() != null && body.message().startsWith(FILE_NOT_FOUND_PREFIX);
	}

	private static FileErrorResponse parseError(HttpClientErrorException exception) {
		try {
			return exception.getResponseBodyAs(FileErrorResponse.class);
		} catch (RuntimeException parseFailure) {
			return null;
		}
	}

	record LinkRequest(long ownerId, List<LinkItem> files) {
	}

	record LinkItem(long fileId, FileType fileType, int sortNo) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record ViewBody(String url) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	record FileErrorResponse(Integer status, String code, String message) {
	}
}
