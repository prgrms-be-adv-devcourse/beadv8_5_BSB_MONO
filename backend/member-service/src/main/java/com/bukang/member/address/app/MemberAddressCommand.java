package com.bukang.member.address.app;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.bukang.member.address.domain.MemberAddress;
import com.bukang.member.address.domain.exception.MemberAddressLimitExceededException;
import com.bukang.member.address.domain.exception.MemberAddressNotFoundException;
import com.bukang.member.address.dto.MemberAddressDto;
import com.bukang.member.address.dto.MemberAddressRequestDto;
import com.bukang.member.address.out.MemberAddressRepository;
import com.bukang.member.app.ClockTimes;
import com.bukang.member.out.MemberRepository;

import lombok.RequiredArgsConstructor;

/**
 * 배송지 등록·수정·삭제·기본 지정 (CRC-38 M05)
 * 바꾸는 요청은 모두 회원 행을 먼저 잠가 같은 회원의 요청을 차례로 처리한다.
 * 그래서 동시에 들어와도 11번째가 저장되거나 기본 배송지가 둘이 되지 않는다. 탈퇴한 회원이면 404다
 */
@Service
@Transactional
@RequiredArgsConstructor
public class MemberAddressCommand {
	private final Clock clock;
	private final MemberRepository memberRepository;
	private final MemberAddressRepository addressRepository;

	public MemberAddressDto create(long memberId, MemberAddressRequestDto request) {
		memberRepository.getActiveForUpdate(memberId);
		long count = addressRepository.countByMemberId(memberId);
		if (count >= MemberAddress.MAX_PER_MEMBER) {
			throw new MemberAddressLimitExceededException();
		}
		LocalDateTime now = ClockTimes.now(clock);
		MemberAddress address = addressRepository.save(new MemberAddress(memberId, request.toFields(), now));
		// 첫 배송지는 늘 기본 배송지다
		if (count == 0 || request.isDefaultAddress()) {
			changeDefault(memberId, address, now);
		}
		return MemberAddressDto.from(address);
	}

	public MemberAddressDto modify(long memberId, long addressId, MemberAddressRequestDto request) {
		memberRepository.getActiveForUpdate(memberId);
		MemberAddress address = getOwned(memberId, addressId);
		address.modify(request.toFields(), ClockTimes.now(clock));
		return MemberAddressDto.from(address);
	}

	public MemberAddressDto makeDefault(long memberId, long addressId) {
		memberRepository.getActiveForUpdate(memberId);
		MemberAddress address = getOwned(memberId, addressId);
		changeDefault(memberId, address, ClockTimes.now(clock));
		return MemberAddressDto.from(address);
	}

	// 기본 배송지를 지우면 남은 것 중 가장 최근에 만든 배송지를 기본으로 정한다 (명세 a-II, 추천값(미확정))
	public void delete(long memberId, long addressId) {
		memberRepository.getActiveForUpdate(memberId);
		MemberAddress address = getOwned(memberId, addressId);
		addressRepository.delete(address);
		if (address.isDefaultAddress()) {
			addressRepository.findAllByMemberIdOrderByDefaultAddressDescIdDesc(memberId).stream()
				.filter(other -> other.getId() != addressId)
				.findFirst()
				.ifPresent(next -> next.markDefault(true, ClockTimes.now(clock)));
		}
	}

	private void changeDefault(long memberId, MemberAddress target, LocalDateTime now) {
		List<MemberAddress> addresses = addressRepository.findAllByMemberIdOrderByDefaultAddressDescIdDesc(memberId);
		for (MemberAddress other : addresses) {
			if (other.isDefaultAddress() && other.getId() != target.getId()) {
				other.markDefault(false, now);
			}
		}
		target.markDefault(true, now);
	}

	private MemberAddress getOwned(long memberId, long addressId) {
		return addressRepository.findByIdAndMemberId(addressId, memberId)
			.orElseThrow(MemberAddressNotFoundException::new);
	}
}
