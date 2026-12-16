package com.bukang.member.store.app;

import org.springframework.stereotype.Component;

import com.bukang.member.domain.PayoutAccountHolderType;
import com.bukang.member.domain.exception.SellerAccountNotVerifiedException;
import com.bukang.member.domain.exception.SellerAccountVerifyTooManyRequestsException;
import com.bukang.member.domain.exception.SellerAccountVerifyUnavailableException;
import com.bukang.member.out.payoutaccount.PayoutAccountInquiry;
import com.bukang.member.out.payoutaccount.PayoutAccountVerifier;
import com.bukang.member.out.payoutaccount.PayoutAccountVerifyLimiter;
import com.bukang.member.store.domain.PayoutAccountStatus;

import lombok.RequiredArgsConstructor;

/**
 * 스토어 정산 계좌의 예금주를 은행에 묻는다 (CRC-36 M03). 대회 판매자와 달리 확인에 실패해도 신청을 막지 않고 결과만 남긴다
 * 트랜잭션 밖에서 부른다. 은행을 기다리는 동안 DB 커넥션·락을 쥐지 않게 하려는 것이다
 */
@Component
@RequiredArgsConstructor
public class StoreSellerPayoutAccountChecker {
	private final PayoutAccountVerifier verifier;
	private final PayoutAccountVerifyLimiter limiter;

	// 하루 횟수를 넘으면 429다. 은행에 닿지 못하면 횟수를 돌려준다 (대회 판매자 계좌 확인과 같은 한도)
	public PayoutAccountStatus check(long memberId, String bankCode, String accountNumber, String businessNumber,
		String businessName, String representativeName) {
		if (!limiter.tryAcquire(memberId)) {
			throw new SellerAccountVerifyTooManyRequestsException();
		}
		String holderName;
		try {
			holderName = verifier.verify(new PayoutAccountInquiry(bankCode, accountNumber,
				PayoutAccountHolderType.BUSINESS, businessNumber.replace("-", ""), businessName));
		} catch (SellerAccountVerifyUnavailableException exception) {
			limiter.release(memberId);
			return PayoutAccountStatus.LOOKUP_FAILED;
		} catch (SellerAccountNotVerifiedException exception) {
			return PayoutAccountStatus.MISMATCH;
		}
		return sameName(holderName, representativeName) || sameName(holderName, businessName)
			? PayoutAccountStatus.VERIFIED : PayoutAccountStatus.MISMATCH;
	}

	// 은행마다 예금주 이름의 띄어쓰기가 달라 공백을 빼고 비교한다
	private static boolean sameName(String holderName, String name) {
		return holderName != null && name != null
			&& holderName.replaceAll("\\s", "").equals(name.replaceAll("\\s", ""));
	}
}
