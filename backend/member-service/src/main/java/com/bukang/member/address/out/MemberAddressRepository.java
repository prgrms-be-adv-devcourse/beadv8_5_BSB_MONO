package com.bukang.member.address.out;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.bukang.member.address.domain.MemberAddress;

public interface MemberAddressRepository extends JpaRepository<MemberAddress, Long> {
	// 기본 배송지 먼저, 그다음 최근에 만든 순서
	List<MemberAddress> findAllByMemberIdOrderByDefaultAddressDescIdDesc(long memberId);

	Optional<MemberAddress> findByIdAndMemberId(long id, long memberId);

	long countByMemberId(long memberId);

	// 엔티티를 읽어 연락처를 복호화하지 않고 단일 DELETE로 지운다
	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("delete from MemberAddress a where a.memberId = :memberId")
	void deleteAllByMemberId(long memberId);
}
