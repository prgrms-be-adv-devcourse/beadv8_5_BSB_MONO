import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'

import { customFetch } from '@/shared/api'

import { answerMockPass } from './identity-verification'
import { MOCK_LOGGED_IN_COOKIE } from './mock-session'

type RaceRow = {
  raceId: number
  title: string
  minPrice: number
  raceDate: string
  applicationCloseAt: string
  saleStatus: string
  regionSido: string
}
type RacePage = {
  data: { races: RaceRow[]; page: number; size: number; totalElements: number; totalPages: number }
}
const searchRaces = (query = '') =>
  customFetch<RacePage>(`http://localhost/api/v1/product/races${query}`)
const idsOf = (body: RacePage) => body.data.races.map((race) => race.raceId)

/** 체험용 PASS 본인인증을 마친 인증 토큰. 가입 목은 이 토큰에 담긴 이름 · 번호 · 생년월일로 가입시킨다 */
function mockPassToken(name: string, phone: string, birthDate: string): string {
  const verified = answerMockPass({ carrier: 'SKT', name, phone, birthDate }).body.data
  return verified?.verificationToken ?? ''
}

// 생성된 목이 등록됐는지 확인한다 (API_MOCKING=on 개발 서버도 같은 handlers를 쓴다)
describe('생성된 MSW 핸들러', () => {
  it('판매자 대회 등록과 수정 및 판매 상태가 쿠키를 통해 이어진다', async () => {
    const base = 'http://localhost/api/v1/product'
    const body = {
      title: '새 대회',
      location: '서울',
      regionSido: '서울',
      regionSigungu: '송파',
      raceDate: '2027-10-01T09:00:00',
      individualOpenAt: '2027-09-01T09:00:00',
      applicationCloseAt: '2027-09-20T09:00:00',
      refundDeadline: '2027-09-20',
      crewMinCount: 4,
      courses: [{ name: '10K', courseType: 'KM_10', price: 30000, individualQuota: 100 }],
      images: [],
    }
    const created = await fetch(`${base}/races`, {
      method: 'POST',
      headers: { 'content-type': 'application/json', 'Idempotency-Key': 'race-test' },
      body: JSON.stringify(body),
    })
    const id = (await created.json()).data.raceId
    let cookie = created.headers.get('set-cookie')?.split(';')[0] ?? ''
    expect(cookie.length).toBeLessThanOrEqual(3500)
    const updated = await fetch(`${base}/races/${id}`, {
      method: 'PUT',
      headers: { 'content-type': 'application/json', cookie },
      body: JSON.stringify({ ...body, title: '수정한 대회' }),
    })
    cookie = updated.headers.get('set-cookie')?.split(';')[0] ?? ''
    for (const [path, status] of [
      ['open', 'ON_SALE'],
      ['admin/races/ID/stop', 'STOPPED'],
      ['resume', 'ON_SALE'],
      ['cancel', 'CANCELED'],
    ]) {
      const url = path.includes('ID')
        ? `${base}/${path.replace('ID', String(id))}`
        : `${base}/races/${id}/${path}`
      const response = await fetch(url, { method: 'POST', headers: { cookie } })
      expect((await response.json()).data).toMatchObject({ raceId: id, saleStatus: status })
      cookie = response.headers.get('set-cookie')?.split(';')[0] ?? ''
      const detail = await fetch(`${base}/races/${id}`, { headers: { cookie } }).then((r) =>
        r.json(),
      )
      expect(detail.data).toMatchObject({ raceId: id, title: '수정한 대회', saleStatus: status })
      for (const list of ['races/mine', 'admin/races']) {
        const result = await fetch(`${base}/${list}`, { headers: { cookie } }).then((r) => r.json())
        expect(result.data).toContainEqual(
          expect.objectContaining({ raceId: id, title: '수정한 대회', saleStatus: status }),
        )
      }
    }
    expect((await fetch(`${base}/races/${id}`)).status).toBe(404)
  })

  it('기존 대회 판매 중지는 해당 쿠키의 판매자와 관리자 목록에 반영된다', async () => {
    const base = 'http://localhost/api/v1/product'
    const response = await fetch(`${base}/admin/races/2/stop`, { method: 'POST' })
    const cookie = response.headers.get('set-cookie')?.split(';')[0] ?? ''
    for (const path of ['races/mine', 'admin/races']) {
      const result = await fetch(`${base}/${path}`, { headers: { cookie } }).then((r) => r.json())
      expect(result.data).toContainEqual(
        expect.objectContaining({ raceId: 2, saleStatus: 'STOPPED' }),
      )
    }
    const detail = await fetch(`${base}/races/2`, { headers: { cookie } }).then((r) => r.json())
    expect(detail.data.saleStatus).toBe('STOPPED')
  })

  it('신청한 대회와 종목이 결제와 참가권까지 이어진다', async () => {
    const headers = { 'content-type': 'application/json' }
    const applied = await fetch('http://localhost/api/v1/order/participations', {
      method: 'POST',
      headers,
      body: JSON.stringify({
        raceCourseId: 11,
        participant: { name: '테스트' },
        thirdPartyConsent: true,
      }),
    })
    const participation = (await applied.json()).data
    expect(participation).toMatchObject({ raceId: 2, raceCourseId: 11 })
    let cookie = applied.headers
      .getSetCookie()
      .map((v) => v.split(';')[0])
      .join('; ')
    const order = await fetch('http://localhost/api/v1/order/orders', {
      method: 'POST',
      headers: { ...headers, cookie, 'Idempotency-Key': 'test' },
      body: JSON.stringify({ participationId: participation.id }),
    })
    const orderData = (await order.json()).data
    expect(orderData).toMatchObject({ raceId: 2, items: [{ raceCourseId: 11 }] })
    cookie +=
      '; ' +
      order.headers
        .getSetCookie()
        .map((v) => v.split(';')[0])
        .join('; ')
    const detail = await fetch(`http://localhost/api/v1/order/orders/${orderData.id}`, {
      headers: { cookie },
    })
    expect((await detail.json()).data).toMatchObject({ raceId: 2, items: [{ raceCourseId: 11 }] })
    const charge = await fetch('http://localhost/api/v1/cash/charges/confirm', {
      method: 'POST',
      headers: { ...headers, cookie },
      body: JSON.stringify({ paymentKey: 'pk', orderId: 'charge', amount: 50000 }),
    })
    cookie +=
      '; ' +
      charge.headers
        .getSetCookie()
        .map((v) => v.split(';')[0])
        .join('; ')
    const payment = await fetch(`http://localhost/api/v1/order/orders/${orderData.id}/payment`, {
      method: 'POST',
      headers: { ...headers, cookie },
      body: JSON.stringify({ kitOptionIds: [210, 220] }),
    })
    expect(payment.status).toBe(200)
    expect((await payment.json()).data).toMatchObject({
      raceId: 2,
      status: 'PAID',
      items: [{ raceCourseId: 11 }],
    })
    const updated = payment.headers.getSetCookie().find((v) => v.startsWith('mockParticipation='))!
    cookie = cookie.replace(/mockParticipation=[^;]*/, updated.split(';')[0])
    const tickets = await fetch('http://localhost/api/v1/order/participations/me', {
      headers: { cookie },
    }).then((r) => r.json())
    expect(tickets.data.tickets).toContainEqual(
      expect.objectContaining({ raceId: 2, raceCourseId: 11, orderId: orderData.id }),
    )
    const list = await fetch('http://localhost/api/v1/order/orders', { headers: { cookie } }).then(
      (r) => r.json(),
    )
    expect(list.data.orders).toContainEqual(
      expect.objectContaining({
        id: orderData.id,
        status: 'PAID',
        itemName: expect.stringContaining('긍정 하프'),
      }),
    )
  })

  it('문의 변경은 쿠키를 전달한 요청에만 남는다', async () => {
    const created = await fetch('http://localhost/api/v1/inquiry/inquiries', {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ type: 'ETC', title: '새 문의', body: '문의 내용' }),
    })
    const id = (await created.json()).data.id
    const cookie = created.headers.get('set-cookie')?.split(';')[0] ?? ''
    const detail = await fetch(`http://localhost/api/v1/inquiry/inquiries/${id}`, {
      headers: { cookie },
    })
    expect(detail.status).toBe(200)
    expect((await detail.json()).data.title).toBe('새 문의')
    expect((await fetch(`http://localhost/api/v1/inquiry/inquiries/${id}`)).status).toBe(404)
  })

  it('게시글 변경은 쿠키를 전달한 요청에만 남는다', async () => {
    const created = await fetch('http://localhost/api/v1/board/posts', {
      method: 'POST',
      headers: { authorization: 'Bearer test', 'content-type': 'application/json' },
      body: JSON.stringify({ title: '새 글', content: '글 내용' }),
    })
    const id = (await created.json()).data.postId
    const cookie = created.headers.get('set-cookie')?.split(';')[0] ?? ''
    const detail = await fetch(`http://localhost/api/v1/board/posts/${id}`, { headers: { cookie } })
    expect(detail.status).toBe(200)
    expect((await detail.json()).data.title).toBe('새 글')
    expect((await fetch(`http://localhost/api/v1/board/posts/${id}`)).status).toBe(404)
  })
  it('파티 크루는 내 크루 목록과 상세에서 조회된다', async () => {
    const list = await fetch('http://localhost/api/v1/member/crews/me', {
      headers: { cookie: 'mockLoggedIn=1' },
    }).then((r) => r.json())
    expect(list.data.map((crew: { crewId: number }) => crew.crewId)).toContain(7)
    const detail = await fetch('http://localhost/api/v1/member/crews/7').then((r) => r.json())
    expect(detail.data.crewId).toBe(7)
  })

  it('파티의 대회와 종목은 실제 대회 상세에 있다', async () => {
    const party = await fetch('http://localhost/api/v1/order/parties/1').then((r) => r.json())
    const race = await fetch(`http://localhost/api/v1/product/races/${party.data.raceId}`)
    expect(race.status).toBe(200)
    const detail = await race.json()
    expect(
      detail.data.courses.map((course: { raceCourseId: number }) => course.raceCourseId),
    ).toContain(party.data.raceCourseId)
  })

  it('소셜 로그인은 안전한 경로로 돌아가고 재발급할 수 있다', async () => {
    const response = await fetch(
      'http://localhost/api/v1/auth/oauth2/authorize/kakao?next=%2F%2Fevil.example',
      { redirect: 'manual' },
    )
    expect(response.status).toBe(302)
    expect(response.headers.get('location')).toBe('/auth/social/complete?next=%2F')
    const cookie = response.headers
      .getSetCookie()
      .map((value) => value.split(';')[0])
      .join('; ')
    const reissue = await fetch('http://localhost/api/v1/auth/reissue', {
      method: 'POST',
      headers: { cookie },
    })
    expect(reissue.status).toBe(200)
  })

  it('정산 목록의 코드는 상세 조회에 쓸 수 있다', async () => {
    const list = await fetch('http://localhost/api/v1/payout/seller/payouts').then((r) => r.json())
    for (const payout of list.data) {
      const response = await fetch(
        `http://localhost/api/v1/payout/seller/payouts?code=${payout.payoutCode}`,
      )
      expect(response.status).toBe(200)
      expect((await response.json()).data[0].payoutCode).toBe(payout.payoutCode)
    }
  })

  it('시연 회원이 수정한 프로필은 다음 조회에도 남는다', async () => {
    const response = await fetch('http://localhost/api/v1/member/members/me', {
      method: 'PUT',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ nickname: '달리는사람' }),
    })
    const cookie = response.headers
      .getSetCookie()
      .map((value) => value.split(';')[0])
      .join('; ')
    const profile = await fetch('http://localhost/api/v1/member/members/me', {
      headers: { cookie },
    }).then((r) => r.json())
    expect(profile.data.nickname).toBe('달리는사람')
  })

  it('시연 회원은 승인된 판매자다', async () => {
    const response = await fetch('http://localhost/api/v1/member/sellers/me', {
      headers: { cookie: 'mockLoggedIn=1' },
    })
    expect((await response.json()).data.status).toBe('APPROVED')
  })

  it('사진 없는 게시글의 파일 조회는 빈 목록을 돌려준다', async () => {
    const response = await fetch('http://localhost/api/v1/file/files?refType=BoardPost&refId=99999')
    expect((await response.json()).data).toEqual([])
  })

  it('/races/suggestions가 /races/:raceId 핸들러에 가로채이지 않는다', async () => {
    const body = await customFetch<{ message: string }>(
      'http://localhost/api/v1/product/races/suggestions?keyword=서울',
    )
    expect(body.message).toBe('연관검색어를 조회했습니다.')
  })

  it('연관검색어는 검색어가 이름에 든 대회만 돌려준다', async () => {
    const body = await customFetch<{ data: { races: { title: string }[] } }>(
      'http://localhost/api/v1/product/races/suggestions?keyword=제주',
    )
    expect(body.data.races.map((race) => race.title)).toEqual(['제주감귤국제마라톤'])
  })
})

