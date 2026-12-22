import { readFileSync, readdirSync, existsSync } from 'node:fs';
import { join, posix } from 'node:path';
import { parseAllDocuments, parse } from 'yaml';
import { frontendRuntimeViews } from './frontendViews.mjs';

const read = path => readFileSync(path, 'utf8');
const dirs = path => existsSync(path) ? readdirSync(path, { withFileTypes: true }).filter(e => e.isDirectory()).map(e => e.name).sort() : [];
const files = path => existsSync(path) ? readdirSync(path).sort() : [];
const node = (id, label, kind, layer, source, extra = {}) => ({ id, label, kind, layer, source, ...extra });
const edge = (from, to, kind, source) => ({ id: [from, to, kind].join(':'), from, to, kind, source });
const unique = items => [...new Map(items.map(item => [item.id, item])).values()];
const backendRoles = {
  in: 'HTTP 요청이나 메시지를 받아 입력을 검증하고 애플리케이션 로직으로 전달하는 진입점입니다.',
  app: '유스케이스와 Facade가 도메인 로직과 저장소 호출을 조합해 기능을 실행합니다.',
  domain: '도메인 엔티티, 값과 상태, 비즈니스 규칙 및 도메인 예외를 정의합니다.',
  out: '데이터베이스 저장소와 외부 서비스 연동 등 애플리케이션에서 나가는 접근을 구현합니다.',
  dto: '요청·응답과 계층 사이에서 주고받는 데이터 형식을 정의합니다. 영속 엔티티와 구분되는 전달 모델입니다.',
  config: 'Spring 빈과 외부 연동 등 서비스의 실행 설정을 구성합니다.',
  security: '인증 사용자 정보와 보안 예외 처리 등 서비스 내부의 보안 기능을 구성합니다.',
  auth: '게이트웨이에서 공개 경로와 JWT 인증을 판단하고 요청에 인증 정보를 전달합니다.',
  error: '게이트웨이 오류를 공통 응답 형식으로 변환합니다.',
  crew: '회원 서비스의 크루 도메인입니다. 크루 요청, 초대, 가입과 멤버십 처리를 자체 계층으로 구성합니다.',
  fakebank: '가상 은행의 이체와 저장, 테스트용 은행 API를 구성합니다.',
  global: '지급 서비스의 내부 호출용 API 진입점과 관련 공통 코드를 구성합니다.',
};
const serviceRoles = {
  gateway: '외부 HTTP 요청의 라우팅과 인증을 담당하는 Spring Cloud Gateway입니다.',
  'member-service': '회원, 로그인·본인인증, 판매자와 크루 관련 기능을 담당합니다.',
  'product-service': '대회와 종목의 등록, 조회 및 상품 상태를 관리합니다.',
  'order-service': '참가 신청, 장바구니, 주문과 취소 처리를 담당합니다.',
  'cash-service': '예치금 잔액과 충전·환급 등 현금성 거래를 관리합니다.',
  'payout-service': '판매 대금 지급과 정산 관련 처리를 담당합니다.',
  'file-service': '파일 메타데이터와 저장소 연동을 담당합니다.',
  'notification-service': '알림 생성과 조회 등 알림 기능을 담당합니다.',
  'inquiry-service': '문의 등록, 조회와 답변 관련 기능을 담당합니다.',
  'board-service': '커뮤니티 게시글과 관련 기능을 담당합니다.',
  'queue-service': '대기열 진입과 입장 제어를 담당합니다.',
  'ai-service': 'AI 관련 요청과 외부 모델 연동을 담당합니다.',
};
function* sourceFiles(root, relative, extension) {
  const absolute = join(root, relative);
  if (!existsSync(absolute)) return;
  for (const entry of readdirSync(absolute, { withFileTypes: true })) {
    const path = relative + '/' + entry.name;
    if (entry.isDirectory() && !['generated', 'node_modules', '__tests__'].includes(entry.name))
      yield* sourceFiles(root, path, extension);
    else if (entry.isFile() && entry.name.endsWith(extension) && !/\.(test|spec)\./.test(entry.name))
      yield path;
  }
}

