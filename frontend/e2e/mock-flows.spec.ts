import { expect, test, type Page } from '@playwright/test'

async function login(page: Page) {
  await page.goto('/')
  const response = await page.request.post('/api/v1/auth/login', {
    data: { email: 'runner1@crewrun.com', password: 'password1!' },
  })
  expect(response.ok()).toBe(true)
}

async function pickBirth(page: Page) {
  await page.getByRole('button', { name: /^생년월일/ }).click()
  const popup = page.getByRole('dialog', { name: '생년월일 고르기', exact: true })
  await popup.getByRole('button', { name: /연·월 고르기/ }).click()
  await popup.getByRole('option', { name: '1994년', exact: true }).click()
  await popup.getByRole('option', { name: '6월', exact: true }).click()
  await popup.getByRole('button', { name: /연·월 고르기/ }).click()
  await popup.getByRole('button', { name: /1994년 6월 25일/ }).click()
  await popup.getByRole('button', { name: '선택 완료', exact: true }).click()
}

async function fillAddress(page: Page) {
  await page.getByRole('button', { name: '주소 검색' }).click()
  await page.getByLabel('키트 배송 우편번호').fill('04524')
  await page.getByLabel('키트 배송 주소').fill('서울특별시 중구 세종대로 110')
  await page.getByLabel('상세 주소').fill('3층')
}

test('시나리오 22 · 대회 신청부터 참가권까지', async ({ page }) => {
  await login(page)
  await page.route(/postcode\.v2\.js/, (route) => route.abort())
  await page.goto('/races/2')
  const title = '긍정 하프 마라톤 YOUTH 10K'
  await expect(page.getByText(title).first()).toBeVisible()
  await page.getByRole('button', { name: '신청하기' }).first().click()
  await expect(page).toHaveURL(/\/races\/2\/apply/, { timeout: 30_000 })
  // 참가자 정보 · 배송지는 회원 정보로 미리 채워진다
  await page.getByText('[필수] 개인정보 제3자 제공 동의').click()
  await page.getByRole('button', { name: '다음' }).click()
  await page.getByRole('button', { name: 'M', exact: true }).click()
  await page.getByRole('button', { name: '250', exact: true }).click()
  await page.getByRole('button', { name: '결제하기', exact: true }).click()
  await expect(page).toHaveURL(/\/checkout\?orderId=\d+/, { timeout: 30_000 })
  await page.getByText('주문 내용 확인 및 결제 동의').click()
  await page.getByRole('button', { name: /결제하기$/ }).click()
  await expect(page).toHaveURL(/\/checkout\/complete/, { timeout: 30_000 })
  await page.goto('/tickets')
  await expect(page.getByText(title).first()).toBeVisible()
})

test('시나리오 65 · 파티 만들기부터 신청 화면까지', async ({ page }) => {
  await login(page)
  await page.route(/postcode\.v2\.js/, (route) => route.abort())
  await page.goto('/parties/new?crewId=7')
  await page.getByRole('button', { name: /2026 서울마라톤/ }).click()
  await page.getByRole('radio', { name: /10K/ }).check()
  await page.getByRole('button', { name: '10K로 참가 정보 적기' }).click()
  await page.getByRole('checkbox', { name: /개인정보 제3자 제공/ }).check()
  await page.getByLabel('참가자 이름').fill('김러너')
  await pickBirth(page)
  await page.getByRole('radio', { name: '여성' }).check()
  await page.getByLabel('휴대폰 번호').fill('01012345678')
  await page.getByLabel('기념 티셔츠 사이즈').click()
  await page.getByRole('option', { name: 'M', exact: true }).click()
  await page.getByLabel('비상 연락처 이름').fill('박보호')
  await page.getByLabel('비상 연락처 번호').fill('01098765432')
  await fillAddress(page)
  await page.getByRole('button', { name: '파티 만들기' }).click()
  await expect(page).toHaveURL(/\/parties\/\d+$/)
  // 고른 대회가 파티 상세에 그대로 이어진다
  await expect(page.getByRole('heading', { name: '2026 서울마라톤' })).toBeVisible()
})