describe('대회 목록 목', () => {
  // 대회 날짜가 "지금"에서 며칠 뒤라 시계를 세워 둔다 (10/16 낮 12시)
  beforeEach(() => {
    vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-10-16T12:00:00+09:00') })
  })
  afterEach(() => {
    vi.useRealTimers()
  })

  it('대회 8개를 마감 임박순으로 돌려준다 (마감된 대회는 맨 뒤)', async () => {
    const body = await searchRaces()

    expect(body.data.totalElements).toBe(8)
    expect(idsOf(body)).toEqual([4, 2, 5, 1, 3, 7, 6, 10])
  })

  it('접수 중 · 마감 임박 · 마감 · 오픈 예정이 섞여 있다', async () => {
    const { data } = await searchRaces()
    const now = Date.now()
    const closeMs = (race: RaceRow) => new Date(`${race.applicationCloseAt}+09:00`).getTime()
    const closingSoon = data.races.filter(
      (r) => closeMs(r) > now && closeMs(r) - now < 3 * 86_400_000,
    )
    const closed = data.races.filter((r) => closeMs(r) <= now)

    expect(closingSoon.map((r) => r.raceId)).toEqual([4, 2])
    expect(closed.map((r) => r.raceId)).toEqual([10])
    expect(data.races.filter((r) => r.saleStatus === 'SCHEDULED').map((r) => r.raceId)).toEqual([7])
  })

  it('RACE_DATE는 대회일이 빠른 순이다', async () => {
    const body = await searchRaces('?sort=RACE_DATE')

    expect(idsOf(body)).toEqual([10, 2, 1, 5, 3, 7, 4, 6])
  })

  it('LATEST는 최근에 등록한 대회부터 돌려준다', async () => {
    const body = await searchRaces('?sort=LATEST')

    expect(idsOf(body)).toEqual([7, 6, 5, 3, 1, 2, 4, 10])
  })

  it('PRICE는 최저 참가비가 낮은 순이다', async () => {
    const prices = (await searchRaces('?sort=PRICE')).data.races.map((race) => race.minPrice)

    expect(prices).toEqual([...prices].sort((a, b) => a - b))
    expect(prices[0]).toBe(30000)
  })

  it('keyword는 이름이나 지역에 든 대회만 남긴다', async () => {
    expect(idsOf(await searchRaces(`?keyword=${encodeURIComponent('쿠키')}`))).toEqual([1])
    const busan = await searchRaces(`?keyword=${encodeURIComponent('부산')}`)
    expect(idsOf(busan)).toEqual([5])
    expect(busan.data.totalElements).toBe(1)
    expect(idsOf(await searchRaces(`?keyword=${encodeURIComponent('없는대회')}`))).toEqual([])
  })

  it('page · size로 자르고 totalElements · totalPages를 계산한다', async () => {
    const first = await searchRaces('?size=3&page=0')
    const last = await searchRaces('?size=3&page=2')

    expect(idsOf(first)).toEqual([4, 2, 5])
    expect(first.data).toMatchObject({ page: 0, size: 3, totalElements: 8, totalPages: 3 })
    expect(idsOf(last)).toEqual([6, 10])
    expect((await searchRaces('?size=3&page=5')).data.races).toEqual([])
  })

  it('오픈 예정 대회는 오픈 시각을 앞당기지 않는다', async () => {
    const { data } = await searchRaces()
    const upcoming = data.races.find((race) => race.raceId === 7) as RaceRow & {
      individualOpenAt: string
    }

    expect(new Date(`${upcoming.individualOpenAt}+09:00`).getTime()).toBeGreaterThan(Date.now())
  })
})

