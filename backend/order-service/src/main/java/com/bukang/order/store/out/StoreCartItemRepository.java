package com.bukang.order.store.out;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.bukang.order.store.domain.StoreCartItem;

public interface StoreCartItemRepository extends JpaRepository<StoreCartItem, Long> {
	@Query("""
		select item from StoreCartItem item
		where item.memberId = :memberId and (item.createDate is null or item.createDate > :cutoff)
		order by item.id desc
		""")
	List<StoreCartItem> findActiveItems(long memberId, LocalDateTime cutoff);

	@Query("select item.id from StoreCartItem item where item.memberId = :memberId and item.createDate <= :cutoff")
	List<Long> findExpiredItemIds(long memberId, LocalDateTime cutoff);

	// 첫 담기부터 같은 구매자의 쓰기를 직렬화한다. 잠금은 담기 트랜잭션이 끝날 때 해제된다.
	@Modifying
	@Query(value = """
		insert into order_store_cart (member_id) values (:memberId)
		on duplicate key update member_id = member_id
		""", nativeQuery = true)
	void lockCartForWrite(long memberId);
}
