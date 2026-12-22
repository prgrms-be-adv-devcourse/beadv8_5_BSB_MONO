export function frontendRuntimeViews(node, edge) {
  const root = 'frontend/src/';
  function make(name, subtitle, definitions, connections) {
    const nodes = definitions.map(([id, label, kind, position, source, description]) =>
      node(id, label, kind, position[1], /^(frontend|backend)\//.test(source) ? source : root + source, { position, description }));
    const edges = connections.map(([from, to, kind = 'layer']) =>
      edge(from, to, kind, nodes.find(n => n.id === from).source));
    return { title: name, subtitle, nodes, edges, defaultEdges: edges.map(e => e.id) };
  }

  return {
    'frontend/@query-flow': { title: '쿼리 흐름', subtitle: '캐시 상태에 따른 프론트와 백엔드 요청 경로', nodes: [], edges: [] },
    'frontend/@orval': make('OpenAPI·Orval', '명세 수집과 코드 생성, 타입·요청 함수·검증 스키마의 사용 경로', [
      ['pull', 'api:pull', 'infra', [-7, 5, 0], 'frontend/scripts/pull-openapi.mjs', '로컬 백엔드의 /v3/api-docs를 받아 서비스별 명세 파일에 저장합니다.'],
      ['spec', 'OpenAPI · product', 'contract', [-3.5, 5, 0], 'frontend/openapi/product.json', '커밋된 상품 서비스 명세입니다. 백엔드 없이도 이 파일로 코드를 생성할 수 있습니다.'],
      ['supplement', '응답 보충 명세', 'contract', [0, 5, 0], 'frontend/openapi/supplements/product.json', '성공 응답 스키마가 빠진 경우 보충합니다. 같은 경로가 백엔드 명세에 있으면 백엔드가 우선합니다.'],
      ['orval', 'Orval 설정', 'infra', [3.5, 5, 0], 'frontend/orval.config.ts', 'api:generate가 서비스별 명세와 보충 내용을 변환해 요청 함수, 타입, Zod, MSW 코드를 생성합니다.'],
      ['api', 'product.ts', 'frontend', [-5, 3, 0], 'shared/api/generated/product/product.ts', '요청 함수, 쿼리 키와 TanStack Query 훅을 생성합니다. 요청은 customFetch를 사용합니다.'],
      ['types', 'product.schemas.ts', 'contract', [-1.7, 3, 0], 'shared/api/generated/product/product.schemas.ts', 'RaceDetailDto 등 요청·응답 TypeScript 타입입니다. 런타임 검증은 Zod가 담당합니다.'],
      ['zod', 'product.zod.ts', 'contract', [1.7, 3, 0], 'shared/api/generated/product/product.zod.ts', '명세 기반 Zod 스키마와 제약값을 생성합니다.'],
      ['msw', 'product.msw.ts', 'contract', [5, 3, 0], 'shared/api/generated/product/product.msw.ts', '명세 예시를 사용하는 MSW 핸들러를 생성합니다.'],
      ['exports', '@/shared/api', 'frontend', [-3.5, 1, 0], 'shared/api/index.ts', 'productApi와 productModel을 서비스별 이름으로 내보냅니다.'],
      ['zod-export', '@/shared/api-zod', 'frontend', [0.5, 1, 0], 'shared/api-zod/index.ts', 'productZod를 별도로 내보내 폼 검증 코드에서 사용합니다.'],
      ['mocks', 'MSW handlers', 'frontend', [4.5, 1, 0], 'shared/mocks/handlers.ts', '생성된 핸들러를 등록해 가짜 응답 모드에서 사용합니다.'],
      ['domain', 'Race API · 매핑', 'frontend', [-3.5, -1, 0], 'entities/race/api/race-api.ts', 'productApi와 productModel 타입을 사용해 도메인 조회와 쿼리 옵션을 구성합니다.'],
      ['form', '대회 등록 폼', 'frontend', [0.5, -1, 0], 'views/seller-race-new/model/race-form.ts', 'productZod의 스키마와 제약값을 폼 검증에 사용합니다.'],
      ['fetch', 'customFetch', 'frontend', [-7, -1, 0], 'shared/api/fetcher.ts', '생성된 요청 함수가 사용하는 공통 fetch 래퍼입니다.'],
      ['gateway', 'API Gateway', 'infra', [-7, -3, 0], 'backend/gateway/src/main/resources/application.yaml', '실제 요청은 customFetch를 거쳐 Gateway로 전달됩니다. 운영과 로컬의 진입 경로는 다릅니다.'],
      ['ui', '대회 화면', 'frontend', [-2, -3, 0], 'views/race-list/ui/RaceListPage.tsx', '화면이 도메인의 쿼리 옵션을 사용해 목록을 조회합니다.'],
    ], [
      ['pull', 'spec'], ['spec', 'orval'], ['supplement', 'orval'],
      ['orval', 'api'], ['orval', 'types'], ['orval', 'zod'], ['orval', 'msw'],
      ['api', 'exports'], ['types', 'exports'], ['zod', 'zod-export'], ['msw', 'mocks'],
      ['exports', 'domain'], ['zod-export', 'form'], ['domain', 'ui'], ['api', 'fetch'], ['fetch', 'gateway', 'http'],
    ]),
    'frontend/@rendering': make('렌더링', '대표 라우트의 정적 생성, 요청 시 서버 렌더링, 클라이언트 실행', [
      ['router', 'Next.js App Router', 'frontend', [0, 4, 0], 'app/layout.tsx', '서버에서 라우트를 구성합니다. Client Component도 초기 HTML은 서버에서 미리 렌더링될 수 있습니다.'],
      ['terms', 'SSG · 약관', 'frontend', [-5, 2, 0], 'app/(auth)/terms/[slug]/page.tsx', 'generateStaticParams가 약관 slug를 열거합니다. 정적 생성 대상이며 실제 결과는 프로덕션 빌드에서 확인해야 합니다.'],
      ['races', 'SSR · 대회 목록', 'frontend', [0, 2, 0], 'app/(shop)/races/page.tsx', 'searchParams를 읽고 서버에서 첫 목록을 prefetch합니다. 요청별 렌더링 경로입니다.'],
      ['me', '마이 페이지 셸', 'frontend', [5, 2, 0], 'app/(shop)/me/page.tsx', '서버 페이지가 MyPage를 렌더링합니다. 로그인 데이터는 브라우저에서 조회합니다.'],
      ['terms-ui', '약관 화면', 'frontend', [-5, 0, 0], 'views/auth', '정적으로 생성할 약관 화면을 구성합니다.'],
      ['prefetch', 'Query prefetch', 'backend', [0, 0, 0], 'app/(shop)/races/page.tsx', '서버 QueryClient가 첫 페이지를 받아 dehydrate합니다.'],
      ['hydrate', 'HydrationBoundary', 'frontend', [0, -2, 0], 'app/(shop)/races/page.tsx', '서버에서 받은 쿼리 상태를 클라이언트에 전달합니다.'],
      ['list', '목록 · 클라이언트', 'frontend', [-2, -4, 0], 'views/race-list/ui/RaceListPage.tsx', 'useInfiniteQuery와 useQuery로 검색, 정렬, 추가 목록을 조회합니다.'],
      ['mypage', 'CSR · 내 정보 조회', 'frontend', [5, -1, 0], 'views/my-page/ui/MyPage.tsx', 'use client 화면에서 로그인 상태와 쿼리로 사용자 데이터를 읽습니다.'],
    ], [
      ['router', 'terms'], ['router', 'races'], ['router', 'me'], ['terms', 'terms-ui'],
      ['races', 'prefetch'], ['prefetch', 'hydrate', 'response'], ['hydrate', 'list'], ['me', 'mypage'],
    ]),
    'frontend/@state': make('캐시·상태', '서버 데이터의 사전 조회와 캐시, UI 상태의 수명', [
      ['page', 'RSC · 대회 목록', 'frontend', [-5, 4, 0], 'app/(shop)/races/page.tsx', '서버에서 요청별 QueryClient로 목록을 미리 조회합니다.'],
      ['server-query', '서버 QueryClient', 'storage', [-5, 2, 0], 'shared/api/query-client.ts', '서버에서는 호출마다 새 QueryClient를 생성합니다.'],
      ['hydrate', 'Dehydrate / Hydrate', 'contract', [-2, 1, 0], 'app/(shop)/races/page.tsx', '서버의 쿼리 상태를 직렬화해 HydrationBoundary로 전달합니다.'],
      ['browser-query', 'TanStack Query', 'storage', [1, 0, 0], 'shared/api/query-client.ts', '브라우저 QueryClient를 재사용합니다. 기본 staleTime은 60초이며 쿼리별로 재정의할 수 있습니다.'],
      ['provider', 'Query Provider', 'frontend', [4, 2, 0], 'app/_providers/index.tsx', '앱 Provider가 브라우저 쿼리 캐시를 React 트리에 제공합니다.'],
      ['ui', '화면 · useQuery', 'frontend', [5, -1, 0], 'views/race-list/ui/RaceListPage.tsx', '목록 화면이 캐시를 구독하고 필요한 데이터를 조회합니다.'],
      ['fetch', 'customFetch', 'frontend', [-2, -2, 0], 'shared/api/fetcher.ts', '서버와 브라우저 요청을 구분합니다. 브라우저는 토큰을 붙이고 필요하면 재발급합니다.'],
      ['gateway', 'API Gateway', 'infra', [-5, -4, 0], 'shared/api/fetcher.ts', '서버는 BACKEND_URL로, 브라우저는 /api 경로로 요청합니다. 운영 Nginx 또는 로컬 rewrite를 거칩니다.'],
      ['invalidate', '캐시 무효화', 'contract', [2, -2, 0], 'entities/ticket/api/ticket-api.ts', '참가권 관련 데이터가 변경되면 invalidateQueries로 관련 쿼리를 무효화합니다.'],
      ['zustand', 'Zustand · UI 상태', 'storage', [6, -3, 0], 'shared/lib/zustand/create-store-context.tsx', 'Provider마다 스토어를 생성합니다. 단계와 입력값 같은 UI 상태를 보관합니다.'],
      ['booking', '신청 단계', 'frontend', [6, -5, 0], 'features/booking/model/booking-flow-store.ts', '신청 과정의 선택값과 입력 상태를 관리합니다. 서버 데이터는 Query 캐시에 둡니다.'],
    ], [
      ['page', 'server-query'], ['server-query', 'hydrate', 'response'], ['hydrate', 'browser-query'],
      ['provider', 'browser-query'], ['ui', 'browser-query'], ['browser-query', 'fetch'], ['fetch', 'gateway', 'http'],
      ['invalidate', 'browser-query'], ['booking', 'zustand'],
    ]),
    'frontend/@analytics': make('GA4·GTM', '브라우저 이벤트 수집과 서버의 GA4 보고서 조회', [
      ['ui', '화면 이벤트', 'frontend', [-6, 3, 0], 'shared/lib/analytics/use-track-once.ts', '화면이나 사용자 행동에서 추적 이벤트를 호출합니다.'],
      ['track', 'trackEvent', 'frontend', [-3, 3, 0], 'shared/lib/analytics/track.ts', '이벤트 이름과 payload를 구성합니다. GTM 미설정, 목 모드, 관리자 경로에서는 전송하지 않습니다.'],
      ['layer', 'window.dataLayer', 'contract', [0, 3, 0], 'shared/lib/analytics/track.ts', '이벤트와 site_area, 쿼리를 제거한 page_location을 push합니다.'],
      ['gtm', 'GTM', 'infra', [3, 3, 0], 'app/layout.tsx', '설정된 컨테이너를 RootLayout에 삽입합니다. 태그와 트리거 설정은 GTM 외부에서 관리됩니다.'],
      ['ga4', 'GA4 수집', 'storage', [6, 3, 0], 'shared/lib/analytics/track.ts', 'GTM 태그가 설정된 경우 GA4로 이벤트를 보냅니다. 컨테이너의 실제 게시 설정은 이 저장소에서 확인할 수 없습니다.'],
      ['admin', '관리자 통계 화면', 'frontend', [-6, -1, 0], 'views/admin-stats/model/use-usage-stats.ts', '관리자 통계 화면이 Next.js 통계 경로를 조회합니다.'],
      ['route', 'Next Route Handler', 'backend', [-2, -1, 0], 'app/(admin)/admin/stats/data/route.ts', '관리자 권한을 확인한 뒤 보고서를 요청하고 필요한 숫자를 반환합니다.'],
      ['reporter', 'GA4 Reporter', 'backend', [2, -1, 0], 'shared/ga4/reporter.ts', '서버 환경에서 속성 ID와 서비스 계정을 읽습니다. 설정이 없으면 연결되지 않은 상태를 반환합니다.'],
      ['data-api', 'GA4 Data API', 'storage', [6, -1, 0], 'shared/ga4/client.ts', '서버가 runReport와 runRealtimeReport로 집계 데이터를 조회합니다. 서비스 계정 키는 브라우저에 전달하지 않습니다.'],
    ], [
      ['ui', 'track'], ['track', 'layer'], ['layer', 'gtm'], ['gtm', 'ga4', 'http'],
      ['admin', 'route', 'http'], ['route', 'reporter'], ['reporter', 'data-api', 'http'],
      ['data-api', 'reporter', 'response'], ['reporter', 'route', 'response'], ['route', 'admin', 'response'],
    ]),
  };
}