describe('대회 상세 목', () => {
  it('비슷한 대회는 현재 대회를 제외하고 최대 네 개를 돌려준다', async () => {
    const response = await fetch('http://localhost/api/v1/product/races/1/similar')
    expect(response.status).toBe(200)
    const body = await response.json()
    expect(body.data).toHaveLength(4)
    expect(body.data.map((race: RaceRow) => race.raceId)).not.toContain(1)
  })

  it('목록의 모든 대회가 상세로 열리고 종목이 있다', async () => {
    for (const raceId of [1, 2, 3, 4, 5, 6, 7, 10]) {
      const body = await customFetch<{
        data: { raceId: number; courses: { raceCourseId: number }[] }
      }>(`http://localhost/api/v1/product/races/${raceId}`)

      expect(body.data.raceId).toBe(raceId)
      expect(body.data.courses.length).toBeGreaterThan(0)
    }
  })

  it('없는 대회는 404, 숫자가 아니면 400이다', async () => {
    const missing = await fetch('http://localhost/api/v1/product/races/999')
    const invalid = await fetch('http://localhost/api/v1/product/races/abc')

    expect(missing.status).toBe(404)
    expect(invalid.status).toBe(400)
  })

  it('종목 이미지는 대회마다 다른 파일이다', async () => {
    const urlOf = async (courseId: number) =>
      (
        await customFetch<{ data: { url: string }[] }>(
          `http://localhost/api/v1/file/files?refType=RaceCourse&refId=${courseId}`,
        )
      ).data[0]?.url

    expect(await urlOf(1)).toBe('/mock/races/cookierun.webp')
    expect(await urlOf(11)).toBe('/mock/races/youth10k.webp')
  })
})

