package com.bukang.inquiry.store.out;

import java.util.HashSet;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import com.bukang.inquiry.store.domain.exception.StoreDisputeEvidenceInvalidException;

/**
 * 로컬 개발용 가짜 파일 서비스 어댑터 (inquiry.clients.file.mode=fake일 때만 켜진다)
 * 파일 서비스를 띄우지 않아도 분쟁 증빙 연결과 보기 주소 발급을 확인할 수 있다
 */
@Component
@ConditionalOnProperty(prefix = "inquiry.clients.file", name = "mode", havingValue = "fake")
public class FakeStoreDisputeFileAdapter implements StoreDisputeFilePort {
	@Override
	public void linkEvidence(String refType, long disputeId, long ownerId, List<Long> fileIds) {
		if (fileIds == null || fileIds.isEmpty()) {
			return;
		}
		if (new HashSet<>(fileIds).size() != fileIds.size()) {
			throw new StoreDisputeEvidenceInvalidException("같은 증빙 파일을 두 번 첨부할 수 없습니다.");
		}
	}

	@Override
	public String viewUrl(long fileId) {
		return "http://fake-file-service/files/" + fileId + "?X-Amz-Signature=fake-get";
	}
}
