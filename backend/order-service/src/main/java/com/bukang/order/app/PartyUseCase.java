package com.bukang.order.app;

import static com.bukang.order.app.ParticipationApplyUseCase.checkAge;
import static com.bukang.order.app.ParticipationApplyUseCase.checkNotCanceled;
import static com.bukang.order.app.ParticipationApplyUseCase.checkShippingAddress;
import static com.bukang.order.app.ParticipationApplyUseCase.checkTshirtSize;
import static com.bukang.order.app.ParticipationApplyUseCase.isActiveParticipationConflict;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.bukang.common.global.eventpublisher.EventPublisher;
import com.bukang.common.shared.notification.NotificationKind;
import com.bukang.common.shared.notification.event.NotificationRequestedEvent;
import com.bukang.order.domain.ParticipantInfo;
import com.bukang.order.domain.Participation;
import com.bukang.order.domain.ParticipationStatus;
import com.bukang.order.domain.ParticipationType;
import com.bukang.order.domain.Party;
import com.bukang.order.domain.PartyMember;
import com.bukang.order.domain.PartyStatus;
import com.bukang.order.domain.exception.ApplicationPeriodException;
import com.bukang.order.domain.exception.CrewNotFoundException;
import com.bukang.order.domain.exception.CrewPartyRestrictedException;
import com.bukang.order.domain.exception.DuplicateParticipationException;
import com.bukang.order.domain.exception.ExternalServiceUnavailableException;
import com.bukang.order.domain.exception.IndividualParticipationExistsException;
import com.bukang.order.domain.exception.PartyAccessDeniedException;
import com.bukang.order.domain.exception.PartyConflictException;
import com.bukang.order.domain.exception.PartyNotFoundException;
import com.bukang.order.domain.exception.RaceCourseNotFoundException;
import com.bukang.order.out.ParticipationRepository;
import com.bukang.order.out.PartyMemberRepository;
import com.bukang.order.out.PartyRepository;
import com.bukang.order.out.PartyRepository.JoinTarget;
import com.bukang.order.out.crew.CrewPort;
import com.bukang.order.out.crew.CrewPort.CrewMembership;
import com.bukang.order.out.member.MemberNicknamesPort;
import com.bukang.order.out.race.RaceCourseInfo;
import com.bukang.order.out.race.RaceCourseInfo.CrewSale;
import com.bukang.order.out.race.RaceCoursePort;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 파티 만들기·참가 링크·합류·나가기 (BUK-36, 정책 3장 「파티 만들기와 합류」, 11/02·11/03 결정)
 * 합류를 확정하면 그 사람의 파티원 신청서(결제 전)를 만든다. "한 대회 한 신청" 유니크가 개인 신청·다른 파티 합류를 막는다
 * 파티원을 바꾸는 요청은 파티 줄을 먼저 잠근다 (잠금 순서: 파티 → 참가 신청)
 * 파티를 만드는 기간은 제한하지 않는다. 대회가 취소됐거나 접수가 마감됐으면 막는다
 * 만들기·합류는 바깥 트랜잭션 없이 부른다. 상품·회원 HTTP는 트랜잭션 밖에서 먼저 하고, 짧은 트랜잭션에서 잠그고 저장만 한다
 * (BUK-248). 트랜잭션 안에서 부르면 응답을 기다리는 동안 DB 연결을 쥐어 연결 풀이 바닥난다 (#480 결제와 같은 문제)
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PartyUseCase {
	// PartyMember의 @UniqueConstraint 이름과 같아야 한다
	private static final String PARTY_MEMBER_CONSTRAINT = "uk_party_member";

	// 내 파티 상태에서 보는 상태. 종료(와 앞으로 생길 끝난 상태)는 빼고, 이미 신청한 파티도 알려 주려고 결제 중·끝을 넣는다
	// BUK-38에서 파티 상태가 새로 생기면 여기에 넣을지 같이 본다 (안 넣으면 그 파티는 「파티 없음」으로 보임)
	private static final EnumSet<PartyStatus> LIVE_STATUSES =
		EnumSet.of(PartyStatus.RECRUITING, PartyStatus.PAYING, PartyStatus.PAID);
	// 정책 최소 인원 (11/05 P3). 최대는 판매자 값만 쓰고 없으면 제한 없음 (11/09 결정)
	// shortcut: 내 파티 상태 응답(PartyFacade)은 아직 종목을 읽지 않아 판매자 최소·최대를 모른다. 최소는 정책값, 최대는 null로 준다
	public static final int MIN_PARTY_SIZE = 4;
	private static final DateTimeFormatter LINK_EXPIRES_FORMAT = DateTimeFormatter.ofPattern("M월 d일 HH:mm");

	private final PartyRepository partyRepository;
	private final PartyMemberRepository partyMemberRepository;
	private final ParticipationRepository participationRepository;
	private final RaceCoursePort raceCoursePort;
	private final CrewPort crewPort;
	private final MemberNicknamesPort memberNicknamesPort;
	private final EventPublisher eventPublisher;
	private final TransactionTemplate transactionTemplate;

	/**
	 * @param invitedMemberIds 초대 알림을 보낸 크루원 (고른 사람 중 걸러진 사람은 빠진다)
	 */
	public record Created(Party party, Participation participation, List<Long> invitedMemberIds) {
	}

	// 파티장도 참가자다. 만들 때 고른 종목이 파티 종목이 되고, 파티장 참가자 정보로 자기 신청서를 가진다
	// 고른 크루원에게는 참가 링크를 담은 초대 알림을 보낸다 (BUK-182, 11/05 결정 「고르기 + 링크」)
	// 같은 요청이 다시 오면 「한 대회 한 신청」(409)으로 롤백돼 알림도 다시 나가지 않는다
	public Created create(long memberId, long crewId, long raceCourseId, ParticipantInfo participant,
		Collection<Long> invitedMemberIds, LocalDateTime now) {
		RaceCourseInfo course = findOpenCourse(raceCourseId, now);
		LocalDateTime crewJoinedAt = checkCrewMember(crewId, memberId);
		// 결제율 미달 크루는 파티를 새로 만들 수 없다. 합류·파티 신청은 막지 않는다 (BUK-190)
		crewPort.findPartyRestrictionEnd(crewId).ifPresent(endAt -> {
			throw new CrewPartyRestrictedException(endAt);
		});
		ParticipantInfo checked = checkParticipant(course, participant);
		// 초대할 사람을 묻기(최대 50번) 전에 이미 신청한 사람을 거른다
		transactionTemplate.executeWithoutResult(status -> checkNoLiveParticipation(course.raceId(), memberId, null));
		List<Long> invitees = findInvitees(crewId, memberId, course.crewSale(), invitedMemberIds);
		return transactionTemplate.execute(status -> {
			// 초대할 사람을 묻는 사이 같은 대회에 신청했을 수 있어 다시 본다 (같은 오류를 주려고. 유니크 제약도 막는다)
			checkNoLiveParticipation(course.raceId(), memberId, null);
			Party party = partyRepository.save(
				Party.create(crewId, memberId, course.raceId(), course.raceCourseId(), now));
			partyMemberRepository.save(PartyMember.join(party.getId(), memberId, crewId, crewJoinedAt, now));
			Participation participation = saveParticipation(party, memberId, course, checked, now);
			// 커밋된 뒤에만 나간다. 잃어도 되는 메시지라 아웃박스 없이 보낸다 (11/04 결정)
			invitees.forEach(invitee -> eventPublisher.publish(inviteNotice(invitee, party, course)));
			return new Created(party, participation, invitees);
		});
	}

	public Party regenerateJoinLink(long partyId, long memberId, LocalDateTime now) {
		Party party = lockParty(partyId);
		// 파티원이 아니면 파티장만(403) 대신 없는 파티(404)로 답해 남의 파티가 있는지 알리지 않는다 (CRU-91)
		if (!party.isLeader(memberId) && !isActiveMember(partyId, memberId)) {
			throw new PartyNotFoundException("존재하지 않는 파티입니다.");
		}
		party.regenerateJoinToken(memberId, now);
		return party;
	}

	// 종목은 고르지 않는다. 파티 종목으로 신청서를 만들고 나이·티셔츠 확인도 그 종목 기준이다 (11/05)
	public Participation join(String joinToken, long memberId, ParticipantInfo participant, LocalDateTime now) {
		// 상품·회원 서비스를 부르는 확인은 트랜잭션 밖에서 한다. 잠근 채 기다리면 같은 파티의 다른 요청과 DB 연결이 묶인다
		// 종목·크루는 파티를 만든 뒤 바뀌지 않으므로 잠그지 않고 읽어도 된다. 엔티티가 아니라 값만 읽는다
		// (엔티티를 먼저 읽으면 아래 잠금 조회가 같은 엔티티를 돌려줘 기다리는 사이 바뀐 토큰·상태를 못 본다)
		JoinTarget target = transactionTemplate.execute(status -> partyRepository.findJoinTarget(joinToken))
			.orElseThrow(PartyUseCase::joinLinkNotFound);
		long partyId = target.partyId();
		RaceCourseInfo course = findOpenCourse(target.raceCourseId(), now);
		LocalDateTime crewJoinedAt = checkCrewMember(target.crewId(), memberId);
		String nickname = findNickname(memberId);
		return readCommitted().execute(status -> {
			Party party = lockParty(partyId);
			// 확인하는 사이 파티장이 링크를 다시 만들었으면 옛 링크다
			if (!party.getJoinToken().equals(joinToken)) {
				throw joinLinkNotFound();
			}
			party.checkMembersChangeable();
			party.checkJoinLinkAlive(now);
			ParticipantInfo checked = checkParticipant(course, participant);
			Optional<PartyMember> row = partyMemberRepository.findByPartyIdAndMemberId(partyId, memberId);
			if (row.filter(PartyMember::isActive).isPresent()) {
				throw PartyConflictException.alreadyJoined(partyId);
			}
			checkNotFull(party, course);
			checkNoLiveParticipation(party.getRaceId(), memberId, partyId);
			row.ifPresentOrElse(left -> left.rejoin(crewJoinedAt, now),
				() -> saveMember(partyId, memberId, party.getCrewId(), crewJoinedAt, now));
			Participation participation = saveParticipation(party, memberId, course, checked, now);
			// 받는 사람은 파티장만이다 (CRU-171 추천값, 정책에 규정 없음). 롤백되면 나가지 않는다
			eventPublisher.publish(NotificationRequestedEvent.of(party.getLeaderMemberId(),
				NotificationKind.PARTY_JOINED, "파티원이 합류했어요", nickname + "님이 파티에 합류했어요.", "/parties/" + partyId));
			return participation;
		});
	}

	// 신청 전에만 나갈 수 있다. 신청서는 끝난 상태가 되어 그 대회에 다시 신청할 수 있다
	// 파티장이 나가면 가장 먼저 합류한 파티원에게 넘기고, 남은 사람이 없으면 파티를 끝낸다
	public Participation leave(long partyId, long memberId, LocalDateTime now) {
		Party party = lockParty(partyId);
		// 파티원인지 먼저 본다. 모집이 끝난 거절(409)은 파티 상태를 알려 주므로 파티원이 아닌 사람에게 주지 않는다
		PartyMember member = partyMemberRepository.findByPartyIdAndMemberId(partyId, memberId)
			.filter(PartyMember::isActive)
			.orElseThrow(() -> new PartyNotFoundException("존재하지 않는 파티입니다."));
		party.checkMembersChangeable();
		return removeMember(party, member, now);
	}

	// 크루를 나간 사람을 이 파티에서 뺀다 (BUK-77, 크루 떠남 메시지). 나가기와 같은 일을 하되 거절하지 않고 건너뛴다
	// 이미 빠졌거나, 파티원 줄의 크루 가입 시각이 메시지의 가입 시각보다 늦으면(다시 가입한 뒤 합류) 그대로 둔다
	// 결제 진행 중 파티는 바꾸지 않고 경고만 남긴다. 크루 나가기 전 확인(BUK-78)을 회원 서비스가 붙이면 올 일이 없지만,
	// 그전이나 내보내기·회원 탈퇴로는 올 수 있다. 남은 사람은 결제 기한이 지나면 미결제로 풀린다
	// 파티를 잠근 뒤 처음 읽으므로 기다리는 사이 커밋된 합류·나가기를 본다. 파티마다 트랜잭션을 따로 열어 부른다
	public boolean removeCrewLeaver(long partyId, long memberId, LocalDateTime leftCrewJoinedAt, LocalDateTime now) {
		Party party = lockParty(partyId);
		Optional<PartyMember> member = partyMemberRepository.findByPartyIdAndMemberId(partyId, memberId)
			.filter(PartyMember::isActive)
			.filter(row -> !row.getCrewJoinedAt().isAfter(leftCrewJoinedAt));
		if (member.isEmpty()) {
			return false;
		}
		if (party.getStatus() != PartyStatus.RECRUITING) {
			log.warn("크루를 나간 사람이 모집 중이 아닌 파티에 있어 그대로 둡니다. partyId={}, memberId={}, status={}",
				partyId, memberId, party.getStatus());
			return false;
		}
		// 파티장이 상품에 크루 자리를 요청해 결과를 모르는 중이면 파티원을 바꾸지 않는다 (자리 목록이 어긋남, #364)
		// 예외(409)로 끝내 Kafka 재시도(10초·30초·90초)로 미룬다. 그때까지 표시가 남으면 DLT로 가고 운영자가 다시 보낸다
		party.checkMembersChangeable();
		removeMember(party, member.get(), now);
		return true;
	}

	// 결제 기간이 끝나 신청서가 미결제로 풀린 사람을 파티에서 뺀다 (BUK-163, 11/11 결정). 파티를 잠근 채 부른다
	// 신청서는 부르는 쪽(PartyPaymentDeadlineUseCase, 주문 만료)이 이미 끝냈다. 이미 빠진 사람은 건너뛴다
	// 파티장이 빠지면 나가기처럼 남은 사람 중 가장 먼저 합류한 사람에게 넘긴다 (추천값). 남은 사람이 없으면 마감이 파티를 끝낸다
	public void removeUnpaid(Party party, Collection<Long> memberIds, LocalDateTime now) {
		List<PartyMember> unpaid = partyMemberRepository.findActiveByPartyIdForUpdate(party.getId()).stream()
			.filter(member -> memberIds.contains(member.getMemberId()))
			.toList();
		unpaid.forEach(member -> member.leave(now));
		if (unpaid.stream().anyMatch(member -> party.isLeader(member.getMemberId()))) {
			partyMemberRepository.findFirstByPartyIdAndLeftAtIsNullAndMemberIdNotOrderByJoinedAtAscIdAsc(
					party.getId(), party.getLeaderMemberId())
				.ifPresent(next -> party.handOverLeader(next.getMemberId()));
		}
	}

	// 신청서를 끝내고 파티원 줄에 나간 시각을 남긴다. 파티장이면 가장 먼저 합류한 파티원에게 넘기고, 남은 사람이 없으면 파티를 끝낸다
	private Participation removeMember(Party party, PartyMember member, LocalDateTime now) {
		long partyId = party.getId();
		long memberId = member.getMemberId();
		Participation participation = participationRepository.findActiveIdByPartyIdAndMemberId(partyId, memberId)
			.flatMap(participationRepository::findByIdForUpdate)
			.orElseThrow(() -> new IllegalStateException("파티원의 신청서가 없습니다. partyId=%d, memberId=%d"
				.formatted(partyId, memberId)));
		participation.cancelBeforePayment(now);
		member.leave(now);
		if (party.isLeader(memberId)) {
			partyMemberRepository.findFirstByPartyIdAndLeftAtIsNullAndMemberIdNotOrderByJoinedAtAscIdAsc(
					partyId, memberId)
				.ifPresentOrElse(next -> party.handOverLeader(next.getMemberId()), () -> party.close(now));
		}
		return participation;
	}

	// 판매자가 정한 최대 인원(crewMaxCount)이 찼으면 막는다. 동시에 들어온 합류도 세도록 파티원을 잠가 읽는다
	// shortcut: 상품 종목 조회가 아직 파티 예매 칸을 주지 않으면(crewSale null) 막지 않는다. 신청 때 다시 확인한다
	private void checkNotFull(Party party, RaceCourseInfo course) {
		if (course.crewSale() == null) {
			return;
		}
		// 판매자가 최대 인원을 비웠으면 제한 없이 받는다 (11/09 결정)
		Integer maxCount = course.crewSale().maxCount();
		if (maxCount == null) {
			return;
		}
		if (partyMemberRepository.findActiveByPartyIdForUpdate(party.getId()).size() >= maxCount) {
			throw PartyConflictException.full(party.getId(), maxCount);
		}
	}

	// raceOpen: 대회가 취소되지 않았고 접수 마감 전인지. 파티장·모집 중일 때만 상품에 묻고, 그 밖에는 쓰지 않아 true로 둔다
	public record MyRaceParty(Party party, int memberCount, int paidCount, boolean myPaid, Long participationId,
		boolean raceOpen) {
	}

	// 대회 상세 화면이 [파티로 신청] 버튼을 그릴 때 묻는다. 파티 대기열은 파티장 회원 ID로만 줄을 세우므로 파티장인지는 주문이 답한다 (BUK-91)
	// 이 대회에서 내가 지금 들어가 있는(나가지 않은) 종료 안 된 파티를 찾는다. 파티장도 파티원 줄이 있다. 읽기만 해서 잠그지 않는다
	// 안내용이다. 확인과 신청 사이에 파티장·인원이 바뀔 수 있으니, 파티 신청(BUK-37)은 파티 줄을 잠근 뒤 다시 확인해야 한다
	public Optional<MyRaceParty> findMyRaceParty(long raceId, long memberId, LocalDateTime now) {
		return partyRepository.findJoinedByRaceIdAndMemberId(raceId, memberId, LIVE_STATUSES).stream()
			.findFirst()
			.map(party -> new MyRaceParty(party,
				(int)partyMemberRepository.countByPartyIdAndLeftAtIsNull(party.getId()),
				(int)participationRepository.countByPartyIdAndStatus(party.getId(), ParticipationStatus.CONFIRMED),
				participationRepository.existsByPartyIdAndMemberIdAndStatus(party.getId(), memberId,
					ParticipationStatus.CONFIRMED),
				participationRepository.findActiveIdByPartyIdAndMemberId(party.getId(), memberId).orElse(null),
				!canApplyNow(party, memberId) || isRaceOpen(party.getRaceCourseId(), now)));
	}

	private static boolean canApplyNow(Party party, long memberId) {
		return party.isLeader(memberId) && party.getStatus() == PartyStatus.RECRUITING;
	}

	// shortcut: 크루 예매 기간·판매자 최소·최대 인원·대기열 입장·파티원 7일 가입은 아직 보지 않는다 (#337이 들여옴, pending 56)
	private boolean isRaceOpen(long raceCourseId, LocalDateTime now) {
		return raceCoursePort.findCourse(raceCourseId).filter(course -> course.isBeforeClose(now)).isPresent();
	}

	// 합류는 파티 줄 잠금으로 한 줄로 세우므로 갭 잠금이 필요 없다 (CRU-74)
	// REPEATABLE READ면 파티원 잠금 조회가 이웃 파티와 맞닿은 색인 틈까지 잠가, 이웃 파티 두 곳에 동시에 합류하면
	// 서로 상대가 잠근 틈에 파티원 줄을 넣으려다 교착이 난다. READ COMMITTED는 찾은 줄만 잠근다
	private TransactionTemplate readCommitted() {
		TransactionTemplate template = new TransactionTemplate(transactionTemplate.getTransactionManager());
		template.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
		return template;
	}

	private static PartyNotFoundException joinLinkNotFound() {
		return new PartyNotFoundException("참가 링크를 찾을 수 없습니다. 파티장에게 새 링크를 받아주세요.");
	}

	private boolean isActiveMember(long partyId, long memberId) {
		return partyMemberRepository.findByPartyIdAndMemberId(partyId, memberId)
			.filter(PartyMember::isActive).isPresent();
	}

	private Party lockParty(long partyId) {
		return partyRepository.findByIdForUpdate(partyId)
			.orElseThrow(() -> new PartyNotFoundException("존재하지 않는 파티입니다."));
	}

	private RaceCourseInfo findOpenCourse(long raceCourseId, LocalDateTime now) {
		RaceCourseInfo course = raceCoursePort.findCourse(raceCourseId)
			.orElseThrow(() -> new RaceCourseNotFoundException("존재하지 않는 종목입니다."));
		checkNotCanceled(course);
		if (!course.isBeforeClose(now)) {
			throw new ApplicationPeriodException("접수가 마감된 대회입니다.");
		}
		return course;
	}

	// 크루 가입 시각을 돌려준다. 파티원 줄에 남겨 크루 탈퇴 이벤트와 비교한다
	private LocalDateTime checkCrewMember(long crewId, long memberId) {
		CrewMembership membership = crewPort.findMembership(crewId, memberId)
			.orElseThrow(() -> new CrewNotFoundException("존재하지 않는 크루입니다."));
		if (!membership.crewMember()) {
			throw PartyAccessDeniedException.crewMemberRequired();
		}
		return membership.joinedAt();
	}

	// 고른 크루원 중 초대 알림을 보낼 사람. 거절하지 않고 건너뛴다 (추천값): 나 자신·같은 사람 두 번은 빼고,
	// 크루원이 아니거나 파티 예매 시작 7일 전보다 늦게 가입한 사람(합류가 막힘, P4)에게는 보내지 않는다
	// 크루원 확인이 없으면 아무 회원에게나 알림을 보낼 수 있다. 회원 서비스가 응답하지 않으면(503) 남은 사람은 묻지 않고 멈춘다
	// (사람마다 2초씩 기다리면 게이트웨이 제한 10초를 넘는다. 초대는 덤이라 파티 만들기는 막지 않는다)
	// shortcut: 한 번에 여러 명을 묻는 내부 API가 없어 한 명씩 묻는다(최대 50번, 트랜잭션 밖이라 DB 연결은 잡지 않는다).
	// 회원 서비스가 느리면 그만큼 응답이 늦다. 회원에 여러 명 확인 API가 생기면 한 번에 묻는다
	private List<Long> findInvitees(long crewId, long leaderId, CrewSale crewSale, Collection<Long> memberIds) {
		if (memberIds == null) {
			return List.of();
		}
		List<Long> candidates = memberIds.stream().distinct().filter(id -> id != leaderId).toList();
		List<Long> invitees = new ArrayList<>();
		for (long candidate : candidates) {
			try {
				if (canInvite(crewId, candidate, crewSale)) {
					invitees.add(candidate);
				}
			} catch (ExternalServiceUnavailableException unavailable) {
				log.warn("회원 서비스가 응답하지 않아 남은 사람에게 초대 알림을 보내지 않습니다. crewId={}, picked={}, invited={}",
					crewId, candidates, invitees);
				return invitees;
			}
		}
		if (invitees.size() < candidates.size()) {
			log.info("크루원이 아니거나 늦게 가입한 사람에게는 초대 알림을 보내지 않습니다. crewId={}, picked={}, invited={}",
				crewId, candidates, invitees);
		}
		return invitees;
	}

	private boolean canInvite(long crewId, long memberId, CrewSale crewSale) {
		return crewPort.findMembership(crewId, memberId)
			.filter(CrewMembership::crewMember)
			.filter(membership -> crewSale == null || joinedInTime(membership, crewSale))
			.isPresent();
	}

	private static boolean joinedInTime(CrewMembership membership, CrewSale crewSale) {
		return membership.joinedAt() != null && !membership.joinedAt().isAfter(crewSale.joinDeadline());
	}

	// 알림 문구에만 쓰므로 회원 서비스가 멈추거나 응답에 없으면 파티 조회처럼 「크루원」으로 쓰고 합류는 막지 않는다
	private String findNickname(long memberId) {
		try {
			return memberNicknamesPort.findNicknames(List.of(memberId))
				.getOrDefault(memberId, PartyQueryFacade.UNKNOWN_NICKNAME);
		} catch (ExternalServiceUnavailableException exception) {
			log.warn("회원 서비스가 닉네임을 주지 않아 합류 알림에 「{}」로 씁니다. 회원 {}", PartyQueryFacade.UNKNOWN_NICKNAME, memberId);
			return PartyQueryFacade.UNKNOWN_NICKNAME;
		}
	}

	// shortcut: 주문은 파티장 닉네임을 몰라 문구에 넣지 않는다. 회원 정보를 받게 되면 넣는다
	private static NotificationRequestedEvent inviteNotice(long memberId, Party party, RaceCourseInfo course) {
		return NotificationRequestedEvent.of(memberId, NotificationKind.PARTY_INVITED, "파티에 초대받았어요",
			course.courseName() + " 크루 파티에 초대받았어요.\n"
				+ party.getJoinTokenExpiresAt().format(LINK_EXPIRES_FORMAT) + "까지 링크로 합류할 수 있어요.",
			"/parties/join/" + party.getJoinToken());
	}

	private static ParticipantInfo checkParticipant(RaceCourseInfo course, ParticipantInfo participant) {
		checkAge(course, participant);
		return checkTshirtSize(course, checkShippingAddress(course, participant));
	}

	// 같은 대회에 살아 있는 신청이 있으면 막는다. 개인 신청은 자동으로 취소하지 않고 그 ID를 알려 준다 (11/03)
	private void checkNoLiveParticipation(long raceId, long memberId, Long partyId) {
		Optional<Participation> live = participationRepository.findActiveIdByRaceIdAndMemberId(raceId, memberId)
			.flatMap(participationRepository::findById);
		if (live.isEmpty()) {
			return;
		}
		Participation participation = live.get();
		if (participation.getParticipationType() == ParticipationType.INDIVIDUAL) {
			throw new IndividualParticipationExistsException(participation.getId());
		}
		if (partyId != null && partyId.equals(participation.getPartyId())) {
			throw PartyConflictException.alreadyJoined(partyId);
		}
		throw PartyConflictException.otherPartyJoined(participation.getPartyId());
	}

	// 같은 사람이 합류를 두 번 빠르게 누르면 보통 파티 잠금 뒤 읽기에서 409가 난다. 그래도 놓친 경우에 대비해
	// 유니크 제약(uk_party_member)이 막은 것을 「이미 합류」로 바꾼다
	private void saveMember(long partyId, long memberId, long crewId, LocalDateTime crewJoinedAt, LocalDateTime now) {
		try {
			partyMemberRepository.saveAndFlush(PartyMember.join(partyId, memberId, crewId, crewJoinedAt, now));
		} catch (DataIntegrityViolationException exception) {
			String message = exception.getMostSpecificCause().getMessage();
			if (message != null && message.toLowerCase().contains(PARTY_MEMBER_CONSTRAINT)) {
				throw PartyConflictException.alreadyJoined(partyId);
			}
			throw exception;
		}
	}

	private Participation saveParticipation(Party party, long memberId, RaceCourseInfo course,
		ParticipantInfo participant, LocalDateTime now) {
		Participation participation = Participation.partyMember(
			memberId, course.raceId(), course.raceCourseId(), party.getId(), participant, now);
		try {
			// 위 확인과 저장 사이에 같은 대회 신청이 먼저 들어오면 유니크 제약(uk_participation_active)이 막는다
			return participationRepository.saveAndFlush(participation);
		} catch (DataIntegrityViolationException exception) {
			if (isActiveParticipationConflict(exception)) {
				throw new DuplicateParticipationException("이미 이 대회에 신청했습니다.");
			}
			throw exception;
		}
	}
}
