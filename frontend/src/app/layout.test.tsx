// @vitest-environment node
import { afterEach, describe, expect, it, vi } from 'vitest'

vi.mock('next/font/google', () => ({
  Noto_Sans_KR: () => ({ variable: 'noto' }),
  Barlow_Condensed: () => ({ variable: 'barlow' }),
}))
vi.mock('./_providers', () => ({ Providers: () => null }))
vi.mock('./globals.css', () => ({}))

const { metadata } = await import('./layout')

afterEach(() => vi.unstubAllEnvs())

// 환경변수는 처음 읽을 때 고정되므로, 모드마다 모듈을 새로 불러온다
async function loadMetadata(mocking: 'on' | 'off') {
  vi.resetModules()
  vi.stubEnv('API_MOCKING', mocking)
  return (await import('./layout')).metadata
}

describe('루트 metadata 검색 수집', () => {
  it('가짜 응답 모드는 모든 화면에 noindex를 붙인다', async () => {
    expect((await loadMetadata('on')).robots).toEqual({ index: false, follow: false })
  })

  it('실제 운영 모드는 robots를 정하지 않아 검색에 노출된다', async () => {
    expect((await loadMetadata('off')).robots).toBeUndefined()
  })
})

describe('루트 metadata', () => {
  it('상대 canonical을 쓰고, 절대 주소는 metadataBase가 만든다', () => {
    expect(metadata.metadataBase).toBeInstanceOf(URL)
    // './'는 페이지마다 자기 주소가 되어, 자체 canonical이 없는 화면이 홈으로 몰리지 않는다
    expect(metadata.alternates?.canonical).toBe('./')
  })
})
