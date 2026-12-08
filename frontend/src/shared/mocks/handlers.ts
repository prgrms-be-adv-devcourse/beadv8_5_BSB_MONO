import { http, HttpResponse, type RequestHandler } from 'msw'

import { getBukangCashAPIMock } from '@/shared/api/generated/cash/cash.msw'
import {
  getBukangFileAPIMock,
  getFindByRefResponseMock,
} from '@/shared/api/generated/file/file.msw'
import {
  getApplyResponseMock,
  getBukangMemberAPIMock,
  getFindMeResponseMock,
  getLoginResponseMock,
  getReissueResponseMock,
  getSocialJoinResponseMock,
} from '@/shared/api/generated/member/member.msw'
import {
  getBukangOrderAPIMock,
  getCheckoutResponseMock,
  getCreateResponseMock,
  getFindById1ResponseMock,
  getFindCartMockHandler,
  getFindCartResponseMock,
  getFindLatestParticipantResponseMock,
  getFindMineMockHandler,
  getFindMineResponseMock,
  getFindMyTicketsResponseMock,
  getApplyResponseMock as getParticipationApplyMock,
  getFindByIdResponseMock as getParticipationMock,
  getPayResponseMock,
  getRemoveItemMockHandler,
  getRemoveItemResponseMock,
} from '@/shared/api/generated/order/order.msw'
import { getBukangPayoutAPIMock } from '@/shared/api/generated/payout/payout.msw'
import {
  getBukangProductAPIMock,
  getFindAdminRacesMockHandler,
  getFindAdminRacesResponseMock,
  getFindMineMockHandler as getFindMyRacesMockHandler,
  getFindMineResponseMock as getMyRacesResponseMock,
  getSearchMockHandler,
  getSuggestMockHandler,
} from '@/shared/api/generated/product/product.msw'
import type {
  RaceDetailDto,
  RaceSaveRequestDto,
  SearchParams,
  SellerRaceDto,
} from '@/shared/api/generated/product/product.schemas'

import { aiHandlers } from './ai'
import { boardHandlers } from './board'
import { crewHandlers } from './crews'
import { fileUploadHandlers } from './file-upload'
import { homeBannerHandlers } from './home-banners'
import { answerMockPass, readMockVerificationToken, type MockAnswer } from './identity-verification'
import { inquiryHandlers } from './inquiry'
import {
  clearMockBalanceCookie,
  clearMockMemberCookie,
  DEMO_MEMBER_EMAIL,
  freshMemberOf,
  issueMockJoinedCookie,
  issueMockMemberCookie,
  joinedProfileOf,
  profileFromJoinBody,
  type MockMemberProfile,
} from './mock-member'
import {
  clearMockLoginMarkCookie,
  clearMockRefreshCookie,
  issueMockLoginMarkCookie,
  issueMockRefreshCookie,
  MOCK_LOGIN_MARK_COOKIE_NAME,
  MOCK_REFRESH_COOKIE_NAME,
} from './mock-session'
import { clearMockState, issueMockState, readMockState } from './mock-state'
import { notificationHandlers } from './notifications'
import { partyHandlers } from './party'
import { payoutHandlers } from './payout'
import {
  findMockRace,
  getMockRaces,
  mockImageOfCourse,
  mockImageOfRace,
  searchMockRaces,
} from './races'
import { recordCertHandlers, sellerRecordCertHandlers } from './record-certs'
import { resetMockKitsForTesting, sellerKitHandlers } from './seller-kits'
import { sellerOrderHandlers } from './seller-orders'
import { balanceCookieHeaders, payFromMockWallet, walletHandlers } from './wallet'

/** 경로 변수(:raceId) 수. 적은 것부터 둬야 /races/suggestions가 /races/:raceId에 먼저 걸리지 않는다. */
function pathParamCount(handler: RequestHandler): number {
  const path = (handler.info as { path?: unknown }).path
  return typeof path === 'string' ? (path.match(/\/:/g) ?? []).length : 0
}

/**
 * 명세 예시의 이미지 주소는 실제로 없는 S3 주소라(next/image 허용 호스트도 아니다) 목에서는 public/mock 이미지로 바꾼다.
 * 생성된 핸들러보다 앞에 둬서 먼저 걸리게 한다.
 */
/** 대표 이미지(THUMBNAIL)는 대회 파일에, 소개 이미지(DETAIL)는 종목 파일에 있다. 실제 서버와 같게 나눠 준다. */
const fileImageHandler = http.get('*/api/v1/file/files', ({ request }) => {
  const example = getFindByRefResponseMock()
  const params = new URL(request.url).searchParams
  const refType = params.get('refType')
  if (refType !== 'Race' && refType !== 'RaceCourse') return undefined
  const refId = Number(params.get('refId'))
  const isRace = refType === 'Race'
  const image =
    (isRace ? mockImageOfRace(refId) : mockImageOfCourse(refId)) ?? '/mock/races/cookierun.webp'
  return HttpResponse.json({
    ...example,
    data: example.data
      ?.filter((file) => (file.fileType === 'THUMBNAIL') === isRace)
      .map((file) => ({ ...file, refType, refId, url: image })),
  })
})

/**
 * 로그인 상태를 진짜처럼 흉내 내는 인증 목. 생성된 핸들러보다 앞에 둬서 먼저 걸리게 한다.
 * 진짜 서버처럼 로그인하면 Refresh Token 쿠키(가짜 이름)를 심고, 로그아웃하면 지운다.
 * 재발급은 요청 쿠키에 그 값이 있을 때만 성공하고(쿠키도 새로 바꿔 준다) 없으면 401.
 * 그래서 로그인하지 않고 새로고침하면 로그아웃 상태로 보인다.
 */
/** 내 정보 응답 칸. 방금 가입한 회원의 프로필로 만든다 (시연용 기존 회원은 id 1) */
function toMemberDto(profile: MockMemberProfile) {
  const now = toKstDateTime(Date.now())
  return { id: 2, createDate: now, modifyDate: now, ...profile }
}

/** 로그인 · 재발급 · 로그아웃이 심고 지우는 쿠키 묶음. Refresh Token 쿠키를 먼저 둔다. */
function withCookies(...values: string[]) {
  const headers = new Headers()
  for (const value of values) headers.append('Set-Cookie', value)
  return headers
}

const isUsableResetToken = (token: unknown) =>
  typeof token === 'string' && token !== '' && token !== 'expired'

function resetTokenInvalid() {
  return HttpResponse.json(
    {
      status: 400,
      code: 'AUTH_RESET_TOKEN_INVALID',
      message: '재설정 링크가 만료됐거나 이미 사용됐습니다. 다시 요청해주세요.',
      data: null,
    },
    { status: 400 },
  )
}

