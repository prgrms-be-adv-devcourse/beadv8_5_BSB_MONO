package com.bukang.order.store.domain;

public record StorePurchaseAvailability(int purchasableQuantity, UnavailableReason unavailableReason) {
	public static StorePurchaseAvailability evaluate(StoreProductSaleStatus saleStatus, int available, int requested) {
		return switch (saleStatus) {
			case SUSPENDED, ENDED, SCHEDULED -> new StorePurchaseAvailability(0, UnavailableReason.NOT_FOR_SALE);
			case OUT_OF_STOCK -> new StorePurchaseAvailability(0, UnavailableReason.OUT_OF_STOCK);
			case ON_SALE -> {
				if (available == 0) {
					yield new StorePurchaseAvailability(0, UnavailableReason.OUT_OF_STOCK);
				}
				UnavailableReason reason = available < requested ? UnavailableReason.INSUFFICIENT_STOCK : null;
				yield new StorePurchaseAvailability(available, reason);
			}
		};
	}

	public boolean selectable() {
		return unavailableReason == null;
	}

	public enum UnavailableReason {
		OUT_OF_STOCK, NOT_FOR_SALE, INSUFFICIENT_STOCK
	}
}