// 가짜 응답 모드에서 로그인 상태를 진짜처럼(Refresh Token 쿠키로) 흉내 내는지 확인한다.
// Node의 MSW는 응답 쿠키를 저장하지 않으므로, 브라우저처럼 받은 쿠키를 다음 요청에 직접 붙인다.
describe('인증 목', () => {
  const post = (path: string, cookie?: string) =>
    fetch(`http://localhost/api/v1/auth/${path}`, {
      method: 'POST',
      headers: cookie ? { Cookie: cookie } : {},
    })
  /** Set-Cookie에서 "이름=값"만 꺼낸다 (브라우저가 다음 요청에 붙이는 모양) */
  const cookieOf = (response: Response) => response.headers.get('set-cookie')?.split(';')[0] ?? ''
  const accessTokenOf = async (response: Response) =>
    ((await response.json()) as { data: { accessToken: string } }).data.accessToken

  it('쿠키 없이 재발급하면 401이다', async () => {
    expect((await post('reissue')).status).toBe(401)
  })

  it('로그인하면 진짜처럼 httpOnly Refresh Token 쿠키를 심는다', async () => {
    const login = await fetch('http://localhost/api/v1/auth/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ email: 'runner1@crewrun.com', password: 'password1' }),
    })

    const setCookie = login.headers.get('set-cookie') ?? ''
    expect(setCookie).toMatch(/^mockRefreshToken=mock-refresh-/)
    expect(setCookie).toContain('Path=/api/v1/auth')
    expect(setCookie).toContain('HttpOnly')
    expect(setCookie).toContain('SameSite=Lax')
  })

  it('로그인 쿠키로 재발급하면 매번 새 Access Token과 새 쿠키를 준다', async () => {
    const login = await fetch('http://localhost/api/v1/auth/login', { method: 'POST' })

    const first = await post('reissue', cookieOf(login))
    const second = await post('reissue', cookieOf(first))

    expect(first.status).toBe(200)
    expect(second.status).toBe(200)
    expect(cookieOf(first)).not.toBe(cookieOf(login))
    expect(await accessTokenOf(first)).not.toBe(await accessTokenOf(second))
  })

  it('MOCK_LOGGED_IN_COOKIE를 붙이면 로그인된 채로 재발급할 수 있다', async () => {
    expect((await post('reissue', MOCK_LOGGED_IN_COOKIE)).status).toBe(200)
  })

  it('로그아웃하면 Max-Age=0으로 쿠키를 지운다', async () => {
    const logout = await post('logout', MOCK_LOGGED_IN_COOKIE)

    expect(logout.headers.get('set-cookie')).toMatch(
      /^mockRefreshToken=; Max-Age=0;.*Path=\/api\/v1\/auth/,
    )
  })
})

// 가짜 응답 모드에서 차례 기다리기(M05-Q1) → 내 차례(M05-Q2)를 볼 수 있게 대기열 순서를 흉내 내는지 확인한다.
let queueTestCookie = ''
const queueFetch = async <T>(url: string, options: RequestInit = {}): Promise<T> => {
  const headers = new Headers(options.headers)
  if (queueTestCookie) headers.set('cookie', queueTestCookie)
  const response = await fetch(url, { ...options, headers })
  const cookie = response.headers.get('set-cookie')
  if (cookie) queueTestCookie = cookie.split(';')[0]
  if (!response.ok) throw { status: response.status }
  return response.json()
}

describe('대기열 입장 목', () => {
  beforeEach(() => {
    queueTestCookie = ''
  })
  const ask = async () =>
    (
      await queueFetch<{ data: { admitted: boolean; remainingSeconds: number } }>(
        'http://localhost/api/v1/order/queue/admission?raceId=1&raceCourseId=1',
      )
    ).data

  it('두 번은 기다리는 중으로 답하고, 세 번째에 입장해 10분 남았다고 답한다', async () => {
    expect((await ask()).admitted).toBe(false)
    expect((await ask()).admitted).toBe(false)
    const admitted = await ask()
    expect(admitted.admitted).toBe(true)
    expect(admitted.remainingSeconds).toBeGreaterThan(590)
    expect(admitted.remainingSeconds).toBeLessThanOrEqual(600)
  })
})

// 대기열 줄서기 목: 등록 → 순번이 줄어듦 → 차례 → 입장 확인 흐름이 한 번에 돌아가는지 확인한다.
describe('대기열 줄서기 목', () => {
  beforeEach(() => {
    queueTestCookie = ''
  })
  type Status = { data: { myRank: number; ahead: number; canEnter: boolean } }
  const base = 'http://localhost/api/v1/queue'
  const register = () =>
    queueFetch<Status>(base, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ raceId: 1, raceCourseId: 1 }),
    })
  const poll = () => queueFetch<Status>(`${base}/races/1/racecourses/1`)

  it('등록하면 순번을 주고, 물을 때마다 줄다가 차례가 오면 바로 입장 확인이 통과한다', async () => {
    expect((await register()).data).toMatchObject({ myRank: 3, ahead: 2, canEnter: false })
    expect((await poll()).data).toMatchObject({ ahead: 1, canEnter: false })
    expect((await poll()).data).toMatchObject({ ahead: 0, canEnter: false })
    expect((await poll()).data.canEnter).toBe(true)

    const admission = await queueFetch<{ data: { admitted: boolean } }>(
      'http://localhost/api/v1/order/queue/admission?raceId=1&raceCourseId=1',
    )
    expect(admission.data.admitted).toBe(true)
  })

  it('줄을 서지 않고 순번을 물으면 404, 입장 중에 다시 등록하면 409다', async () => {
    await expect(poll()).rejects.toMatchObject({ status: 404 })

    await register()
    await poll()
    await poll()
    await poll()
    await queueFetch('http://localhost/api/v1/order/queue/admission?raceId=1&raceCourseId=1')
    await expect(register()).rejects.toMatchObject({ status: 409 })
  })

  it('입장을 해제하면 다시 줄을 새로 설 수 있고, 입장 중이 아니어도 200이다', async () => {
    const release = () => queueFetch(`${base}/races/1/racecourses/1/active`, { method: 'DELETE' })
    await register()
    await poll()
    await poll()
    await poll()
    await queueFetch('http://localhost/api/v1/order/queue/admission?raceId=1&raceCourseId=1')
    await expect(register()).rejects.toMatchObject({ status: 409 })

    await release()
    await release()
    expect((await register()).data).toMatchObject({ myRank: 3, canEnter: false })
    await expect(
      queueFetch(`${base}/parties/races/1/racecourses/1/active`, { method: 'DELETE' }),
    ).resolves.toMatchObject({ status: 200 })
  })
})

