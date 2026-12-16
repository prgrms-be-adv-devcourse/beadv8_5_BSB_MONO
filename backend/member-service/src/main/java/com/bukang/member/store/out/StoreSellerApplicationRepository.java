package com.bukang.member.store.out;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.bukang.member.store.domain.BusinessStatus;
import com.bukang.member.store.domain.StoreSellerApplication;
import com.bukang.member.store.domain.StoreSellerApplicationStatus;

import jakarta.persistence.LockModeType;

public interface StoreSellerApplicationRepository extends JpaRepository<StoreSellerApplication, Long> {
	boolean existsByMemberIdAndStatusIn(long memberId, Collection<StoreSellerApplicationStatus> statuses);

	// 가장 최근 신청. ID가 신청 순서대로 늘어난다
	Optional<StoreSellerApplication> findFirstByMemberIdOrderByIdDesc(long memberId);

	Optional<StoreSellerApplication> findByIdAndMemberId(long id, long memberId);

	// 관리자 승인 대상: 대기 중이고 국세청이 정상이라고 답한 신청
	List<StoreSellerApplication> findAllByStatusAndBusinessStatusOrderByIdAsc(StoreSellerApplicationStatus status,
		BusinessStatus businessStatus);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from StoreSellerApplication a where a.id = :id")
	Optional<StoreSellerApplication> findByIdForUpdate(@Param("id") long id);

	// 탈퇴할 때 반려할 대기 신청. 잠가서 재조회·심사와 겹치지 않게 한다
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select a from StoreSellerApplication a where a.memberId = :memberId and a.status = :status")
	List<StoreSellerApplication> findAllByMemberIdAndStatusForUpdate(@Param("memberId") long memberId,
		@Param("status") StoreSellerApplicationStatus status);

	// 엔티티를 읽지 않고 회원 ID만 꺼낸다. 엔티티를 먼저 읽으면 뒤에서 잠가 읽어도 옛 상태가 그대로 돌아온다
	@Query("select a.memberId from StoreSellerApplication a where a.id = :id")
	Optional<Long> findMemberIdById(@Param("id") long id);
}
