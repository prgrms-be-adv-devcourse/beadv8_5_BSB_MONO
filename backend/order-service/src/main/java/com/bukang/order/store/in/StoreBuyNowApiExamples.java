package com.bukang.order.store.in;

final class StoreBuyNowApiExamples {
	static final String PREVIEW_SUCCESS = """
		{
			"status": 200,
			"message": "바로 구매 상품을 조회했습니다.",
			"data": {
				"sellerId": "201", "productId": "101", "productName": "러닝 티셔츠",
				"optionId": "11", "optionName": "M", "quantity": 2, "purchasableQuantity": 5,
				"unitPrice": 30000, "selectable": true, "unavailableReason": null
			}
		}
		""";

	private StoreBuyNowApiExamples() {
	}
}