// 서버(proxy.ts)가 화면 요청에서 로그인 여부를 알 수 있게, 가짜 로그인이 Path=/ 표시 쿠키를 같이 심고 지우는지 확인한다.
describe('가짜 로그인 표시 쿠키', () => {
  const call = (path: string, cookie?: string) =>
    fetch(`http://localhost/api/v1/auth/${path}`, {
      method: 'POST',
      headers: cookie ? { cookie } : undefined,
    })
  const cookiesOf = (response: Response) => response.headers.getSetCookie()

  it('로그인하면 Refresh Token 쿠키와 Path=/ 표시 쿠키를 함께 심는다', async () => {
    const cookies = cookiesOf(await call('login'))
    expect(cookies.some((c) => /^mockRefreshToken=.*Path=\/api\/v1\/auth/.test(c))).toBe(true)
    expect(cookies.some((c) => /^mockLoggedIn=1;.*Path=\/;/.test(c))).toBe(true)
  })

  it('로그아웃하면 두 쿠키를 모두 지운다', async () => {
    const cookies = cookiesOf(await call('logout', MOCK_LOGGED_IN_COOKIE))
    expect(cookies.some((c) => /^mockRefreshToken=; Max-Age=0/.test(c))).toBe(true)
    expect(cookies.some((c) => /^mockLoggedIn=; Max-Age=0/.test(c))).toBe(true)
  })

  // 탈퇴하면 문서를 새로 불러 완료 화면으로 간다. 쿠키가 남으면 새로 불러올 때 다시 로그인된다.
  it('탈퇴하면 로그아웃처럼 두 쿠키를 모두 지운다', async () => {
    const response = await fetch('http://localhost/api/v1/member/members/me', {
      method: 'DELETE',
      headers: { cookie: MOCK_LOGGED_IN_COOKIE },
    })
    const cookies = cookiesOf(response)
    expect(cookies.some((c) => /^mockRefreshToken=; Max-Age=0/.test(c))).toBe(true)
    expect(cookies.some((c) => /^mockLoggedIn=; Max-Age=0/.test(c))).toBe(true)
  })
})

// 방금 가입한 회원은 프로필만 있고 참가권 · 예치금 · 알림이 비어 있고, 시연용 기존 회원(runner1)은 예시 데이터를 보는지 확인한다.
// 가짜 API는 서버 메모리가 아니라 쿠키로 둘을 가른다(mock-member.ts).
describe('방금 가입한 회원과 시연용 기존 회원', () => {
  const JOIN = {
    email: 'newbie@example.com',
    password: 'password1234',
    name: '박새내',
    nickname: '새내기',
    phone: '010-2222-3333',
    birthDate: '2000-01-02',
    agreedTerms: ['SERVICE', 'PRIVACY', 'AGE_OVER_14'],
    verificationToken: mockPassToken('박새내', '010-2222-3333', '2000-01-02'),
  }
  const json = (path: string, body: unknown, cookie?: string) =>
    fetch(`http://localhost${path}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', ...(cookie ? { Cookie: cookie } : {}) },
      body: JSON.stringify(body),
    })
  const get = (path: string, cookie?: string) =>
    fetch(`http://localhost${path}`, { headers: cookie ? { Cookie: cookie } : {} }).then(
      (response) => response.json() as Promise<{ data: Record<string, unknown> & unknown[] }>,
    )
  const pair = (response: Response, name: string) =>
    response.headers
      .getSetCookie()
      .find((c) => c.startsWith(`${name}=`))
      ?.split(';')[0]

  /** 가입 → 같은 이메일로 로그인해서 받은 방금 가입한 회원의 쿠키 */
  async function signUpAndLogin() {
    const joined = await json('/api/v1/auth/join', JOIN)
    const login = await json(
      '/api/v1/auth/login',
      { email: JOIN.email, password: JOIN.password },
      pair(joined, 'mockJoined'),
    )
    return { joined, login, cookie: pair(login, 'mockMember') ?? '' }
  }

  it('가입하면 프로필을 쿠키에 담고, 같은 이메일로 로그인하면 방금 가입한 회원이 된다', async () => {
    const { joined, login, cookie } = await signUpAndLogin()

    expect(pair(joined, 'mockJoined')).toBeDefined()
    expect(cookie).toMatch(/^mockMember=/)
    const body = (await login.json()) as { data: { member: { nickname: string; email: string } } }
    expect(body.data.member).toMatchObject({ nickname: '새내기', email: JOIN.email })
  })

  it('방금 가입한 회원은 가입 때 넣은 정보를 보고, 참가권 · 예치금 · 알림이 비어 있다', async () => {
    const { cookie } = await signUpAndLogin()

    const me = await get('/api/v1/member/members/me', cookie)
    expect(me.data).toMatchObject({
      email: JOIN.email,
      name: '박새내',
      nickname: '새내기',
      phone: '010-2222-3333',
      birthDate: '2000-01-02',
    })
    const orders = await get('/api/v1/order/orders?page=0&size=100', cookie)
    expect(orders.data.orders).toEqual([])
    const balance = await get('/api/v1/cash/wallets/balance', cookie)
    expect(balance.data.balance).toBe(0)
    const notices = await get('/api/v1/notification/notifications', cookie)
    expect(notices.data).toEqual([])
  })

  it('시연용 기존 회원(쿠키 없음, runner1 로그인)은 예시 데이터를 본다', async () => {
    const me = await get('/api/v1/member/members/me')
    expect(me.data).toMatchObject({ email: 'runner1@crewrun.com', nickname: '러너1' })
    const orders = await get('/api/v1/order/orders?page=0&size=100')
    expect((orders.data.orders as unknown[]).length).toBeGreaterThan(0)
    const balance = await get('/api/v1/cash/wallets/balance')
    expect(balance.data.balance).toBe(5000)
    const notices = await get('/api/v1/notification/notifications')
    expect(notices.data).toHaveLength(4)
    for (const notice of notices.data as { kind: string; sentAt: string; group: string }[]) {
      expect(notice.kind).toMatch(/^[A-Z_]+$/)
      expect(notice.sentAt).toMatch(/\+09:00$/)
      expect(['today', 'earlier']).toContain(notice.group)
    }

    // 방금 가입한 회원의 쿠키가 남아 있어도 runner1로 로그인하면 지운다
    const { joined } = await signUpAndLogin()
    const login = await json(
      '/api/v1/auth/login',
      { email: 'runner1@crewrun.com', password: 'password1' },
      pair(joined, 'mockJoined'),
    )
    expect(login.headers.getSetCookie().some((c) => /^mockMember=; Max-Age=0/.test(c))).toBe(true)
  })

  it('로그아웃하면 방금 가입한 회원 쿠키도 지운다', async () => {
    const logout = await json('/api/v1/auth/logout', {})
    expect(logout.headers.getSetCookie().some((c) => /^mockMember=; Max-Age=0/.test(c))).toBe(true)
  })

  it('방금 가입한 회원은 정보를 고치면 다음 조회부터 고친 값이 보인다', async () => {
    const { cookie } = await signUpAndLogin()
    const modified = await fetch('http://localhost/api/v1/member/members/me', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json', Cookie: cookie },
      body: JSON.stringify({ nickname: '새내기2' }),
    })
    const next = pair(modified, 'mockMember') ?? ''
    expect(((await modified.json()) as { data: { nickname: string } }).data.nickname).toBe(
      '새내기2',
    )
    expect((await get('/api/v1/member/members/me', next)).data.nickname).toBe('새내기2')
  })
})

