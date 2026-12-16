package com.bukang.order.store.app;

import org.springframework.stereotype.Service;

import com.bukang.order.store.dto.StoreBuyNowPreviewDto;
import com.bukang.order.store.dto.StoreBuyNowRequestDto;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class StoreBuyNowFacade {
	private final StoreBuyNowPreviewUseCase previewUseCase;

	public StoreBuyNowPreviewDto preview(StoreBuyNowRequestDto request) {
		return previewUseCase.preview(request.productId(), request.optionId(), request.quantity());
	}
}
