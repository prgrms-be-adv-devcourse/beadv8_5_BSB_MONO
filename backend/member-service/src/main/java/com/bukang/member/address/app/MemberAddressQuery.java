package com.bukang.member.address.app;

import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bukang.member.address.domain.exception.MemberAddressNotFoundException;
import com.bukang.member.address.dto.MemberAddressDto;
import com.bukang.member.address.out.MemberAddressRepository;
import com.bukang.member.domain.exception.MemberNotFoundException;
import com.bukang.member.out.MemberRepository;

import lombok.RequiredArgsConstructor;

// 배송지 조회: 내 목록, 주문 서비스용 내부 조회 (CRC-38 M05)
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class MemberAddressQuery {
	private final MemberAddressRepository addressRepository;
	private final MemberRepository memberRepository;

	public List<MemberAddressDto> findMine(long memberId) {
		memberRepository.findActiveById(memberId).orElseThrow(MemberNotFoundException::new);
		return addressRepository.findAllByMemberIdOrderByDefaultAddressDescIdDesc(memberId).stream()
			.map(MemberAddressDto::from)
			.toList();
	}

	// 주문이 구매자 ID와 배송지 ID로 부른다. 그 회원의 배송지가 아니면 404
	public MemberAddressDto findOwned(long memberId, long addressId) {
		return addressRepository.findByIdAndMemberId(addressId, memberId)
			.map(MemberAddressDto::from)
			.orElseThrow(MemberAddressNotFoundException::new);
	}
}