const authHandlers = [
  http.get('*/api/v1/auth/oauth2/authorize/:provider', ({ request }) => {
    const next = new URL(request.url).searchParams.get('next') ?? '/'
    const safeNext =
      next.startsWith('/') && !next.startsWith('//') && !next.includes('\\') ? next : '/'
    const headers = withCookies(
      issueMockRefreshCookie(),
      issueMockLoginMarkCookie(),
      clearMockMemberCookie(),
    )
    headers.set('Location', `/auth/social/complete?${new URLSearchParams({ next: safeNext })}`)
    return new HttpResponse(null, { status: 302, headers })
  }),
  // 가입 때 심은 프로필과 같은 이메일로 로그인하면 방금 가입한 회원이다(내 정보는 그 프로필, 참가권 · 예치금 · 알림은 비어 있음).
  // 그 밖에는(runner1 · 이메일 없음 · 모르는 이메일) 시연용 기존 회원이다.
  http.post('*/api/v1/auth/login', async ({ request, cookies }) => {
    const body = (await request.json().catch(() => ({}))) as { email?: unknown }
    const joined = joinedProfileOf(cookies)
    const fresh =
      joined && body.email === joined.email && body.email !== DEMO_MEMBER_EMAIL ? joined : null
    const example = getLoginResponseMock()
    return HttpResponse.json(
      fresh ? { ...example, data: { ...example.data, member: toMemberDto(fresh) } } : example,
      {
        headers: withCookies(
          issueMockRefreshCookie(),
          issueMockLoginMarkCookie(),
          fresh ? issueMockMemberCookie(fresh) : clearMockMemberCookie(),
        ),
      },
    )
  }),
  // 데모 로그인은 시연용 기존 회원으로 로그인한다. 재발급이 이어서 성공하도록 로그인과 같은 쿠키를 심는다
  http.post('*/api/v1/auth/demo-login', () =>
    HttpResponse.json(getLoginResponseMock(), {
      headers: withCookies(
        issueMockRefreshCookie(),
        issueMockLoginMarkCookie(),
        clearMockMemberCookie(),
      ),
    }),
  ),
  // 소셜 가입은 로그인과 같이 Refresh Token 쿠키를 심는다(재발급이 이어서 성공해야 로그인 상태가 유지된다).
  // 시작 · 콜백(제공자 화면을 다녀오는 302)은 목으로 흉내 내지 않는다.
  http.post('*/api/v1/auth/oauth2/join', async ({ request }) => {
    const body = (await request.json().catch(() => ({}))) as Record<string, unknown>
    if (!readMockVerificationToken(body.verificationToken)) return verificationRequired()
    return HttpResponse.json(getSocialJoinResponseMock(), {
      status: 201,
      headers: withCookies(issueMockRefreshCookie(), issueMockLoginMarkCookie()),
    })
  }),
  // 비밀번호 재설정. 메일은 보내지 않는다. 토큰이 비었거나 'expired'면 쓸 수 없는 링크(400)로 답한다.
  http.post('*/api/v1/auth/password-reset/request', () =>
    HttpResponse.json({
      status: 200,
      message: '가입된 이메일이면 재설정 메일을 보냈습니다.',
      data: null,
    }),
  ),
  http.post('*/api/v1/auth/password-reset/verify', async ({ request }) => {
    const body = (await request.json().catch(() => ({}))) as { token?: unknown }
    if (!isUsableResetToken(body.token)) return resetTokenInvalid()
    return HttpResponse.json({ status: 200, message: '쓸 수 있는 재설정 링크입니다.', data: null })
  }),
  http.post('*/api/v1/auth/password-reset/confirm', async ({ request }) => {
    const body = (await request.json().catch(() => ({}))) as { token?: unknown }
    if (!isUsableResetToken(body.token)) return resetTokenInvalid()
    return HttpResponse.json({ status: 200, message: '비밀번호를 바꿨습니다.', data: null })
  }),
  http.post('*/api/v1/auth/reissue', ({ cookies }) => {
    if (!cookies[MOCK_REFRESH_COOKIE_NAME]) {
      return HttpResponse.json(
        { status: 401, message: 'Refresh Token이 없습니다. 다시 로그인해주세요.', data: null },
        { status: 401 },
      )
    }
    const example = getReissueResponseMock()
    return HttpResponse.json(
      {
        ...example,
        data: {
          ...example.data,
          accessToken: `${example.data?.accessToken}.${crypto.randomUUID()}`,
        },
      },
      { headers: withCookies(issueMockRefreshCookie(), issueMockLoginMarkCookie()) },
    )
  }),
  http.post(
    '*/api/v1/auth/logout',
    () =>
      new HttpResponse(null, {
        headers: withCookies(
          clearMockRefreshCookie(),
          clearMockLoginMarkCookie(),
          clearMockMemberCookie(),
          clearMockState('mockProfile'),
          clearMockState('mockSellerRaces'),
          clearMockState('mockWallet'),
          clearMockState('mockFileId'),
          clearMockState('mockSubmissionId'),
          clearMockState('mockKits'),
          clearMockState('mockInquiry'),
          clearMockState('mockBoard'),
          clearMockState('mockQueue'),
          clearMockState('mockOrder'),
          clearMockState('mockParticipation'),
        ),
      }),
  ),
]

function caseOf(referer: string | null) {
  try {
    return new URL(referer ?? '').searchParams.get('case')
  } catch {
    return null
  }
}

/**
 * 내 정보 목. 방금 가입한 회원이면 가입 때 넣은 프로필을, 아니면 명세 예시(시연용 기존 회원 runner1)를 돌려준다.
 * 방금 가입한 회원이 정보를 고치면 쿠키의 프로필을 고쳐 다음 조회부터 그 값이 보인다.
 */
