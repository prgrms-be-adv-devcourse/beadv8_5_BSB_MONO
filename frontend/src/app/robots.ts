import type { MetadataRoute } from 'next'

import { siteUrl } from '@/shared/server-env'

// 로그인해야 보이거나 개인 정보가 있는 주소. robots.txt는 앞부분이 같은 주소를 모두 막는다
// (/seller는 /seller-apply도 막는다)
const PRIVATE_PATHS = [
  '/me',
  '/tickets',
  '/cart',
  '/checkout',
  '/notifications',
  '/races/*/apply',
  '/races/*/queue',
  '/crews',
  '/invite',
  '/seller',
  '/admin',
  '/auth',
  '/login',
  '/signup',
  '/find-email',
  '/password-reset',
  '/forbidden',
  '/api/',
]

// 가짜 응답 모드(로컬 · 시안 배포)도 같은 규칙을 낸다. 가짜 대회는 화면의 noindex(app/layout.tsx)가 막는다.
// Disallow로 막으면 다른 곳에 걸린 링크로 주소가 검색에 남을 수 있어, 크롤링은 허용하고 noindex를 읽게 한다
export default function robots(): MetadataRoute.Robots {
  return {
    rules: { userAgent: '*', allow: '/', disallow: PRIVATE_PATHS },
    sitemap: `${siteUrl()}/sitemap.xml`,
  }
}
