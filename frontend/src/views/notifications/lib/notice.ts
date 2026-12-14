import type { Route } from 'next'

import type { Notice } from '@/entities/notification'
import type { IconName } from '@/shared/ui'

export type NoticeCategory = 'race' | 'payment' | 'crew' | 'seller' | 'inquiry' | 'community'

// 피그마 시나리오 37 · 02 알림 목록의 묶음 순서와 이름. linkLabel은 알림에 이동 주소가 있을 때 버튼 문구
// tab이 없는 묶음(문의 · 커뮤니티)은 시안(1639:16255, 1645:17527)처럼 전체 목록에만 나온다
export const NOTICE_CATEGORIES: {
  value: NoticeCategory
  title: string
  tab?: string
  icon: IconName
  linkLabel: string
}[] = [
  { value: 'race', title: '대회 소식', tab: '대회', icon: 'Calendar', linkLabel: '대회 보러 가기' },
  {
    value: 'payment',
    title: '결제 · 예치금',
    tab: '결제',
    icon: 'Wallet',
    linkLabel: '자세히 보기',
  },
  { value: 'crew', title: '크루 소식', tab: '크루', icon: 'Users', linkLabel: '크루 보러 가기' },
  // 문의 답변(1639:16255) · 커뮤니티 댓글·답글(1645:17527)
  { value: 'inquiry', title: '문의', icon: 'Inbox', linkLabel: '답변 보기' },
  { value: 'community', title: '커뮤니티', icon: 'Inbox', linkLabel: '글 보러 가기' },
  // 시나리오 39 · 판매자 회원에게만 보인다. 버튼 문구는 알림 종류마다 다르다(KIND_ACTION)
  { value: 'seller', title: '판매 소식', tab: '판매', icon: 'Package', linkLabel: '자세히 보기' },
]

// 서버 알림 종류(NotificationKind) → 묶음
const KIND_CATEGORY: Record<string, NoticeCategory> = {
  RACE_CANCELED: 'race',
  RACE_SCHEDULE_CHANGED: 'race',
  INQUIRY_ANSWERED: 'inquiry',
  // TODO(api): 커뮤니티 알림 종류 이름은 백엔드가 아직 정하지 않았다(NotificationKind에 없음). 정해지면 맞춘다
  COMMUNITY_COMMENT: 'community',
  COMMUNITY_REPLY: 'community',
  REFUND_COMPLETED: 'payment',
  WITHDRAWAL_COMPLETED: 'payment',
  CARD_CANCEL_DEADLINE: 'payment',
  PARTY_PAYMENT_REQUESTED: 'payment',
  PARTY_PAYMENT_DEADLINE: 'payment',
  CREW_JOINED: 'crew',
  PARTY_INVITED: 'crew',
  PARTY_JOINED: 'crew',
  KIT_SHIPMENT_REQUIRED: 'seller',
  KIT_TRACKING_STOPPED: 'seller',
  PAYOUT_HELD: 'seller',
  PAYOUT_CLAIM_REQUESTED: 'seller',
  INQUIRY_RECEIVED: 'seller',
}

/** 목록에 보일 묶음. 모르는 종류 · 날짜를 읽을 수 없는 알림은 undefined(목록에서 뺀다) */
export function categoryOf(notice: Notice): NoticeCategory | undefined {
  const category = Object.hasOwn(KIND_CATEGORY, notice.kind)
    ? KIND_CATEGORY[notice.kind]
    : undefined
  // 날짜를 읽을 수 없는 알림은 시각을 보여 줄 수 없고 순서도 정할 수 없다
  return category && !Number.isNaN(Date.parse(notice.sentAt)) ? category : undefined
}

// 시나리오 39 · 03-S 판매 소식의 할 일 버튼 문구, 묶음 문구와 다른 회원 알림 버튼 문구
const KIND_ACTION: Record<string, string> = {
  // 파티 초대는 링크로 합류 화면에 간다 (BUK-182). 묶음 문구 「크루 보러 가기」와 맞지 않는다
  PARTY_INVITED: '파티 합류하기',
  // 파티장에게 가는 합류 알림은 파티 화면으로 간다 (CRU-171)
  PARTY_JOINED: '파티 보러 가기',
  PAYOUT_HELD: '보류 사유 보기',
  PAYOUT_CLAIM_REQUESTED: '정산 내역 보기',
  KIT_TRACKING_STOPPED: '송장 번호 확인하기',
  KIT_SHIPMENT_REQUIRED: '송장 입력하기',
  INQUIRY_RECEIVED: '답변하기',
}

/** 알림 버튼 문구. 판매 알림·파티 초대는 종류마다, 나머지는 묶음마다 정한다 */
export function actionLabel(notice: Notice, category: (typeof NOTICE_CATEGORIES)[number]) {
  return Object.hasOwn(KIND_ACTION, notice.kind) ? KIND_ACTION[notice.kind] : category.linkLabel
}

export function isNoticeCategory(value: string): value is NoticeCategory {
  return NOTICE_CATEGORIES.some((category) => category.value === value)
}

// 알림 시각은 회원이 있는 곳과 상관없이 서울 시각으로 보여 준다
const TIME_ZONE = 'Asia/Seoul'
const parts = (iso: string, options: Intl.DateTimeFormatOptions) =>
  Object.fromEntries(
    new Intl.DateTimeFormat('ko-KR', { timeZone: TIME_ZONE, ...options })
      .formatToParts(new Date(iso))
      .map((part) => [part.type, part.value]),
  )

/** 목록 날짜: 11.2 */
export function formatShortDate(iso: string) {
  const { month, day } = parts(iso, { month: 'numeric', day: 'numeric' })
  return `${month}.${day}`
}

/** 상세 날짜 칩: 2026.11.2 (월) */
export function formatDayChip(iso: string) {
  const { year, month, day, weekday } = parts(iso, {
    year: 'numeric',
    month: 'numeric',
    day: 'numeric',
    weekday: 'short',
  })
  return `${year}.${month}.${day} (${weekday})`
}

/** 상세 시각: 오전 10:00 */
// 런타임마다 Intl의 오전·오후 표기가 달라(PM 등) 직접 만든다
export function formatTime(iso: string) {
  const { hour, minute } = parts(iso, { hour: 'numeric', minute: '2-digit', hourCycle: 'h23' })
  const h = Number(hour)
  return `${h < 12 ? '오전' : '오후'} ${h % 12 || 12}:${minute}`
}

const BASE = 'http://app.invalid'

/**
 * 서버가 준 이동 주소는 앱 안 화면 주소일 때만 쓴다. 바깥·스크립트 주소로 보내지 않기 위해서다.
 * 앞 글자만 보지 않고 브라우저처럼 해석해 본다(탭·줄바꿈을 지우면 //가 되는 주소를 막는다).
 * /api/는 화면이 아니라 미리 불러오기 요청이 나가므로 막는다.
 */
export function safeInternalHref(href: string | null | undefined): Route | undefined {
  if (!href?.startsWith('/')) return undefined
  const url = new URL(href, BASE)
  if (url.origin !== BASE || url.pathname.startsWith('/api/')) return undefined
  return `${url.pathname}${url.search}${url.hash}` as Route
}

export const byOldest = (a: Notice, b: Notice) => Date.parse(a.sentAt) - Date.parse(b.sentAt)