const meHandlers = [
  // 화면 주소에 ?case=pending을 붙이면 판매자 신청이 심사 중인 회원으로 답한다(판매자 권한 없음 · 심사 중 2070:59948)
  http.get('*/api/v1/member/sellers/me', ({ request, cookies }) => {
    if (
      !cookies[MOCK_LOGIN_MARK_COOKIE_NAME] &&
      caseOf(request.headers.get('referer')) !== 'pending'
    )
      return undefined
    return HttpResponse.json({
      status: 200,
      message: '판매자 신청을 조회했습니다.',
      data: {
        ...getApplyResponseMock().data,
        status: caseOf(request.headers.get('referer')) === 'pending' ? 'PENDING' : 'APPROVED',
      },
    })
  }),
  http.get('*/api/v1/member/members/me', ({ cookies }) => {
    const profile = freshMemberOf(cookies)
    if (!profile) {
      const example = getFindMeResponseMock()
      return HttpResponse.json({
        ...example,
        data: { ...example.data, ...readMockState(cookies, 'mockProfile', {}) },
      })
    }
    return HttpResponse.json({
      status: 200,
      message: '내 정보를 조회했습니다.',
      data: toMemberDto(profile),
    })
  }),
  http.put('*/api/v1/member/members/me', async ({ request, cookies }) => {
    const profile = freshMemberOf(cookies)
    const body = (await request.json()) as Partial<MockMemberProfile>
    if (!profile) {
      const example = getFindMeResponseMock()
      const previous = readMockState<Partial<MockMemberProfile>>(cookies, 'mockProfile', {})
      const next = { ...previous, ...body }
      return HttpResponse.json(
        { ...example, message: '내 정보를 수정했습니다.', data: { ...example.data, ...next } },
        { headers: withCookies(issueMockState('mockProfile', next)) },
      )
    }
    const next: MockMemberProfile = {
      ...profile,
      name: body.name ?? profile.name,
      nickname: body.nickname ?? profile.nickname,
      phone: body.phone ?? profile.phone,
      birthDate: body.birthDate ?? profile.birthDate,
    }
    // 로그아웃 뒤 다시 로그인해도 고친 값이 남도록 가입 때 프로필(mockJoined)도 같이 고쳐 덮어쓴다.
    // 이 요청 경로에는 안 실리는 Path=/api/v1/auth 쿠키지만, 응답의 Set-Cookie는 그 경로로 저장된다.
    return HttpResponse.json(
      { status: 200, message: '내 정보를 수정했습니다.', data: toMemberDto(next) },
      { headers: withCookies(issueMockMemberCookie(next), issueMockJoinedCookie(next)) },
    )
  }),
]

/**
 * 탈퇴 목. 성공(200)이 기본이다. 실패(예치금·참가권이 남음, 확인 실패)는 테스트에서 server.use로 바꿔 끼운다.
 * 생성된 핸들러보다 앞에 둬서 먼저 걸리게 한다.
 * 실제 서버처럼 로그인 쿠키를 지운다. 남기면 완료 화면을 새로 불러올 때 재발급이 성공해 다시 로그인된다.
 */
const withdrawHandlers = [
  http.delete('*/api/v1/member/members/me', () =>
    HttpResponse.json(
      { status: 200, message: '탈퇴했습니다.', data: null },
      {
        headers: withCookies(
          clearMockRefreshCookie(),
          clearMockLoginMarkCookie(),
          clearMockMemberCookie(),
        ),
      },
    ),
  ),
]

/**
 * 가입 목. 서버처럼 필수 약관(SERVICE, PRIVACY, AGE_OVER_14)이 빠지면 400 MEMBER_REQUIRED_TERMS_NOT_AGREED로 답한다.
 * 이메일 중복 확인은 이메일에 "taken"이 들어 있으면 이미 가입된 것으로 본다 (그 밖에는 사용 가능).
 * 생성된 핸들러보다 앞에 둬서 먼저 걸리게 한다.
 */
const signupHandlers = [
  http.post('*/api/v1/auth/join', async ({ request }) => {
    const body = (await request.json()) as Record<string, unknown> & { agreedTerms?: unknown }
    const agreed = Array.isArray(body.agreedTerms) ? body.agreedTerms : null
    if (!agreed) {
      return HttpResponse.json(
        {
          status: 400,
          code: 'INVALID_REQUEST',
          message: '동의한 약관 목록을 작성해주세요.',
          data: null,
        },
        { status: 400 },
      )
    }
    if (
      !agreed.includes('SERVICE') ||
      !agreed.includes('PRIVACY') ||
      !agreed.includes('AGE_OVER_14')
    ) {
      return HttpResponse.json(
        {
          status: 400,
          code: 'MEMBER_REQUIRED_TERMS_NOT_AGREED',
          message: '필수 약관에 동의해야 가입할 수 있습니다.',
          data: null,
        },
        { status: 400 },
      )
    }
    // 이름 · 휴대폰 번호 · 생년월일은 본인인증 토큰에 담긴 값을 쓴다 (백엔드와 같다)
    const identity = readMockVerificationToken(body.verificationToken)
    if (!identity) return verificationRequired()
    // 가입한 프로필을 쿠키에 담아 두면 같은 이메일로 로그인할 때 그 정보로 시작한다 (mock-member.ts)
    const profile = profileFromJoinBody({
      ...body,
      name: identity.name,
      phone: identity.phone,
      birthDate: identity.birthDate,
    })
    return HttpResponse.json(
      { status: 201, message: 'Member Joined Successfully', data: null },
      {
        status: 201,
        // 새 계정이라 잔액은 0원에서 시작한다
        headers: profile
          ? withCookies(
              issueMockJoinedCookie(profile),
              clearMockBalanceCookie(),
              clearMockState('mockProfile'),
              clearMockState('mockSellerRaces'),
              clearMockState('mockWallet'),
              clearMockState('mockFileId'),
              clearMockState('mockSubmissionId'),
              clearMockState('mockKits'),
              clearMockState('mockInquiry'),
              clearMockState('mockBoard'),
              clearMockState('mockQueue'),
              clearMockState('mockOrder'),
              clearMockState('mockParticipation'),
            )
          : undefined,
      },
    )
  }),
  http.get('*/api/v1/member/members/email-availability', ({ request }) => {
    const email = new URL(request.url).searchParams.get('email') ?? ''
    if (!email.includes('@')) {
      return HttpResponse.json(
        {
          status: 400,
          code: 'INVALID_REQUEST',
          message: '이메일 형식에 맞게 작성해주세요.',
          data: null,
        },
        { status: 400 },
      )
    }
    return HttpResponse.json({
      status: 200,
      message: '이메일 사용 가능 여부를 확인했습니다.',
      data: { available: !email.includes('taken') },
    })
  }),
]

/**
 * 체험용 PASS 본인인증 목. 가짜 응답 모드의 체험용 인증 창이 부른다. 규칙은 identity-verification.ts에 있다.
 * 실제 백엔드 모드는 포트원 창을 열고 백엔드의 본인인증 시작 · 확인 API를 쓴다.
 */
const toResponse = <T>({ status, body }: MockAnswer<T>) => HttpResponse.json(body, { status })

const identityVerificationHandlers = [
  http.post('*/api/v1/auth/identity-verifications/pass', async ({ request }) =>
    toResponse(answerMockPass((await request.json().catch(() => ({}))) as Record<string, unknown>)),
  ),
]

/** 가입 요청에 본인인증 토큰이 없거나 15분이 지났을 때. 백엔드와 같은 400 AUTH_VERIFICATION_REQUIRED다 */
function verificationRequired() {
  return HttpResponse.json(
    {
      status: 400,
      code: 'AUTH_VERIFICATION_REQUIRED',
      message: '본인인증을 다시 해주세요.',
      data: null,
    },
    { status: 400 },
  )
}

/**
 * 내 참가권 목. 생성된 주문 목록 예시는 결제 대기 · 기한 만료 주문뿐이라 참가권이 하나도 안 보인다.
 * 결제한 주문(주문 상세 예시와 같은 1번)을 맨 앞에 더한다. 생성된 핸들러보다 앞에 둔다.
 */
