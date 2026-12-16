package com.bukang.order.store.domain;

import java.time.LocalDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "ORDER_STORE_CART")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class StoreCart {
	public static final int MAX_ITEMS = 50;
	private static final int ITEM_LIFETIME_DAYS = 30;

	@Id
	@Column(name = "member_id")
	private long memberId;

	public static LocalDateTime expirationCutoff() {
		return LocalDateTime.now().minusDays(ITEM_LIFETIME_DAYS);
	}
}
