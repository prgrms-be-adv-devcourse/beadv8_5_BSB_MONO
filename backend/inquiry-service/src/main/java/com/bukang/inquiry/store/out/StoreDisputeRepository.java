package com.bukang.inquiry.store.out;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.bukang.inquiry.store.domain.StoreDispute;
import com.bukang.inquiry.store.domain.StoreDisputeStatus;

import jakarta.persistence.LockModeType;

public interface StoreDisputeRepository extends JpaRepository<StoreDispute, Long> {
	// 판매자 소명과 관리자 판단이 겹치지 않게 잠그고 읽는다
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select d from StoreDispute d where d.id = :id")
	Optional<StoreDispute> findByIdForUpdate(@Param("id") long id);

	List<StoreDispute> findAllByBuyerMemberIdOrderByIdDesc(long buyerMemberId);

	List<StoreDispute> findAllBySellerMemberIdOrderByIdDesc(long sellerMemberId);

	List<StoreDispute> findAllByOrderByIdDesc();

	List<StoreDispute> findAllByStatusOrderByIdDesc(StoreDisputeStatus status);
}