const myOrdersHandler = getFindMineMockHandler(({ cookies }) => {
  const example = getFindMineResponseMock()
  const state = demoParticipation(cookies)
  if (state?.paid) {
    const order = demoOrder(state)
    const row = {
      id: 9001,
      createDate: order.createDate,
      orderNo: order.orderNo,
      status: 'PAID' as const,
      totalAmount: order.totalAmount,
      paymentDueAt: order.paymentDueAt,
      itemName: order.items[0]?.itemName,
      itemCount: 1,
    }
    return {
      ...example,
      data: {
        ...example.data,
        orders: [row, ...(freshMemberOf(cookies) ? [] : (example.data?.orders ?? []))],
      },
    }
  }
  // 방금 가입한 회원은 주문이 없다
  if (freshMemberOf(cookies)) {
    return {
      ...example,
      data: { ...example.data, orders: [], page: 0, totalElements: 0, totalPages: 0 },
    }
  }
  const paid = {
    id: 1,
    createDate: '2026-10-12T10:00:00',
    orderNo: 'OD-20261012-0001',
    status: 'PAID' as const,
    totalAmount: 50000,
    paymentDueAt: '2026-10-12T10:10:00',
    itemName: '2026 서울마라톤 10K',
    itemCount: 1,
  }
  return { ...example, data: { ...example.data, orders: [paid, ...(example.data?.orders ?? [])] } }
})
/** 그 시각(ms)의 한국 시간 (백엔드처럼 시간대 없는 2026-10-12T10:10:00 모양) */
function toKstDateTime(ms: number): string {
  return new Date(ms + 9 * 60 * 60 * 1000).toISOString().slice(0, 19)
}

/** 지금부터 minutes분 뒤의 한국 시간 */
function kstMinutesFromNow(minutes: number): string {
  return toKstDateTime(Date.now() + minutes * 60 * 1000)
}

/** 대기열 목: 입장하기 전에 기다리는 중이라고 답하는 횟수, 입장 시간(정책 4장 2-4의 10분) */
const MOCK_QUEUE_WAITING_ANSWERS = 2
const MOCK_ADMISSION_MS = 10 * 60 * 1000

const MOCK_QUEUE_AHEAD = 2
const MOCK_QUEUE_TOTAL = 10

type QueueEntry = { asked: number; endsAt?: number; polls?: number; entered?: boolean }
type QueueState = Record<string, QueueEntry>
const queueOf = (cookies: Record<string, string>) =>
  readMockState<QueueState>(cookies, 'mockQueue', {})
function queueCookie(state: QueueState) {
  // shortcut: 쿠키 3.5KB 안에서 최근 대기열만 남김, 실제 백엔드가 생기면 제거
  while (issueMockState('mockQueue', state).length > 3500 && Object.keys(state).length)
    delete state[Object.keys(state)[0]]
  return issueMockState('mockQueue', state)
}

export { resetMockKitsForTesting }
export function resetMockQueueForTesting() {}

/**
 * 대기열 입장 상태 목. 차례 기다리기(M05-Q1)를 볼 수 있게 처음 두 번은 기다리는 중으로 답하고,
 * 세 번째에 입장해 10분 뒤 끝난다. 그동안은 같은 끝 시각을 돌려준다. 끝난 뒤 다시 물으면 처음부터 다시 줄을 선다.
 */
const queueAdmissionHandler = http.get('*/api/v1/order/queue/admission', ({ request, cookies }) => {
  const url = new URL(request.url)
  const key = `${url.searchParams.get('raceId')}:${url.searchParams.get('raceCourseId')}`
  const now = Date.now()
  const state = queueOf(cookies)
  const saved = state[key]
  const expired = saved?.endsAt !== undefined && saved.endsAt <= now
  const current =
    saved && !expired ? saved : { asked: 0, polls: saved?.polls, entered: saved?.entered }
  state[key] = current
  if (
    current.endsAt === undefined &&
    !current.entered &&
    current.asked < MOCK_QUEUE_WAITING_ANSWERS
  ) {
    current.asked += 1
    return HttpResponse.json(
      {
        status: 200,
        message: '대기열에 입장 중이 아닙니다.',
        data: { admitted: false, admissionEndsAt: null, remainingSeconds: 0 },
      },
      { headers: { 'Set-Cookie': queueCookie(state) } },
    )
  }
  current.endsAt ??= now + MOCK_ADMISSION_MS
  return HttpResponse.json(
    {
      status: 200,
      message: '대기열에 입장 중입니다.',
      data: {
        admitted: true,
        admissionEndsAt: toKstDateTime(current.endsAt),
        remainingSeconds: Math.ceil((current.endsAt - now) / 1000),
      },
    },
    { headers: { 'Set-Cookie': queueCookie(state) } },
  )
})

const queueKey = (raceId: unknown, raceCourseId: unknown) => `${raceId}:${raceCourseId}`

const queueStatus = (ahead: number, canEnter: boolean) => ({
  myRank: canEnter ? 0 : ahead + 1,
  ahead: canEnter ? 0 : ahead,
  total: canEnter ? 0 : MOCK_QUEUE_TOTAL,
  canEnter,
})

const queueError = (status: number, message: string) =>
  HttpResponse.json({ status, message, data: null }, { status })

/**
 * 대기열(queue-service) 줄서기 목. 등록하면 앞에 MOCK_QUEUE_AHEAD명이 있고, 순번을 물을 때마다 한 명씩 줄다가
 * 그다음 물을 때 입장 가능(canEnter)이 된다. 입장 시간이 남아 있을 때 다시 등록하면 진짜처럼 409(이미 입장)다.
 * 줄을 서지 않고 순번을 물으면 404다.
 */
