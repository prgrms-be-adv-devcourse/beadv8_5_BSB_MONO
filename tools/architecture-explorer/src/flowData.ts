import type { EdgeKind, Kind, View } from './types';

type Step = { id: string; nodeId?: string; layer?: number; label: string; kind: Kind; description: string; source: string; via?: EdgeKind };
type Flow = { id: string; title: string; summary: string; steps: Step[] };

const java = (service: string, path: string) =>
  'backend/' + service + '/src/main/java/com/bukang/' + service.replace('-service', '') + '/' + path + '.java';

export const flows: Flow[] = [
  {
    id: 'communication', title: '프론트와 백엔드 통신',
    summary: '대회 상세 조회의 요청, DB 조회, DTO 변환과 브라우저 응답',
    steps: [
      { id: 'web', layer: 8, label: 'Next.js Web', kind: 'frontend', source: 'frontend/src/entities/race/api/race-api.ts',
        description: '대회 상세 화면이 productApi.findRace로 데이터를 요청합니다. 브라우저에서 실행되는 조회를 예로 듭니다.' },
      { id: 'fetch', layer: 7, label: 'customFetch', kind: 'frontend', source: 'frontend/src/shared/api/fetcher.ts', via: 'layer',
        description: '공통 요청 함수가 브라우저 요청을 보내고 응답 본문과 오류를 처리합니다. 주소는 /api/v1/product/races/{id}입니다.' },
      { id: 'nginx', layer: 6, label: 'Nginx', kind: 'infra', source: 'backend/docker/nginx/routes.conf', via: 'http',
        description: '운영 Nginx가 /api 요청을 Gateway로 전달합니다. 로컬 개발에서는 Next.js의 rewrite가 Gateway로 전달할 수 있습니다.' },
      { id: 'gateway', layer: 5, label: 'Gateway', kind: 'infra', source: 'backend/gateway/src/main/resources/application.yaml', via: 'http',
        description: '/api/v1/product/** 경로를 상품 서비스로 전달합니다. 인증 필터는 공개 경로와 토큰을 확인합니다.' },
      { id: 'controller', layer: 4, label: 'Race Controller', kind: 'backend', source: java('product-service', 'in/ApiV1RaceController'), via: 'http',
        description: 'findRace가 대회 ID와 선택적인 회원 ID를 받아 ProductFacade를 호출합니다.' },
      { id: 'facade', layer: 3, label: 'ProductFacade', kind: 'backend', source: java('product-service', 'app/ProductFacade'), via: 'layer',
        description: '상품 서비스의 진입점이 RaceQueryUseCase.findDetail을 호출합니다.' },
      { id: 'query', layer: 2, label: 'RaceQueryUseCase', kind: 'backend', source: java('product-service', 'app/RaceQueryUseCase'), via: 'layer',
        description: '대회를 조회하고 요청한 회원에게 공개 가능한지 확인합니다.' },
      { id: 'repository', layer: 1, label: 'RaceRepository', kind: 'backend', source: java('product-service', 'out/RaceRepository'), via: 'layer',
        description: 'JpaRepository의 findById로 Race 엔티티를 조회합니다.' },
      { id: 'db', layer: 0, label: 'MySQL', kind: 'storage', source: 'backend/product-service/src/main/resources/application-prod.yaml', via: 'storage',
        description: 'MySQL에서 대회 데이터를 읽습니다. JPA가 조회 결과를 Race 엔티티로 매핑합니다.' },
      { id: 'repository-return', nodeId: 'repository', label: 'RaceRepository', kind: 'backend', source: java('product-service', 'out/RaceRepository'), via: 'response',
        description: 'Repository가 Optional<Race>를 조회 로직에 돌려줍니다.' },
      { id: 'query-return', nodeId: 'query', label: 'RaceQueryUseCase', kind: 'backend', source: java('product-service', 'app/RaceQueryUseCase'), via: 'response',
        description: '공개 범위를 확인한 뒤 RaceDetailDto.from(race)를 호출합니다. 조회할 수 없으면 404로 처리합니다.' },
      { id: 'dto', layer: 2, label: 'RaceDetailDto', kind: 'contract', source: java('product-service', 'dto/RaceDetailDto'), via: 'response',
        description: 'Race 엔티티의 제목, 일정, 판매자와 종목 정보를 응답 DTO로 변환합니다.' },
      { id: 'facade-return', nodeId: 'facade', label: 'ProductFacade', kind: 'backend', source: java('product-service', 'app/ProductFacade'), via: 'response',
        description: '조회 결과 RaceDetailDto가 Facade를 거쳐 Controller로 반환됩니다.' },
      { id: 'controller-return', nodeId: 'controller', label: 'Race Controller', kind: 'backend', source: java('product-service', 'in/ApiV1RaceController'), via: 'response',
        description: 'Controller가 DTO를 RsData.of로 감싸 HTTP 200 응답을 만듭니다.' },
      { id: 'rsdata', layer: 4, label: 'RsData<RaceDetailDto>', kind: 'contract', source: 'backend/common/src/main/java/com/bukang/common/global/rsdata/RsData.java', via: 'response',
        description: 'status, code, message, data 형태의 응답이 JSON으로 직렬화됩니다.' },
      { id: 'gateway-return', nodeId: 'gateway', label: 'Gateway', kind: 'infra', source: 'backend/gateway/src/main/resources/application.yaml', via: 'response',
        description: 'Gateway가 상품 서비스의 HTTP 응답을 호출한 쪽으로 전달합니다.' },
      { id: 'nginx-return', nodeId: 'nginx', label: 'Nginx', kind: 'infra', source: 'backend/docker/nginx/routes.conf', via: 'response',
        description: 'Nginx가 응답을 브라우저로 돌려줍니다.' },
      { id: 'fetch-return', nodeId: 'fetch', label: 'customFetch', kind: 'frontend', source: 'frontend/src/shared/api/fetcher.ts', via: 'response',
        description: 'customFetch가 JSON 본문을 읽고 반환합니다. 프론트 API 호출부의 unwrapData가 data를 꺼냅니다.' },
      { id: 'web-return', nodeId: 'web', label: 'Next.js Web', kind: 'frontend', source: 'frontend/src/entities/race/api/race-api.ts', via: 'response',
        description: '화면이 DTO를 사용합니다. 상세 화면의 fetchRaceDetail은 종목 이미지도 별도로 조회하고 toRaceDetail로 변환합니다.' },
    ],
  },
  {
    id: 'request', title: '요청 처리 순서',
    summary: '내 주문 목록 GET 요청이 서비스 내부에서 처리되는 순서',
    steps: [
      { id: 'nginx', label: 'Nginx', kind: 'infra', source: 'backend/docker/nginx/routes.conf',
        description: 'GET /api/v1/order/orders 요청을 받아 경로를 유지한 채 Gateway로 전달합니다.' },
      { id: 'gateway', label: 'Gateway', kind: 'infra', source: 'backend/gateway/src/main/resources/application.yaml', via: 'http',
        description: '/api/v1/order/** 라우트를 선택합니다. 인증 필터가 토큰을 확인하고 회원 ID를 전달합니다.' },
      { id: 'controller', label: 'Order Controller', kind: 'backend', source: java('order-service', 'in/ApiV1OrderController'), via: 'http',
        description: 'findMine이 회원 ID와 페이지 조건을 받아 OrderFacade에 조회를 요청합니다.' },
      { id: 'query', label: 'OrderQueryUseCase', kind: 'backend', source: java('order-service', 'app/OrderQueryUseCase'), via: 'layer',
        description: '조회 조건을 확인하고 OrderQueryRepository.findMine을 호출합니다. Facade 호출은 이 단계에 포함했습니다.' },
      { id: 'db', label: 'MySQL', kind: 'storage', source: java('order-service', 'out/OrderQueryRepository'), via: 'storage',
        description: '저장소가 주문을 조회합니다. 결과는 DTO로 변환되어 Controller와 Gateway를 거쳐 응답됩니다.' },
    ],
  },
  {
    id: 'event', title: 'Kafka 이벤트 전파',
    summary: '대회 취소 이벤트가 상품 서비스에서 주문 서비스로 전달되는 과정',
    steps: [
      { id: 'product-service', label: 'product-service', kind: 'backend', source: java('product-service', 'app/ProductFacade'),
        description: '대회를 취소할 때 ORDER_RACE_CANCEL 이벤트를 아웃박스에 추가합니다.' },
      { id: 'outbox', label: 'Outbox', kind: 'backend', source: java('product-service', 'app/ProductOutboxKafkaAppendUseCase'), via: 'layer',
        description: '대회 변경과 같은 트랜잭션에서 메시지를 PENDING 상태로 저장합니다.' },
      { id: 'relay', label: 'Outbox Relay', kind: 'backend', source: java('product-service', 'app/ProductOutboxKafkaRelayUseCase'), via: 'layer',
        description: '스케줄러가 릴레이를 실행합니다. 릴레이는 Kafka에 전송하고 브로커 응답을 받은 뒤 SENT로 기록합니다.' },
      { id: 'kafka', label: 'Redpanda', kind: 'storage', source: 'backend/common/src/main/java/com/bukang/common/shared/kafka/KafkaTopics.java', via: 'broker',
        description: 'order.race.cancel 토픽에 메시지가 전달됩니다. Redpanda는 Kafka API로 메시지를 받습니다.' },
      { id: 'consumer', label: 'Order Consumer', kind: 'backend', source: java('order-service', 'in/OrderKafkaConsumer'), via: 'broker',
        description: 'order 그룹의 @KafkaListener가 메시지를 받습니다. 처리 이력을 확인하고 실패 시 재시도하도록 구성되어 있습니다.' },
      { id: 'refund', label: '환불 처리', kind: 'backend', source: java('order-service', 'app/RaceCancelRefundUseCase'), via: 'layer',
        description: '주문 서비스가 취소된 대회의 주문을 확인하고 환불을 진행합니다. 성공한 메시지의 처리 이력은 Consumer에서 기록합니다.' },
    ],
  },
];