// 코드리뷰 재현: 새 회원끼리 잔액을 함께 쓰거나, 정보를 고친 뒤 다시 로그인하면 고친 값이 사라지던 경우.
// 브라우저 쿠키 저장소를 흉내 내는 jar를 브라우저마다 하나씩 둔다.
describe('새 회원 쿠키 저장소가 둘일 때', () => {
  function browser() {
    const jar = new Map<string, string>()
    const cookie = () => [...jar].map(([name, value]) => `${name}=${value}`).join('; ')
    const absorb = (response: Response) => {
      for (const line of response.headers.getSetCookie()) {
        const [pair, ...attributes] = line.split(';')
        const [name, value] = pair.split('=')
        if (attributes.some((a) => a.trim() === 'Max-Age=0')) jar.delete(name)
        else jar.set(name, value)
      }
      return response
    }
    const call = async (
      method: string,
      path: string,
      body?: unknown,
      headers: Record<string, string> = {},
    ) =>
      absorb(
        await fetch(`http://localhost${path}`, {
          method,
          headers: { 'Content-Type': 'application/json', Cookie: cookie(), ...headers },
          body: body === undefined ? undefined : JSON.stringify(body),
        }),
      )
    const data = async (
      method: string,
      path: string,
      body?: unknown,
      headers?: Record<string, string>,
    ) =>
      (
        (await call(method, path, body, headers)).json() as Promise<{
          data: Record<string, unknown>
        }>
      ).then((json) => json.data)
    return { call, data }
  }
  const join = (email: string, nickname: string) => ({
    email,
    password: 'password1234',
    name: '박새내',
    nickname,
    phone: '010-2222-3333',
    birthDate: '2000-01-02',
    agreedTerms: ['SERVICE', 'PRIVACY', 'AGE_OVER_14'],
    verificationToken: mockPassToken('박새내', '010-2222-3333', '2000-01-02'),
  })
  async function signUp(b: ReturnType<typeof browser>, email: string, nickname: string) {
    await b.call('POST', '/api/v1/auth/join', join(email, nickname))
    await b.call('POST', '/api/v1/auth/login', { email, password: 'password1234' })
  }

  it('지갑 잔액과 충전·환급 멱등 기록은 브라우저 쿠키로 이어지고 분리된다', async () => {
    const a = browser()
    const b = browser()
    const charge = { paymentKey: 'pk', orderId: 'wallet-order', amount: 50_000 }
    expect((await a.data('POST', '/api/v1/cash/charges/confirm', charge)).balance).toBe(55_000)
    expect((await a.data('POST', '/api/v1/cash/charges/confirm', charge)).balance).toBe(55_000)
    expect((await b.data('GET', '/api/v1/cash/wallets/balance')).balance).toBe(5_000)
    const headers = { 'Idempotency-Key': 'wallet-refund' }
    expect((await a.data('POST', '/api/v1/cash/withdrawals', {}, headers)).withdrawnAmount).toBe(
      55_000,
    )
    expect((await a.data('POST', '/api/v1/cash/withdrawals', {}, headers)).withdrawnAmount).toBe(
      55_000,
    )
    expect((await b.data('POST', '/api/v1/cash/withdrawals', {}, headers)).withdrawnAmount).toBe(
      5_000,
    )
    await a.call('POST', '/api/v1/auth/logout')
    expect((await a.data('GET', '/api/v1/cash/wallets/balance')).balance).toBe(5_000)
  })

  it('지갑 쿠키는 크기 제한을 지키며 가입 시 초기화된다', async () => {
    const a = browser()
    for (let i = 0; i < 40; i++) {
      const response = await a.call('POST', '/api/v1/cash/charges/confirm', {
        paymentKey: 'pk',
        orderId: `${i}-${'x'.repeat(200)}`,
        amount: 10_000,
      })
      expect(response.headers.getSetCookie()[0].length).toBeLessThanOrEqual(3500)
    }
    expect((await a.data('GET', '/api/v1/cash/wallets/balance')).balance).toBe(405_000)
    await signUp(a, 'limit@example.com', '제한')
    expect((await a.data('GET', '/api/v1/cash/wallets/balance')).balance).toBe(0)
  })

  it('한 새 회원이 충전해도 다른 새 회원의 잔액은 0원이다', async () => {
    const a = browser()
    const b = browser()
    await signUp(a, 'a@example.com', '에이')
    expect((await a.data('GET', '/api/v1/cash/wallets/balance')).balance).toBe(0)

    const charge = await a.data('POST', '/api/v1/cash/charges/confirm', {
      paymentKey: 'pk',
      orderId: 'order-a',
      amount: 50_000,
    })
    expect(charge.balance).toBe(50_000)
    expect((await a.data('GET', '/api/v1/cash/wallets/balance')).balance).toBe(50_000)

    await signUp(b, 'b@example.com', '비')
    expect((await b.data('GET', '/api/v1/cash/wallets/balance')).balance).toBe(0)
    // 시연용 기존 회원(쿠키 없음)의 잔액에도 영향이 없다
    expect((await browser().data('GET', '/api/v1/cash/wallets/balance')).balance).toBe(5000)
  })

  it('새 회원의 결제와 환급은 자기 잔액만 줄인다', async () => {
    const a = browser()
    await signUp(a, 'c@example.com', '씨')
    await a.call('POST', '/api/v1/cash/charges/confirm', {
      paymentKey: 'pk',
      orderId: 'order-c',
      amount: 60_000,
    })
    const pay = await a.call('POST', '/api/v1/order/orders/1/payment', { kitOptionIds: [110, 120] })
    expect(pay.status).toBe(200)
    expect((await a.data('GET', '/api/v1/cash/wallets/balance')).balance).toBe(10_000)

    const refund = await a.data(
      'POST',
      '/api/v1/cash/withdrawals',
      {},
      { 'Idempotency-Key': 'k-c' },
    )
    expect(refund.withdrawnAmount).toBe(10_000)
    expect((await a.data('GET', '/api/v1/cash/wallets/balance')).balance).toBe(0)
  })

  it('키트 옵션이 있는 대회는 옵션 이름마다 하나씩 보내지 않으면 결제가 400이고 예치금은 그대로다', async () => {
    const a = browser()
    await signUp(a, 'k@example.com', '케이')
    await a.call('POST', '/api/v1/cash/charges/confirm', {
      paymentKey: 'pk',
      orderId: 'order-k',
      amount: 60_000,
    })
    const pay = (body?: unknown) => a.call('POST', '/api/v1/order/orders/1/payment', body)

    expect((await pay()).status).toBe(400)
    // 티셔츠만 고르고 양말을 빠뜨림 · 같은 이름에서 둘을 고름 · 이 대회에 없는 옵션
    expect((await pay({ kitOptionIds: [110] })).status).toBe(400)
    expect((await pay({ kitOptionIds: [110, 111, 120] })).status).toBe(400)
    expect((await pay({ kitOptionIds: [110, 120, 999] })).status).toBe(400)
    expect((await a.data('GET', '/api/v1/cash/wallets/balance')).balance).toBe(60_000)
    expect((await pay({ kitOptionIds: [110, 120] })).status).toBe(200)
  })

  it('정보를 고친 뒤 로그아웃하고 다시 로그인해도 고친 값이 남는다', async () => {
    const a = browser()
    await signUp(a, 'd@example.com', 'original')
    const edited = await a.data('PUT', '/api/v1/member/members/me', { nickname: 'edited' })
    expect(edited.nickname).toBe('edited')

    await a.call('POST', '/api/v1/auth/logout')
    const login = await a.data('POST', '/api/v1/auth/login', {
      email: 'd@example.com',
      password: 'password1234',
    })
    expect((login.member as { nickname: string }).nickname).toBe('edited')
    expect((await a.data('GET', '/api/v1/member/members/me')).nickname).toBe('edited')
  })
})