const queueHandlers = [
  http.post('*/api/v1/queue', async ({ request, cookies }) => {
    const state = queueOf(cookies)
    const body = (await request.json()) as { raceId?: number; raceCourseId?: number }
    const key = queueKey(body.raceId, body.raceCourseId)
    const admission = state[key]
    const admitted = admission?.endsAt !== undefined && admission.endsAt > Date.now()
    if (admitted && state[key]?.entered) {
      return queueError(409, '이미 입장한 회원입니다.')
    }
    state[key] = { asked: 0, polls: 0, entered: false }
    return HttpResponse.json(
      {
        status: 200,
        message: '대기열에 등록했습니다.',
        data: queueStatus(MOCK_QUEUE_AHEAD, false),
      },
      { headers: { 'Set-Cookie': queueCookie(state) } },
    )
  }),
  http.get('*/api/v1/queue/races/:raceId/racecourses/:raceCourseId', ({ params, cookies }) => {
    const state = queueOf(cookies)
    const key = queueKey(params.raceId, params.raceCourseId)
    const position = state[key]
    if (!position || position.polls === undefined)
      return queueError(404, '대기열에 없는 회원입니다.')
    position.polls += 1
    const ahead = MOCK_QUEUE_AHEAD - position.polls
    position.entered = position.entered || ahead < 0
    return HttpResponse.json(
      {
        status: 200,
        message: '대기열 상태를 조회했습니다.',
        data: queueStatus(Math.max(ahead, 0), position.entered),
      },
      { headers: { 'Set-Cookie': queueCookie(state) } },
    )
  }),
  // 입장 해제. 입장한 기록(입장 끝 시각 · 입장 가능이 된 줄)을 지워 다시 등록하면 줄 맨 뒤에 선다. 입장 중이 아니어도 200이다
  http.delete(
    '*/api/v1/queue/races/:raceId/racecourses/:raceCourseId/active',
    ({ params, cookies }) => {
      const state = queueOf(cookies)
      const key = queueKey(params.raceId, params.raceCourseId)
      if (state[key]?.entered) delete state[key]
      else if (state[key]) {
        state[key].asked = 0
        delete state[key].endsAt
      }
      return HttpResponse.json(
        { status: 200, message: '입장을 해제했습니다.', data: null },
        { headers: { 'Set-Cookie': queueCookie(state) } },
      )
    },
  ),
  http.delete('*/api/v1/queue/parties/races/:raceId/racecourses/:raceCourseId/active', () =>
    HttpResponse.json({ status: 200, message: '입장을 해제했습니다.', data: null }),
  ),
]

/**
 * 명세 예시는 주문 생성 · 장바구니 주문 · 결제 · 조회가 모두 주문 1이다. 그런데 결제 화면은 주문 1이 결제 대기여야 하고,
 * 내 참가권(위 myOrdersHandler)은 주문 1이 결제한 주문이어야 한다.
 * 그래서 진짜 서버처럼 주문을 만들면 결제 대기로, 결제하면 결제 완료로 바꿔 두고 조회는 그 상태대로 돌려준다.
 * 처음에는 결제 완료(내 참가권에 보이는 주문)다.
 */
export function resetMockOrderForTesting() {}

/**
 * 명세 예시의 주문은 결제 기한이 이미 지난 시각이라 결제 화면이 바로 시간 초과가 된다.
 * 가짜 응답 모드에서 결제 화면을 볼 수 있게 주문 생성 · 결제 대기 주문 조회는 결제 대기 · 기한 10분 뒤로 돌려준다.
 * 생성된 핸들러보다 앞에 둬서 먼저 걸리게 한다.
 */
/**
 * 명세 예시의 대회는 개인 예매 오픈이 2026-10-20이라, 그 전에는 가짜 응답 모드에서 신청 · 대기열 흐름을 볼 수 없다.
 * 오픈이 아직 안 왔으면 어제 연 것으로 돌려준다(접수 마감 · 대회 날은 예시 그대로). 생성된 핸들러보다 앞에 둔다.
 */
function openedForMock<T extends { individualOpenAt?: string | null; saleStatus?: string }>(
  race: T,
): T {
  // 판매 예정 대회(오픈 예정 카드를 보여 주려고 일부러 둔 것)는 그대로 둔다
  if (race.saleStatus === 'SCHEDULED') return race
  const openAt = race.individualOpenAt
  if (!openAt || new Date(`${openAt}+09:00`).getTime() <= Date.now()) return race
  return { ...race, individualOpenAt: kstMinutesFromNow(-24 * 60) }
}

type SellerRaceChanges = Record<string, Partial<RaceDetailDto>>
const sellerRaceChanges = (cookies: Record<string, string>) =>
  readMockState<SellerRaceChanges>(cookies, 'mockSellerRaces', {})

function saveSellerRace(
  changes: SellerRaceChanges,
  raceId: number,
  detail: Partial<RaceDetailDto>,
) {
  delete changes[raceId]
  changes[raceId] = detail
  // shortcut: 쿠키 3.5KB 안에서 수정한 대회는 최근 항목만 남김, 실제 백엔드가 생기면 제거
  while (
    issueMockState('mockSellerRaces', changes).length > 3500 &&
    Object.keys(changes).length > 1
  )
    delete changes[Object.keys(changes)[0]]
  const cookie = issueMockState('mockSellerRaces', changes)
  return cookie.length <= 3500 ? cookie : null
}

function sellerRows(rows: SellerRaceDto[], changes: SellerRaceChanges): SellerRaceDto[] {
  const result = rows.map((row) => ({ ...row, ...changes[row.raceId ?? 0] }))
  for (const [id, detail] of Object.entries(changes)) {
    if (!result.some((row) => row.raceId === Number(id))) {
      const base = findMockRace(Number(id))?.detail
      result.push({ ...base, ...detail, raceId: Number(id) })
    }
  }
  return result
}

function changeSellerRaceStatus(raceId: number, action: string, cookies: Record<string, string>) {
  const statuses = {
    open: 'ON_SALE',
    stop: 'STOPPED',
    resume: 'ON_SALE',
    cancel: 'CANCELED',
  } as const
  if (!(action in statuses)) return undefined
  const changes = sellerRaceChanges(cookies)
  const previous = changes[raceId] ?? {}
  const race = findMockRace(raceId)?.detail
  if (!race && !previous.raceId)
    return HttpResponse.json(
      { status: 404, message: '대회를 찾을 수 없습니다.', data: null },
      { status: 404 },
    )
  const saleStatus = statuses[action as keyof typeof statuses]
  const cookie = saveSellerRace(changes, raceId, { ...previous, raceId, saleStatus })
  if (!cookie)
    return HttpResponse.json(
      { status: 400, message: '대회 정보가 너무 깁니다.', data: null },
      { status: 400 },
    )
  return HttpResponse.json(
    {
      status: 200,
      message: '대회 판매 상태를 변경했습니다.',
      data: {
        raceId,
        saleStatus,
        saleOpenDate: previous.saleOpenDate ?? race?.saleOpenDate,
        courseIds: (previous.courses ?? race?.courses ?? []).map((course) => course.raceCourseId),
      },
    },
    { headers: { 'Set-Cookie': cookie } },
  )
}

