package com.bukang.order.store.in;

final class StoreCartApiExamples {
	static final String FIND_SUCCESS = """
		{
			"status": 200,
			"message": "스토어 장바구니를 조회했습니다.",
			"data": {
				"items": [{
					"cartItemId": "501", "sellerId": "201", "productId": "101", "productName": "러닝 티셔츠",
					"optionId": "11", "optionName": "M", "quantity": 2, "purchasableQuantity": 5,
					"unitPrice": 30000, "selectable": true, "unavailableReason": null
				}]
			}
		}
		""";
	static final String ITEM_CREATED = """
		{
			"status": 201,
			"message": "스토어 장바구니에 담았습니다.",
			"data": { "cartItemId": "501", "productId": "101", "optionId": "11", "quantity": 2 }
		}
		""";
	static final String ITEM_UPDATED = """
		{
			"status": 200,
			"message": "스토어 장바구니에 담았습니다.",
			"data": { "cartItemId": "501", "productId": "101", "optionId": "11", "quantity": 2 }
		}
		""";
	static final String INVALID_MEMBER_ID = """
		{ "status": 400, "code": "INVALID_REQUEST", "message": "회원 ID가 올바르지 않습니다.", "data": null }
		""";
	static final String INVALID_BODY = """
		{ "status": 400, "code": "INVALID_REQUEST", "message": "요청 본문 형식이 올바르지 않습니다.", "data": null }
		""";
	static final String LOGIN_REQUIRED = """
		{ "status": 401, "code": "LOGIN_REQUIRED", "message": "로그인이 필요합니다.", "data": null }
		""";
	static final String ITEM_LIMIT = """
		{ "status": 409, "code": "ORDER_STORE_CART_ITEM_LIMIT", \
		"message": "스토어 장바구니에는 상품·옵션을 최대 50줄 담을 수 있습니다.", "data": null }
		""";
	static final String PRODUCT_UNAVAILABLE = """
		{ "status": 503, "code": "ORDER_EXTERNAL_SERVICE_UNAVAILABLE", \
		"message": "스토어 상품 정보를 확인하지 못했습니다. 잠시 뒤 다시 시도해주세요.", "data": null }
		""";

	private StoreCartApiExamples() {
	}
}