describe('체험용 PASS 본인인증 목', () => {
  const post = (path: string, body: unknown) =>
    fetch(`http://localhost${path}`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body),
    })

  it('입력한 이름 · 생년월일 · 휴대폰 번호를 확인된 정보로 돌려준다', async () => {
    const res = await post('/api/v1/auth/identity-verifications/pass', {
      carrier: 'KT',
      name: '김러너',
      birthDate: '1995-04-12',
      phone: '010-1234-5678',
    })
    expect(res.status).toBe(200)
    const body = (await res.json()) as { data: Record<string, unknown> }
    expect(body.data).toMatchObject({
      name: '김러너',
      birthDate: '1995-04-12',
      phone: '010-1234-5678',
      verificationToken: expect.stringMatching(/^mock-verification\./),
    })
  })

  it('통신사를 고르지 않았으면 400이다', async () => {
    const res = await post('/api/v1/auth/identity-verifications/pass', {
      name: '김러너',
      birthDate: '1995-04-12',
      phone: '010-1234-5678',
    })
    expect(res.status).toBe(400)
  })

  it('가입 요청에 인증 토큰이 없으면 400 AUTH_VERIFICATION_REQUIRED, 있으면 그 정보로 가입한다', async () => {
    const join = {
      email: 'verify@example.com',
      password: 'password1234',
      nickname: '새내기',
      agreedTerms: ['SERVICE', 'PRIVACY', 'AGE_OVER_14'],
    }
    const without = await post('/api/v1/auth/join', join)
    expect(without.status).toBe(400)
    expect(((await without.json()) as { code: string }).code).toBe('AUTH_VERIFICATION_REQUIRED')

    const ok = await post('/api/v1/auth/join', {
      ...join,
      verificationToken: mockPassToken('박새내', '010-2222-3333', '2000-01-02'),
    })
    expect(ok.status).toBe(201)
  })
})

describe('알림 읽음 목', () => {
  const post = (path: string) => fetch(`http://localhost${path}`, { method: 'POST' })

  it('내 알림 하나를 읽음으로 바꾸면 200, 없는 알림이면 404 NOTIFICATION_NOT_FOUND이다', async () => {
    const ok = await post('/api/v1/notification/notifications/n1/read')
    expect(ok.status).toBe(200)

    const missing = await post('/api/v1/notification/notifications/999/read')
    expect(missing.status).toBe(404)
    expect((await missing.json()).code).toBe('NOTIFICATION_NOT_FOUND')
  })

  it('읽은 알림은 쿠키에 남아 다시 불러와도 읽음으로 온다', async () => {
    const res = await post('/api/v1/notification/notifications/n1/read')
    const cookie = (res.headers.get('set-cookie') ?? '').split(';')[0]
    const list = await fetch('http://localhost/api/v1/notification/notifications', {
      headers: { Cookie: cookie },
    }).then((r) => r.json())
    const n1 = (list.data as { id: string; unread: boolean }[]).find((n) => n.id === 'n1')
    expect(n1?.unread).toBe(false)
  })

  it('모두 읽음은 200이다', async () => {
    const res = await post('/api/v1/notification/notifications/read-all')
    expect(res.status).toBe(200)
  })
})

describe('AI 추천 대회(검색어) 목', () => {
  it('/races/recommendations가 /races/:raceId 핸들러에 가로채이지 않는다', async () => {
    const body = await customFetch<{ data: { raceId: number }[] }>(
      'http://localhost/api/v1/product/races/recommendations?keyword=서울',
    )
    expect(Array.isArray(body.data)).toBe(true)
    expect(body.data.length).toBeGreaterThan(0)
  })

  it('검색어가 2글자보다 짧으면 빈 목록', async () => {
    const body = await customFetch<{ data: unknown[] }>(
      'http://localhost/api/v1/product/races/recommendations?keyword=서',
    )
    expect(body.data).toEqual([])
  })
})