const raceHandlers = [
  http.post('*/api/v1/product/races', async ({ request, cookies }) => {
    const body = (await request.json()) as RaceSaveRequestDto
    const changes = sellerRaceChanges(cookies)
    const raceId = Math.max(100, ...Object.keys(changes).map(Number)) + 1
    const courses = body.courses.map((course, i) => ({
      ...course,
      raceCourseId: raceId * 100 + i + 1,
      status: 'OPEN' as const,
    }))
    const detail: Partial<RaceDetailDto> = {
      ...body,
      raceId,
      courses,
      saleStatus: 'SCHEDULED',
      saleOpenDate: (body.crewSaleStartAt ?? body.individualOpenAt).slice(0, 10),
    }
    const cookie = saveSellerRace(changes, raceId, detail)
    if (!cookie)
      return HttpResponse.json(
        { status: 400, message: '대회 정보가 너무 깁니다.', data: null },
        { status: 400 },
      )
    return HttpResponse.json(
      {
        status: 201,
        message: '대회를 등록했습니다.',
        data: {
          raceId,
          saleStatus: detail.saleStatus,
          saleOpenDate: detail.saleOpenDate,
          courseIds: courses.map((course) => course.raceCourseId),
        },
      },
      { status: 201, headers: { 'Set-Cookie': cookie } },
    )
  }),
  http.put('*/api/v1/product/races/:raceId', async ({ request, params, cookies }) => {
    const raceId = Number(params.raceId)
    const changes = sellerRaceChanges(cookies)
    const previous = { ...findMockRace(raceId)?.detail, ...changes[raceId] }
    if (!previous.raceId)
      return HttpResponse.json(
        { status: 404, message: '대회를 찾을 수 없습니다.', data: null },
        { status: 404 },
      )
    const body = (await request.json()) as RaceSaveRequestDto
    if (!body.courses) return undefined
    const courses = body.courses.map((course, i) => ({
      ...course,
      raceCourseId: course.courseId ?? previous.courses?.[i]?.raceCourseId ?? raceId * 100 + i + 1,
      status: 'OPEN' as const,
    }))
    const detail = { ...previous, ...body, courses }
    const cookie = saveSellerRace(changes, raceId, detail)
    if (!cookie)
      return HttpResponse.json(
        { status: 400, message: '대회 정보가 너무 깁니다.', data: null },
        { status: 400 },
      )
    return HttpResponse.json(
      {
        status: 200,
        message: '대회를 수정했습니다.',
        data: {
          raceId,
          saleStatus: detail.saleStatus,
          saleOpenDate: detail.saleOpenDate,
          courseIds: courses.map((course) => course.raceCourseId),
        },
      },
      { headers: { 'Set-Cookie': cookie } },
    )
  }),
  http.post('*/api/v1/product/:scope/races/:raceId/:action', ({ params, cookies }) => {
    if (params.scope !== 'admin') return undefined
    return changeSellerRaceStatus(Number(params.raceId), String(params.action), cookies)
  }),
  http.post('*/api/v1/product/races/:raceId/:action', ({ params, cookies }) =>
    changeSellerRaceStatus(Number(params.raceId), String(params.action), cookies),
  ),
  http.get('*/api/v1/product/races/:raceId/similar', ({ params }) =>
    HttpResponse.json({
      status: 200,
      message: '비슷한 대회를 조회했습니다.',
      data: getMockRaces()
        .filter(({ summary }) => summary.raceId !== Number(params.raceId))
        .slice(0, 4)
        .map(({ summary }) => summary),
    }),
  ),
  // /races/:raceId가 /races/suggestions · /races/mine을 가로채지 않게 고정 경로를 먼저 둔다
  getSuggestMockHandler(({ request }) => {
    const keyword = (new URL(request.url).searchParams.get('keyword') ?? '').trim().toLowerCase()
    const races = getMockRaces().filter((race) =>
      (race.detail.title ?? '').toLowerCase().includes(keyword),
    )
    return {
      status: 200,
      message: '연관검색어를 조회했습니다.',
      data: {
        races: races
          .slice(0, 5)
          .map(({ detail }) => ({ raceId: detail.raceId, title: detail.title })),
        courses: races
          .flatMap(({ detail }) =>
            (detail.courses ?? []).map((course) => ({
              raceCourseId: course.raceCourseId,
              raceId: detail.raceId,
              label: `${detail.title} ${course.name}`,
            })),
          )
          .slice(0, 5),
      },
    }
  }),
  // 검색어 AI 추천: 진짜 서버는 뜻이 비슷한 대회 6개까지, 2글자보다 짧으면 빈 목록. 목은 글자가 들어간 대회로 흉내 낸다
  http.get('*/api/v1/product/races/recommendations', ({ request }) => {
    const keyword = (new URL(request.url).searchParams.get('keyword') ?? '').trim()
    const races = keyword.length < 2 ? [] : (searchMockRaces({ keyword, size: 6 }).races ?? [])
    return HttpResponse.json({
      status: 200,
      message: 'AI 추천 대회를 조회했습니다.',
      data: races.map(openedForMock),
    })
  }),
  getFindMyRacesMockHandler(({ cookies }) => {
    const example = getMyRacesResponseMock()
    return { ...example, data: sellerRows(example.data ?? [], sellerRaceChanges(cookies)) }
  }),
  // 관리자 대회 목록: 상태마다 다른 버튼을 볼 수 있게 판매 예정 · 판매 중 · 판매 중지 대회를 하나씩 준다.
  // 홈 배너 대회 추가 창에 고를 대회가 보이도록 접수 기간은 지금 기준으로 맞추고 이름은 가짜 대회 목록에서 가져온다
  getFindAdminRacesMockHandler(({ cookies }) => {
    const example = getFindAdminRacesResponseMock()
    const [race] = example.data ?? []
    const statuses = ['SCHEDULED', 'ON_SALE', 'STOPPED'] as const
    const DAY = 24 * 60
    return {
      ...example,
      data: sellerRows(
        statuses.map((saleStatus, i) => ({
          ...race,
          raceId: i + 1,
          title: findMockRace(i + 1)?.detail.title ?? race.title,
          saleStatus,
          individualOpenAt: kstMinutesFromNow(saleStatus === 'SCHEDULED' ? 5 * DAY : -DAY),
          applicationCloseAt: kstMinutesFromNow(20 * DAY),
        })),
        sellerRaceChanges(cookies),
      ),
    }
  }),
  // 가짜 대회 목록(races.ts)에 있는 대회만 열린다. 없는 번호는 진짜 서버처럼 404, 숫자가 아니면 400
  http.get('*/api/v1/product/races/:raceId', ({ params, cookies }) => {
    const raceId = Number(params.raceId)
    if (!Number.isInteger(raceId) || raceId <= 0) {
      return HttpResponse.json(
        { status: 400, code: 'INVALID_REQUEST', message: '잘못된 요청입니다.', data: null },
        { status: 400 },
      )
    }
    const race = findMockRace(raceId)
    const changes = sellerRaceChanges(cookies)[raceId]
    if (!race && !changes) {
      return HttpResponse.json(
        { status: 404, code: 'RACE_NOT_FOUND', message: '대회를 찾을 수 없습니다.', data: null },
        { status: 404 },
      )
    }
    return HttpResponse.json({
      status: 200,
      message: '대회를 조회했습니다.',
      data: { ...(race ? openedForMock(race.detail) : {}), ...changes, raceId },
    })
  }),
  // 키트 옵션: 티셔츠는 그 대회 종목의 사이즈 목록과 같은 값, 양말은 220~280. 맞춤 제작이라 stock은 null
  http.get('*/api/v1/product/races/:raceId/kit-options', ({ params }) => {
    const raceId = Number(params.raceId)
    const kitOptions = mockKitOptionGroups(raceId)
    if (!kitOptions) {
      return HttpResponse.json(
        { status: 404, code: 'RACE_NOT_FOUND', message: '대회를 찾을 수 없습니다.', data: null },
        { status: 404 },
      )
    }
    return HttpResponse.json({
      status: 200,
      message: '키트 옵션 목록을 조회했습니다.',
      data: { raceId, kitOptions },
    })
  }),
  getSearchMockHandler(({ request }) => {
    const query = new URL(request.url).searchParams
    const sort = query.get('sort') as SearchParams['sort']
    const result = searchMockRaces({
      keyword: query.get('keyword') ?? undefined,
      sort: sort ?? undefined,
      page: query.has('page') ? Number(query.get('page')) : undefined,
      size: query.has('size') ? Number(query.get('size')) : undefined,
    })
    return {
      status: 200,
      message: '대회 목록을 조회했습니다.',
      data: { ...result, races: result.races?.map(openedForMock) },
    }
  }),
]

