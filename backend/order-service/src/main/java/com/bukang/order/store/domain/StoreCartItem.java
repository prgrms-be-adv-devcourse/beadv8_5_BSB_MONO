package com.bukang.order.store.domain;

import com.bukang.common.global.jpa.entity.BaseIdAndTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "ORDER_STORE_CART_ITEM", indexes = {
	@Index(name = "idx_store_cart_item_member", columnList = "member_id, id")
})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StoreCartItem extends BaseIdAndTime {
	@Column(name = "member_id", nullable = false)
	private long memberId;

	@Column(name = "product_id", nullable = false)
	private long productId;

	@Column(name = "option_id")
	private Long optionId;

	@Column(name = "quantity", nullable = false)
	private int quantity;

	public StoreCartItem(long memberId, long productId, Long optionId, int quantity) {
		this.memberId = memberId;
		this.productId = productId;
		this.optionId = optionId;
		this.quantity = quantity;
	}

	public void changeQuantity(int quantity) {
		this.quantity = quantity;
	}
}