export function flowView(flow: Flow): View {
  if (flow.id === 'communication') {
    const positions: Record<string, [number, number, number]> = {
      web: [-8, 1.4, -1.5], fetch: [-8, 0.7, 1.4],
      nginx: [-4.5, 1.4, -1.5], gateway: [-4.5, 0.7, 1.4],
      controller: [-0.8, 1.7, -2.7], facade: [-0.8, 1.3, -0.9],
      query: [-0.8, 0.9, 0.9], repository: [-0.8, 0.5, 2.7],
      dto: [2.1, 1.2, 0.9], rsdata: [2.1, 1.8, -2.7], db: [5.6, 0.5, 2.7],
    };
    const nodes = new Map<string, View['nodes'][number]>();
    flow.steps.forEach((step, index) => {
      const id = step.nodeId ?? step.id;
      if (!nodes.has(id)) nodes.set(id, {
        id, label: step.label, kind: step.kind, source: step.source,
        layer: flow.steps.length - index, position: positions[id],
      });
    });
    return {
      title: flow.title, subtitle: flow.summary, nodes: [...nodes.values()],
      edges: flow.steps.slice(1).map((step, index) => ({
        id: flow.steps[index].id + ':' + step.id, from: flow.steps[index].nodeId ?? flow.steps[index].id, to: step.nodeId ?? step.id,
        kind: step.via ?? 'http', source: step.source,
      })),
    };
  }
  const nodes = new Map<string, View['nodes'][number]>();
  flow.steps.forEach((step, index) => {
    const id = step.nodeId ?? step.id;
    if (!nodes.has(id)) nodes.set(id, {
      id, label: step.label, kind: step.kind, source: step.source, layer: step.layer ?? flow.steps.length - index,
    });
  });
  return {
    title: flow.title, subtitle: flow.summary,
    nodes: [...nodes.values()],
    edges: flow.steps.slice(1).map((step, index) => ({
      id: flow.steps[index].id + ':' + step.id, from: flow.steps[index].nodeId ?? flow.steps[index].id, to: step.nodeId ?? step.id,
      kind: step.via ?? 'http', source: step.source,
    })),
  };
}