/** 대회의 키트 옵션 묶음(옵션 이름마다 값 목록). 대회가 없으면 undefined */
function mockKitOptionGroups(raceId: number) {
  const race = findMockRace(raceId)
  if (!race) return undefined
  const shirtSizes = race.detail.courses?.[0]?.tshirtSizeOption ?? []
  const socks = [220, 230, 240, 250, 260, 270, 280].map(String)
  const values = (base: number, list: string[]) =>
    list.map((value, i) => ({ kitOptionId: raceId * 100 + base + i, value, stock: null }))
  return [
    { name: '티셔츠 사이즈', values: values(10, shirtSizes) },
    { name: '양말 사이즈', values: values(20, socks) },
  ]
}

/** 진짜 서버처럼 옵션 이름마다 하나씩, 이 대회의 옵션만 골랐는지 본다 */
function kitOptionsComplete(raceId: number, ids: number[]) {
  const groups = mockKitOptionGroups(raceId) ?? []
  const all = groups.flatMap((group) => group.values.map((v) => v.kitOptionId))
  return (
    ids.every((id) => all.includes(id)) &&
    groups.every((group) => group.values.filter((v) => ids.includes(v.kitOptionId)).length === 1)
  )
}

type DemoParticipation = {
  raceId: number
  raceCourseId: number
  participant: NonNullable<ReturnType<typeof getParticipationApplyMock>['data']>['participant']
  paid: boolean
}

function demoParticipation(cookies: Record<string, string>) {
  return readMockState<DemoParticipation | null>(cookies, 'mockParticipation', null)
}

function demoOrder(state: DemoParticipation) {
  const example = state.paid ? getPayResponseMock() : getCreateResponseMock()
  const race = findMockRace(state.raceId)
  const course = race?.detail.courses?.find((c) => c.raceCourseId === state.raceCourseId)
  const price = course?.price ?? 0
  return {
    ...example.data,
    id: 9001,
    raceId: state.raceId,
    totalAmount: price,
    paymentDueAt: kstMinutesFromNow(10),
    items: (example.data?.items ?? []).map((item) => ({
      ...item,
      id: 9001,
      participationId: 9001,
      raceCourseId: state.raceCourseId,
      itemName: `${race?.detail.title ?? ''} ${course?.name ?? ''}`,
      unitPrice: price,
      amount: price,
    })),
  }
}

