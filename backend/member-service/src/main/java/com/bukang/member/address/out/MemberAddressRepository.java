package com.bukang.member.address.out;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.bukang.member.address.domain.MemberAddress;

public interface MemberAddressRepository extends JpaRepository<MemberAddress, Long> {
	// 기본 배송지 먼저, 그다음 최근에 만든 순서
	List<MemberAddress> findAllByMemberIdOrderByDefaultAddressDescIdDesc(long memberId);

	Optional<MemberAddress> findByIdAndMemberId(long id, long memberId);

	long countByMemberId(long memberId);

	void deleteAllByMemberId(long memberId);
}