describe('홈 배너 목', () => {
  type Ids = {
    data: { raceId: number; visible?: boolean; hiddenReason?: string; hiddenReasonLabel?: string }[]
  }
  const put = (raceIds: unknown) =>
    customFetch<Ids>('http://localhost/api/v1/product/admin/banners', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ raceIds }),
    })
  const ids = (body: Ids) => body.data.map((race) => race.raceId)
  let initial: number[] = []
  beforeEach(async () => {
    initial = ids(await customFetch<Ids>('http://localhost/api/v1/product/admin/banners'))
  })
  afterEach(async () => {
    await put(initial)
  })

  it('저장한 순서대로 관리자 목록과 공개 배너가 바뀐다', async () => {
    const saved = await put([3, 5])
    expect(ids(saved)).toEqual([3, 5])
    expect(saved.data.map((race) => (race as { displayOrder?: number }).displayOrder)).toEqual([
      0, 1,
    ])
    const pub = await customFetch<Ids>('http://localhost/api/v1/product/banners')
    expect(ids(pub)).toEqual([3, 5])
  })

  it('공개 배너에서는 접수가 끝난 대회를 빼고, 관리자 목록에는 안 보임으로 남긴다', async () => {
    // 가짜 대회 10(춘천마라톤)은 접수 마감이 어제다
    const admin = await put([10, 3])
    const closed = admin.data.find((race) => race.raceId === 10)
    expect(closed).toMatchObject({
      visible: false,
      hiddenReason: 'APPLICATION_CLOSED',
      hiddenReasonLabel: '접수 마감',
    })
    const pub = await customFetch<Ids>('http://localhost/api/v1/product/banners')
    expect(ids(pub)).toEqual([3])
  })

  it('6개 이상 · 겹침은 400, 없는 대회는 404다', async () => {
    await expect(put([1, 2, 3, 4, 5, 6])).rejects.toMatchObject({ status: 400 })
    await expect(put([1, 1])).rejects.toMatchObject({ status: 400 })
    await expect(put([999])).rejects.toMatchObject({ status: 404 })
  })
})

describe('업로드 번호 쿠키', () => {
  it('업로드 번호는 쿠키를 전달한 브라우저에서 이어진다', async () => {
    const first = await fetch('http://localhost/api/v1/file/files', { method: 'POST' })
    const firstBody = await first.json()
    const cookie = first.headers
      .getSetCookie()
      .map((value) => value.split(';')[0])
      .join('; ')
    const second = await fetch('http://localhost/api/v1/file/files', {
      method: 'POST',
      headers: { cookie },
    })
    expect((await second.json()).data.fileId).toBe(firstBody.data.fileId + 1)
    // 쿠키 없는 요청도 앞서 준 번호와 겹치지 않는다
    const separate = await fetch('http://localhost/api/v1/file/files', { method: 'POST' })
    expect((await separate.json()).data.fileId).toBeGreaterThan(firstBody.data.fileId + 1)
  })
})

describe('기록증 제출 번호 쿠키', () => {
  it('제출 번호는 쿠키를 전달한 브라우저에서만 이어진다', async () => {
    const submit = (cookie = '') =>
      fetch('http://localhost/api/v1/member/record-certs', {
        method: 'POST',
        headers: { 'content-type': 'application/json', cookie },
        body: JSON.stringify({
          netTimeSeconds: 1,
          raceDate: '2026-01-01',
          courseClass: 'TEN_K',
          fileId: 1,
          roi: {},
        }),
      })
    const first = await submit()
    const id = (await first.json()).data.submissionId
    const cookie = first.headers
      .getSetCookie()
      .map((value) => value.split(';')[0])
      .join('; ')
    expect((await (await submit(cookie)).json()).data.submissionId).toBe(id + 1)
    expect((await (await submit()).json()).data.submissionId).toBe(id)
  })
})

describe('목 상태 쿠키', () => {
  it('키트 발송은 쿠키를 전달한 요청에서만 유지된다', async () => {
    const url = 'http://localhost/api/v1/order/seller/kits'
    const sent = await fetch(`${url}/101/shipment`, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ carrier: '택배', trackingNumber: '123' }),
    })
    const cookie = sent.headers.get('set-cookie')?.split(';')[0] ?? ''
    const list = async (cookie: string) =>
      (await (await fetch(url, { headers: { cookie } })).json()).data.kits.find(
        (kit: { orderItemId: number }) => kit.orderItemId === 101,
      )
    expect((await list(cookie)).kitDeliveryStatus).toBe('SHIPPING')
    expect((await list('')).kitDeliveryStatus).toBe('PREPARING')
  })

  it('대기열 순번은 쿠키를 전달한 요청에서만 이어진다', async () => {
    const url = 'http://localhost/api/v1/queue'
    const registered = await fetch(url, {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ raceId: 1, raceCourseId: 1 }),
    })
    const cookie = registered.headers.get('set-cookie')?.split(';')[0] ?? ''
    const path = `${url}/races/1/racecourses/1`
    expect((await (await fetch(path, { headers: { cookie } })).json()).data.ahead).toBe(1)
    expect((await fetch(path)).status).toBe(404)
  })

  it('주문 결제 대기는 쿠키를 전달한 요청에서만 유지된다', async () => {
    const url = 'http://localhost/api/v1/order/orders'
    const created = await fetch(url, { method: 'POST', headers: { 'Idempotency-Key': 'test' } })
    const cookie = created.headers.get('set-cookie')?.split(';')[0] ?? ''
    const pending = await (await fetch(`${url}/1`, { headers: { cookie } })).json()
    const initial = await (await fetch(`${url}/1`)).json()
    expect(pending.data.status).not.toBe(initial.data.status)
  })
})

describe('만든 파티 쿠키', () => {
  it('파티를 만들면 고른 크루 · 대회 · 종목이 쿠키를 전달한 상세 조회에 그대로 나온다', async () => {
    const created = await fetch('http://localhost/api/v1/order/parties', {
      method: 'POST',
      headers: { 'content-type': 'application/json' },
      body: JSON.stringify({ crewId: 7, raceCourseId: 21, thirdPartyConsent: true }),
    })
    const party = (await created.json()).data.party
    expect(party).toMatchObject({ crewId: 7, raceId: 3, raceCourseId: 21 })
    const cookie = created.headers.get('set-cookie')?.split(';')[0] ?? ''

    const detail = await fetch(`http://localhost/api/v1/order/parties/${party.id}`, {
      headers: { cookie },
    }).then((r) => r.json())
    expect(detail.data).toMatchObject({ id: party.id, raceId: 3, raceCourseId: 21 })
  })
})
