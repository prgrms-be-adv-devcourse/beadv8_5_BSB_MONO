import { expect, test } from '@playwright/test'

const paths = `
/ /races /cart /checkout /community /community/write /crews /crews/new /me /me/accounts /me/deposit
/me/deposit/charge /me/deposit/refund /me/edit /me/inquiries /me/inquiries/new /me/notification-settings /me/settings
/me/settings/email /me/settings/terms /me/support /me/withdraw /notifications /parties/new?crewId=7 /tickets
/seller /seller/ai /seller/inquiries /seller/inquiries/new /seller/kits /seller/races /seller/races/new /seller/sales
/seller/settings /seller/settlements /admin /admin/ai /admin/banners /admin/claims /admin/community-reports /admin/holds
/admin/inquiries /admin/members /admin/races /admin/sellers /admin/settings /admin/settlements /admin/stats
/seller-apply /seller-apply/mine /login /signup /find-email /password-reset
/races/2 /races/2/apply /community/1 /community/1/edit /crews/7 /crews/7/invites /crews/7/manage /crews/7/members
/parties/1 /parties/1/apply /parties/join/abc /tickets/1-1 /tickets/1-1/edit /tickets/1-1/notice /tickets/1-1/record-cert
/tickets/1-1/canceled /me/inquiries/1 /me/inquiries/1/edit /notifications/all /seller/inquiries/1 /seller/races/1
/seller/races/1/edit /seller/races/1/change /seller/races/1/record-certs /seller/settlements/ST-20260926-0002
/seller/settlements/tax-invoices/1 /admin/inquiries/1
`
  .trim()
  .split(/\s+/)

test('가짜 응답 모드 전체 화면의 API 오류를 확인한다', async ({ page }) => {
  test.setTimeout(30 * 60_000)
  const errors: string[] = []
  let current = ''
  page.on('response', (response) => {
    const url = new URL(response.url())
    if (
      url.pathname.startsWith('/api/') &&
      (response.status() === 404 || response.status() >= 500)
    ) {
      errors.push(
        `${current}: ${response.request().method()} ${url.pathname}${url.search} ${response.status()}`,
      )
    }
  })

  await page.goto('/')
  const login = await page.request.post('/api/v1/auth/login', {
    data: { email: 'runner1@crewrun.com', password: 'password1!' },
  })
  expect(login.ok()).toBe(true)

  for (const path of paths) {
    current = path
    await page.goto(path)
    // 통계처럼 주기적으로 다시 부르는 화면은 networkidle이 오지 않으므로 잠깐만 기다린다
    await page.waitForLoadState('networkidle', { timeout: 5_000 }).catch(() => {})
  }
  expect(errors).toEqual([])
})
