package com.bukang.inquiry.support;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

import com.bukang.inquiry.domain.exception.InquiryExternalServiceUnavailableException;
import com.bukang.inquiry.store.out.StoreDisputeFilePort;

/**
 * 테스트용 분쟁 증빙 파일 포트. 연결 요청과 보기 요청을 기록하고, 장애·거절 상황을 주입할 수 있다
 */
public class StubStoreDisputeFilePort implements StoreDisputeFilePort {
	private final List<LinkCall> linkCalls = new CopyOnWriteArrayList<>();
	private final List<Long> viewCalls = new CopyOnWriteArrayList<>();
	private volatile Supplier<RuntimeException> linkFailure;
	private volatile Supplier<RuntimeException> viewFailure;

	@Override
	public void linkEvidence(String refType, long disputeId, long ownerId, List<Long> fileIds) {
		if (linkFailure != null) {
			throw linkFailure.get();
		}
		linkCalls.add(new LinkCall(refType, disputeId, ownerId, List.copyOf(fileIds)));
	}

	@Override
	public String viewUrl(long fileId) {
		if (viewFailure != null) {
			throw viewFailure.get();
		}
		viewCalls.add(fileId);
		return "http://stub-file/files/" + fileId + "?X-Amz-Signature=stub-get";
	}

	public List<LinkCall> linkCalls() {
		return new ArrayList<>(linkCalls);
	}

	public List<Long> viewCalls() {
		return new ArrayList<>(viewCalls);
	}

	public void failLinkWith(Supplier<RuntimeException> failure) {
		this.linkFailure = failure;
	}

	public void failViewWith(Supplier<RuntimeException> failure) {
		this.viewFailure = failure;
	}

	public void setUnavailable(boolean unavailable) {
		Supplier<RuntimeException> failure = unavailable
			? () -> new InquiryExternalServiceUnavailableException("파일 서비스에 연결하지 못했습니다. 잠시 뒤 다시 시도해주세요.")
			: null;
		this.linkFailure = failure;
		this.viewFailure = failure;
	}

	public void clear() {
		linkCalls.clear();
		viewCalls.clear();
		linkFailure = null;
		viewFailure = null;
	}

	public record LinkCall(String refType, long disputeId, long ownerId, List<Long> fileIds) {
	}
}