const orderHandlers = [
  queueAdmissionHandler,
  http.post('*/api/v1/order/participations', async ({ request }) => {
    const body = (await request.json()) as {
      raceCourseId: number
      participant: DemoParticipation['participant']
    }
    const race =
      getMockRaces().find((r) =>
        r.detail.courses?.some((c) => c.raceCourseId === body.raceCourseId),
      ) ??
      [findMockRace(100)].find((r) =>
        r?.detail.courses?.some((c) => c.raceCourseId === body.raceCourseId),
      )
    if (!race) return undefined
    const state: DemoParticipation = {
      raceId: race.detail.raceId!,
      raceCourseId: body.raceCourseId,
      participant: body.participant,
      paid: false,
    }
    if (issueMockState('mockParticipation', state).length > 3500)
      return HttpResponse.json(
        { status: 400, message: '참가자 정보가 너무 깁니다.', data: null },
        { status: 400 },
      )
    const example = getParticipationApplyMock()
    return HttpResponse.json(
      { ...example, data: { ...example.data, id: 9001, ...state } },
      { headers: { 'Set-Cookie': issueMockState('mockParticipation', state) } },
    )
  }),
  http.get('*/api/v1/order/participations/me', ({ cookies }) => {
    const state = demoParticipation(cookies)
    if (!state) return undefined
    const race = findMockRace(state.raceId)
    const course = race?.detail.courses?.find((c) => c.raceCourseId === state.raceCourseId)
    const example = getFindMyTicketsResponseMock()
    const ticket = {
      ...example.data?.tickets?.[0],
      participationId: 9001,
      raceId: state.raceId,
      raceCourseId: state.raceCourseId,
      raceName: race?.detail.title,
      courseName: course?.name,
      raceDate: race?.detail.raceDate,
      refundDeadline: race?.detail.refundDeadline,
      participantName: state.participant?.name,
      participationType: 'INDIVIDUAL' as const,
      status: state.paid ? ('CONFIRMED' as const) : ('PENDING' as const),
      orderId: state.paid ? 9001 : null,
      orderItemId: state.paid ? 9001 : null,
      orderStatus: state.paid ? ('PAID' as const) : null,
      orderItemStatus: state.paid ? ('PAID' as const) : null,
      partyId: null,
      crewId: null,
      partyStatus: null,
      leaderMemberId: null,
      leaderNickname: null,
    }
    return HttpResponse.json({
      ...example,
      data: { ...example.data, tickets: [ticket, ...(example.data?.tickets ?? [])] },
    })
  }),
  http.get('*/api/v1/order/participations/latest-participant', ({ cookies }) => {
    const state = demoParticipation(cookies)
    if (!state) return undefined
    return HttpResponse.json({ ...getFindLatestParticipantResponseMock(), data: state.participant })
  }),
  http.get('*/api/v1/order/participations/:participationId', ({ cookies, params }) => {
    const state = demoParticipation(cookies)
    if (!state || params.participationId !== '9001') return undefined
    const example = getParticipationMock()
    return HttpResponse.json({
      ...example,
      data: { ...example.data, id: 9001, ...state, status: state.paid ? 'CONFIRMED' : 'PENDING' },
    })
  }),
  http.post('*/api/v1/order/orders', async ({ cookies, request }) => {
    const body = (await request.json().catch(() => ({}))) as { participationId?: number }
    const state = demoParticipation(cookies)
    if (state && body.participationId === 9001)
      return HttpResponse.json({ ...getCreateResponseMock(), data: demoOrder(state) })
    const example = getCreateResponseMock()
    return HttpResponse.json(
      { ...example, data: { ...example.data, paymentDueAt: kstMinutesFromNow(10) } },
      { headers: { 'Set-Cookie': issueMockState('mockOrder', true) } },
    )
  }),
  http.post('*/api/v1/order/cart/checkout', () =>
    HttpResponse.json(getCheckoutResponseMock(), {
      headers: { 'Set-Cookie': issueMockState('mockOrder', true) },
    }),
  ),
  // 장바구니에는 한 종목만 담긴다. 명세 예시는 두 항목이라, 대회 1의 10K(종목 1) 하나만 남겨 돌려준다.
  getFindCartMockHandler(() => {
    const example = getFindCartResponseMock()
    const items = (example.data?.items ?? []).filter((item) => item.raceCourseId === 1)
    return { ...example, data: { ...example.data, items } }
  }),
  getRemoveItemMockHandler(() => {
    const example = getRemoveItemResponseMock()
    return { ...example, data: { ...example.data, items: [] } }
  }),
  // 진짜 서버처럼 예치금(wallet.ts)에서 주문 금액을 뺀다. 모자라면 409 ORDER_INSUFFICIENT_BALANCE + 부족 금액
  http.post('*/api/v1/order/orders/:orderId/payment', async ({ cookies, request, params }) => {
    const state = params.orderId === '9001' ? demoParticipation(cookies) : null
    const paid = getPayResponseMock()
    if (state) paid.data = demoOrder({ ...state, paid: true })
    const body = (await request.json().catch(() => null)) as { kitOptionIds?: number[] } | null
    if (!kitOptionsComplete(paid.data?.raceId ?? 0, body?.kitOptionIds ?? [])) {
      return HttpResponse.json(
        {
          status: 400,
          code: 'ORDER_KIT_OPTION_INVALID',
          message: '키트 옵션을 모두 골라 주세요.',
          data: null,
        },
        { status: 400 },
      )
    }
    const { shortage, next } = payFromMockWallet(paid.data?.totalAmount ?? 0, cookies)
    if (shortage > 0) {
      return HttpResponse.json(
        {
          status: 409,
          code: 'ORDER_INSUFFICIENT_BALANCE',
          message: `예치금이 ${shortage.toLocaleString('ko-KR')}원 부족합니다. 충전한 뒤 결제 기한 안에 다시 결제해주세요.`,
          data: { shortage },
        },
        { status: 409 },
      )
    }
    const headers = new Headers(balanceCookieHeaders(cookies, next))
    headers.append('Set-Cookie', clearMockState('mockOrder'))
    if (state)
      headers.append('Set-Cookie', issueMockState('mockParticipation', { ...state, paid: true }))
    return HttpResponse.json(paid, { headers })
  }),
  http.get('*/api/v1/order/orders/:orderId', ({ cookies, params }) => {
    const state = params.orderId === '9001' ? demoParticipation(cookies) : null
    if (state) return HttpResponse.json({ ...getFindById1ResponseMock(), data: demoOrder(state) })
    if (params.orderId === '9000')
      return HttpResponse.json({
        ...getFindById1ResponseMock(),
        data: {
          ...demoOrder({ raceId: 2, raceCourseId: 11, participant: undefined, paid: true }),
          id: 9000,
        },
      })
    if (!readMockState(cookies, 'mockOrder', false))
      return HttpResponse.json(getFindById1ResponseMock())
    const example = getCreateResponseMock()
    return HttpResponse.json({
      ...example,
      data: { ...example.data, paymentDueAt: kstMinutesFromNow(10) },
    })
  }),
]

/** Idempotency-Key 헤더를 꼭 받는 요청. 백엔드가 이 헤더 없이 오면 400으로 거절한다. */
const IDEMPOTENT_POSTS = [
  '*/api/v1/product/races',
  '*/api/v1/order/orders',
  '*/api/v1/order/cart/checkout',
  '*/api/v1/cash/withdrawals',
]
const IDEMPOTENCY_KEY_MAX = 64

/**
 * 진짜 서버처럼 Idempotency-Key 헤더가 없거나 1~64자가 아니면 400으로 답한다.
 * 헤더가 맞으면 아무것도 돌려주지 않아 다음 핸들러(실제 응답 목)로 넘어간다. 맨 앞에 둔다.
 */
const idempotencyKeyHandlers = IDEMPOTENT_POSTS.map((path) =>
  http.post(path, ({ request }) => {
    const key = request.headers.get('Idempotency-Key')
    if (key === null) {
      return badIdempotencyKey('필수 요청 헤더(Idempotency-Key)가 없습니다.')
    }
    if (key.length < 1 || key.length > IDEMPOTENCY_KEY_MAX) {
      return badIdempotencyKey('Idempotency-Key는 1~64자로 보내주세요.')
    }
  }),
)

function badIdempotencyKey(message: string) {
  return HttpResponse.json(
    { status: 400, code: 'INVALID_REQUEST', message, data: null },
    { status: 400 },
  )
}

/** orval이 서비스별 명세(openapi/*.json)의 응답 예시로 만든 목 */
const generatedHandlers = [
  ...getBukangMemberAPIMock(),
  ...getBukangCashAPIMock(),
  ...getBukangPayoutAPIMock(),
  ...getBukangFileAPIMock(),
  ...getBukangOrderAPIMock(),
  ...getBukangProductAPIMock(),
].sort((a, b) => pathParamCount(a) - pathParamCount(b))

/**
 * 모든 MSW 핸들러 목록. 개발 서버(/api 라우트)와 테스트가 같이 쓴다.
 * 테스트에서 응답을 바꿀 때는 server.use(getXxxMockHandler(응답))로 덮어쓴다.
 */
export const handlers = [
  // 목 파이프라인이 살아있는지 확인하는 용도
  http.get('*/api/health', () => HttpResponse.json({ status: 'ok', mocked: true })),
  ...idempotencyKeyHandlers,
  fileImageHandler,
  ...authHandlers,
  ...meHandlers,
  ...aiHandlers,
  ...boardHandlers,
  ...inquiryHandlers,
  ...partyHandlers,
  ...crewHandlers,
  ...notificationHandlers,
  ...withdrawHandlers,
  ...identityVerificationHandlers,
  ...signupHandlers,
  ...fileUploadHandlers,
  ...recordCertHandlers,
  ...sellerRecordCertHandlers,
  myOrdersHandler,
  ...homeBannerHandlers,
  ...raceHandlers,
  ...queueHandlers,
  ...orderHandlers,
  ...walletHandlers,
  ...sellerKitHandlers,
  ...sellerOrderHandlers,
  ...payoutHandlers,
  ...generatedHandlers,
]