function values(value, visit) {
  if (!value || typeof value !== 'object') return;
  for (const [key, child] of Object.entries(value)) {
    visit(key, child);
    values(child, visit);
  }
}

export function analyze(root) {
  const appDir = 'k8s/base/apps';
  const workloads = files(join(root, appDir)).filter(f => f.endsWith('.yaml')).flatMap(file => {
    const docs = parseAllDocuments(read(join(root, appDir, file))).map(doc => doc.toJSON());
    const deployment = docs.find(d => d?.kind === 'Deployment');
    if (!deployment) return [];
    const name = deployment.metadata.labels?.['app.kubernetes.io/name'] ?? file.replace('.yaml', '');
    const port = deployment.spec.template.spec.containers[0].ports?.[0]?.containerPort;
    return [{ name, port, source: appDir + '/' + file }];
  });
  const gatewaySource = 'backend/gateway/src/main/resources/application.yaml';
  const config = parse(read(join(root, gatewaySource)));
  const routes = config.spring.cloud.gateway.server.webflux.routes;
  const serviceNodes = workloads.filter(w => w.name.endsWith('-service'))
    .map(w => node(w.name, w.name, 'backend', 1, w.source, {
      port: w.port, detail: 'backend/' + w.name, description: serviceRoles[w.name],
    }));
  const services = new Set(serviceNodes.map(n => n.id));
  const gateway = workloads.find(w => w.name === 'gateway');
  const gatewayNode = gateway && node('gateway', 'Gateway', 'infra', 1.8, gateway.source, { port: gateway.port, detail: 'backend/gateway', description: serviceRoles.gateway });
  const infraSource = 'k8s/overlays/aws/external-infra.yaml';
  const infraDocs = parseAllDocuments(read(join(root, infraSource))).map(doc => doc.toJSON());
  const infra = infraDocs.filter(d => d?.kind === 'Service').map(d => {
    const name = d.metadata.name.replace('bukang-', '');
    return node(name, name === 'kafka' ? 'Redpanda' : name === 'db' ? 'MySQL' : name === 'elasticsearch' ? 'Elasticsearch' : name === 'redis' ? 'Redis' : name, 'storage', -1, infraSource, { port: d.spec.ports[0].port });
  });
  const fileConfig = 'backend/file-service/src/main/resources/application-prod.yaml';
  const s3 = existsSync(join(root, fileConfig)) && parse(read(join(root, fileConfig))).file?.storage?.s3;
  if (s3) infra.push(node('s3', 'AWS S3', 'storage', -1, fileConfig));
  const systemNodes = [
    node('nginx', 'Nginx', 'infra', 3, 'k8s/base/edge/nginx.yaml', { port: 80 }),
    ...(gatewayNode ? [gatewayNode] : []),
    ...workloads.filter(w => w.name === 'web').map(w =>
      node(w.name, w.name === 'web' ? 'Next.js Web' : 'Gateway', w.name === 'web' ? 'frontend' : 'infra', w.name === 'web' ? 2 : 1.8, w.source, { port: w.port, ...(w.name === 'web' ? { detail: 'frontend' } : {}) })),
    ...serviceNodes, ...infra
  ];
  const systemEdges = [
    edge('nginx', 'web', 'http', 'backend/docker/nginx/routes.conf'),
    edge('nginx', 'gateway', 'http', 'backend/docker/nginx/routes.conf'),
    edge('web', 'gateway', 'http', 'k8s/base/apps/web.yaml'),
    ...routes.flatMap(route => {
      const target = route.id.endsWith('-service') ? route.id : null;
      return target && services.has(target) ? [edge('gateway', target, 'http', gatewaySource)] : [];
    })
  ];
  for (const service of serviceNodes) {
    const source = 'backend/' + service.id + '/src/main/resources/application-prod.yaml';
    const path = join(root, source);
    if (!existsSync(path)) continue;
    const prod = parse(read(path));
    values(prod, (key, value) => {
      if (typeof value !== 'string') return;
      const target = value.match(/^http:\/\/bukang-([a-z-]+):\d+/)?.[1];
      if (target && services.has(target) && target !== service.id)
        systemEdges.push(edge(service.id, target, 'http', source));
    });
    if (service.id === 'file-service' && s3) systemEdges.push(edge(service.id, 's3', 'storage', fileConfig));
    const spring = prod.spring ?? {};
    for (const [target, present] of [
      ['db', !!spring.datasource?.url],
      ['kafka', !!spring.kafka?.['bootstrap-servers']],
      ['redis', !!spring.data?.redis || !!prod.spring?.ai?.chat?.memory?.repository?.redis],
      ['elasticsearch', !!spring.elasticsearch?.uris]
    ]) {
      if (present && infra.some(n => n.id === target)) systemEdges.push(edge(service.id, target, target === 'kafka' ? 'broker' : 'storage', source));
    }
  }

  const views = {
    system: { title: '시스템', subtitle: '서비스와 데이터 연결', nodes: systemNodes, edges: unique(systemEdges) },
    infrastructure: {
      title: '인프라', subtitle: '운영 배치 구조',
      nodes: [
        node('traefik', 'Traefik', 'infra', 3, 'k8s/overlays/aws/ingress.yaml'),
        node('main', '메인 EC2 · k3s', 'infra', 2, 'k8s/overlays/aws/kustomization.yaml', { detail: 'system' }),
        node('data', '보조 EC2 · Compose', 'infra', 0, 'infra/data-node/compose.data.yml'),
        node('monitor', '모니터링 서버', 'infra', 0, 'infra/monitoring-node/README.md'),
        ...infra.map(n => ({ ...n, layer: -1 }))
      ],
      edges: [
        edge('traefik', 'main', 'http', 'k8s/overlays/aws/ingress.yaml'),
        ...infra.map(n => edge('main', n.id, 'storage', infraSource)),
        ...infra.filter(n => n.id !== 's3').map(n => edge('data', n.id, 'deploy', 'infra/data-node/compose.data.yml'))
      ]
    }
  };

  const frontendRoot = 'frontend/src';
  const layers = ['app', 'views', 'widgets', 'features', 'entities', 'shared'];
  const frontRoles = {
    app: 'Next.js 라우팅, 레이아웃과 전역 Provider를 구성합니다.',
    views: '라우트에 표시할 화면을 조립합니다.',
    widgets: '여러 기능과 엔티티를 묶어 화면의 큰 블록을 구성합니다.',
    features: '사용자가 수행하는 행동과 관련 상태를 구성합니다.',
    entities: '도메인 데이터와 관련 UI, 조회 로직을 구성합니다.',
    shared: '도메인에 독립적인 API, UI, 유틸리티를 제공합니다.',
    ui: '화면에 표시하는 컴포넌트를 담습니다.',
    model: '상태, 훅과 도메인 모델을 담습니다.',
    api: 'API 요청과 응답 처리 코드를 담습니다.',
    lib: '해당 영역의 보조 함수를 담습니다.',
    generated: 'OpenAPI에서 생성한 서비스별 API 코드를 담습니다.',
  };
  const frontFiles = ['.ts', '.tsx'].flatMap(ext => [...sourceFiles(root, frontendRoot, ext)])
    .filter(file => !/\.(stories|story)\./.test(file))
    .map(file => file.slice(frontendRoot.length + 1));
  const frontFileSet = new Set(frontFiles);
  const children = new Map([['', new Map()]]);
  function registerFrontPath(path, directory) {
    const parts = path.split('/');
    for (let i = 0; i < parts.length; i++) {
      const parent = parts.slice(0, i).join('/');
      const current = parts.slice(0, i + 1).join('/');
      const isDirectory = i < parts.length - 1 || directory;
      if (!children.has(parent)) children.set(parent, new Map());
      children.get(parent).set(current, isDirectory);
      if (isDirectory && !children.has(current)) children.set(current, new Map());
    }
  }
  for (const file of frontFiles) registerFrontPath(file, false);
  const generated = 'shared/api/generated';
  for (const service of dirs(join(root, frontendRoot, generated))) registerFrontPath(generated + '/' + service, true);

  for (const [path, entries] of children) {
    const nodes = [...entries].map(([child, directory]) => {
      const label = child.split('/').at(-1);
      const layer = path ? 0 : Math.max(0, layers.length - layers.indexOf(label));
      const description = !path || ['ui', 'model', 'api', 'lib', 'generated'].includes(label)
        ? frontRoles[label] : path === 'app' && label.startsWith('(') ? 'URL에 포함되지 않는 Next.js 라우트 그룹입니다.' : undefined;
      return node('front:' + child, label, 'frontend', layer, frontendRoot + '/' + child,
        { ...(description ? { description } : {}), ...(directory && children.get(child)?.size ? { detail: 'frontend/' + child } : {}) });
    });
    views[path ? 'frontend/' + path : 'frontend'] = {
      title: path ? '프론트 · ' + path : '프론트엔드',
      subtitle: path ? '디렉터리 · 파일 · import 연결' : 'Next.js · FSD 계층과 진입 파일',
      nodes, edges: [], focusConnections: !!path
    };
  }
  function resolveFrontImport(file, specifier) {
    const base = specifier.startsWith('@/') ? specifier.slice(2)
      : specifier.startsWith('.') ? posix.normalize(posix.join(posix.dirname(file), specifier)) : null;
    if (!base) return null;
    for (const candidate of [base, base + '.ts', base + '.tsx', base + '/index.ts', base + '/index.tsx']) {
      if (frontFileSet.has(candidate)) return candidate;
    }
    const service = base.match(/^shared\/api\/generated\/([^/]+)/)?.[1];
    return service && children.get(generated)?.has(generated + '/' + service) ? generated + '/' + service : null;
  }
  const overviewId = name => 'front:overview:' + name;
  const routeGroups = [
    ['(shop)', 'Shop', -6], ['(seller)', 'Seller', -3], ['(admin)', 'Admin', 0],
    ['(auth)', 'Auth', 3], ['(desktop)', 'Desktop', 6],
  ].filter(([group]) => children.has('app/' + group));
  const overviewNodes = [];
  function overviewNode(name, label, path, position, description, kind = 'frontend', detail) {
    overviewNodes.push(node(overviewId(name), label, kind, position[1], frontendRoot + '/' + path, {
      position, description, ...(detail ? { detail } : {}),
    }));
  }
  overviewNode('router', 'Next.js App Router', 'app', [0, 5, -1],
    'URL에 맞는 라우트와 레이아웃을 선택합니다. 전역 Provider와 앱 셸도 app에서 구성합니다.', 'frontend', 'frontend/app');
  for (const [group, label, x] of routeGroups) {
    overviewNode(group, label + ' ' + group, 'app/' + group, [x, 3, 0],
      label + ' 영역의 페이지와 레이아웃을 묶는 라우트 그룹입니다.', 'frontend', 'frontend/app/' + group);
  }
  for (const [name, label, path, position, description] of [
    ['views', 'Views', 'views', [-3, 1, 0], frontRoles.views],
    ['widgets', 'Widgets', 'widgets', [3, 1, 0], frontRoles.widgets],
    ['features', 'Features', 'features', [-3, -1, 0], frontRoles.features],
    ['entities', 'Entities', 'entities', [3, -1, 0], frontRoles.entities],
    ['api', 'Shared API', 'shared/api', [-4, -3, 0], '공통 요청 함수와 서비스별 API 타입을 제공합니다.'],
    ['ui', 'Shared UI', 'shared/ui', [0, -3, 0], '버튼, 입력, 다이얼로그 등 공통 UI를 제공합니다.'],
    ['shared', 'Shared 기반', 'shared', [4, -3, 0], '설정, 포맷 함수, 인증 환경 등 공통 기반을 포함합니다.'],
  ]) {
    if (children.has(path)) overviewNode(name, label, path, position, description, 'frontend', 'frontend/' + path);
  }
  if (gatewayNode) overviewNodes.push(node('gateway', 'API Gateway', 'infra', -5, gatewaySource, {
    position: [-4, -5, 0], description: '프론트의 API 요청을 백엔드 서비스로 라우팅합니다.', detail: 'backend/gateway',
  }));
  function overviewPart(path) {
    const parts = path.split('/');
    if (parts[0] === 'app') return routeGroups.some(([group]) => group === parts[1]) ? parts[1] : 'router';
    if (['views', 'widgets', 'features', 'entities'].includes(parts[0])) return parts[0];
    if (parts[0] === 'shared') return ['api', 'ui'].includes(parts[1]) ? parts[1] : 'shared';
    return 'router';
  }
  const overviewEdges = routeGroups.map(([group]) => edge(overviewId('router'), overviewId(group), 'layer', 'frontend/src/app'));
  if (gatewayNode) overviewEdges.push(edge(overviewId('api'), 'gateway', 'http', 'frontend/src/shared/api/fetcher.ts'));
  for (const file of frontFiles) {
    const contents = read(join(root, frontendRoot, file));
    for (const match of contents.matchAll(/(?:from\s*|import\s*(?:\(\s*)?)['"]([^'"]+)['"]/g)) {
      const target = resolveFrontImport(file, match[1]);
      if (!target) continue;
      const overviewFrom = overviewPart(file), overviewTo = overviewPart(target);
      if (overviewFrom !== overviewTo) overviewEdges.push(edge(overviewId(overviewFrom), overviewId(overviewTo), 'layer', frontendRoot + '/' + file));
      const fromParts = file.split('/');
      const toParts = target.split('/');
      let common = 0;
      while (common < fromParts.length && fromParts[common] === toParts[common]) common++;
      if (common >= fromParts.length || common >= toParts.length) continue;
      const parent = fromParts.slice(0, common).join('/');
      const from = 'front:' + fromParts.slice(0, common + 1).join('/');
      const to = 'front:' + toParts.slice(0, common + 1).join('/');
      const view = views[parent ? 'frontend/' + parent : 'frontend'];
      if (view) view.edges.push(edge(from, to, 'layer', frontendRoot + '/' + file));
    }
  }
  for (const [id, view] of Object.entries(views)) {
    if (id === 'frontend' || id.startsWith('frontend/')) view.edges = unique(view.edges);
  }
  const overviewIds = new Set(overviewNodes.map(n => n.id));
  const overviewLinks = unique(overviewEdges.filter(e => overviewIds.has(e.from) && overviewIds.has(e.to)));
  const primaryLinks = new Set(['router', ...routeGroups.map(([group]) => group)].flatMap(from =>
    (from === 'router' ? routeGroups.map(([group]) => group) : ['views']).map(to => overviewId(from) + ':' + overviewId(to) + ':layer')));
  for (const [from, to] of [
    ['views', 'widgets'], ['views', 'features'], ['widgets', 'features'], ['features', 'entities'],
    ['entities', 'api'], ['widgets', 'ui'], ['entities', 'shared'],
  ]) primaryLinks.add(overviewId(from) + ':' + overviewId(to) + ':layer');
  primaryLinks.add(overviewId('api') + ':gateway:http');
  views.frontend = {
    title: '프론트엔드', subtitle: 'Next.js 라우팅 → 화면 구성 → 기능·도메인 → 공통 기반과 API',
    nodes: overviewNodes, edges: overviewLinks, defaultEdges: [...primaryLinks],
  };
  views.backend = { title: '백엔드', subtitle: '서비스 내부 구조 선택', nodes: [...(gatewayNode ? [gatewayNode] : []), ...serviceNodes].map(n => ({ ...n, layer: 0 })), edges: [] };
  for (const service of [...(gatewayNode ? [gatewayNode] : []), ...serviceNodes]) {
    const base = 'backend/' + service.id + '/src/main/java/com/bukang';
    const packageName = dirs(join(root, base))[0];
    const packageRoot = packageName ? base + '/' + packageName : base;
    const packages = dirs(join(root, packageRoot));
    const order = ['in', 'app', 'domain', 'out', 'dto'];
    const sorted = [...packages].sort((a, b) => (order.includes(a) ? order.indexOf(a) : 9) - (order.includes(b) ? order.indexOf(b) : 9) || a.localeCompare(b));
    const javaFiles = [...sourceFiles(root, packageRoot, '.java')];
    const nodes = sorted.map((p, i) => {
      const files = javaFiles.filter(file => file.startsWith(packageRoot + '/' + p + '/'))
        .map(file => file.slice((packageRoot + '/' + p + '/').length));
      const examples = [...files].sort((a, b) => {
        const score = file => (file.includes('/') ? 2 : 0) + (/Examples\.java$|Application\.java$/.test(file) ? 1 : 0);
        return score(a) - score(b) || a.localeCompare(b);
      }).slice(0, 5);
      return node(service.id + ':' + p, p, p === 'dto' ? 'contract' : 'backend', 4 - i, packageRoot + '/' + p, {
        description: backendRoles[p] ?? ('이 서비스의 ' + p + ' 패키지에 속한 Java 코드를 구성합니다.'),
        examples, fileCount: files.length,
      });
    });
    const packageIds = new Map(nodes.map(n => [n.label, n.id]));
    const imports = [];
    for (const file of javaFiles) {
      const from = packageIds.get(file.slice(packageRoot.length + 1).split('/')[0]);
      if (!from || !file.endsWith('.java')) continue;
      const contents = read(join(root, file));
      const escaped = packageRoot.split('/java/')[1]?.replaceAll('/', '\.');
      if (!escaped) continue;
      const pattern = new RegExp('import\\s+(?:static\\s+)?' + escaped + '\\.(\\w+)\\.', 'g');
      for (const match of contents.matchAll(pattern)) {
        const to = packageIds.get(match[1]);
        if (to && from !== to) imports.push(edge(from, to, 'layer', file));
      }
    }
    views['backend/' + service.id] = { title: service.id, subtitle: 'Java 패키지 구성', nodes, edges: unique(imports) };
  }
  Object.assign(views, frontendRuntimeViews(node, edge));
  views['frontend/@rendering'].routes = frontFiles
    .filter(file => /^app\/(?:.*\/)?page\.tsx?$/.test(file))
    .map(file => {
      const contents = read(join(root, frontendRoot, file));
      const parts = file.split('/').slice(1, -1).filter(part => !part.startsWith('('));
      const clientExamples = {
        'app/(shop)/me/page.tsx': 'views/my-page/ui/MyPage.tsx',
        'app/(shop)/races/page.tsx': 'views/race-list/ui/RaceListPage.tsx',
      };
      const clientSource = clientExamples[file];
      const mode = file === 'app/(shop)/me/page.tsx' || /^\s*['"]use client['"]/.test(contents) ? 'client'
        : /\b(searchParams|cookies|headers|force-dynamic)\b/.test(contents) ? 'request'
        : /\bgenerateStaticParams\b/.test(contents) ? 'static'
        : parts.some(part => part.startsWith('[')) ? 'request' : 'unknown';
      return { route: '/' + parts.join('/'), mode, source: frontendRoot + '/' + file,
        ...(clientSource ? { clientSource: frontendRoot + '/' + clientSource } : {}) };
    })
    .sort((a, b) => a.route.localeCompare(b.route));
  return { views, counts: { services: serviceNodes.length, workloads: workloads.length, infra: infra.length } };
}
