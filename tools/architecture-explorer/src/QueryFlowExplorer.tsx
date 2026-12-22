import { useEffect, useMemo, useState, type ReactNode } from 'react';
import { Scene } from './Scene';
import type { ArchitectureNode, EdgeKind, View } from './types';

const root = 'frontend/src/';
const nodes: ArchitectureNode[] = [
  { id: 'ui', label: '화면 · useQuery', kind: 'frontend', layer: 2, position: [-6, 2, 0], source: root + 'views/race-list/ui/RaceListPage.tsx' },
  { id: 'key', label: 'Query Key', kind: 'contract', layer: 2, position: [-3, 2, 0], source: root + 'entities/race/api/race-api.ts' },
  { id: 'cache', label: 'Query Cache', kind: 'storage', layer: 2, position: [0, 2, 0], source: root + 'shared/api/query-client.ts' },
  { id: 'fetch', label: 'customFetch', kind: 'frontend', layer: 0, position: [0, 0, 0], source: root + 'shared/api/fetcher.ts' },
  { id: 'entry', label: 'Nginx / rewrite', kind: 'infra', layer: 0, position: [3, 0, 0], source: 'frontend/next.config.ts' },
  { id: 'gateway', label: 'Gateway', kind: 'infra', layer: 0, position: [6, 0, 0], source: 'backend/gateway/src/main/resources/application.yaml' },
  { id: 'product', label: 'product-service', kind: 'backend', layer: -2, position: [6, -2.5, 0], source: 'backend/product-service/src/main/resources/application-prod.yaml' },
];

type Step = { node: string; text: string; via?: EdgeKind };
const begin: Step[] = [
  { node: 'ui', text: '화면이 쿼리 데이터를 구독합니다.' },
  { node: 'key', text: '조회 조건으로 구성한 queryKey로 캐시 항목을 식별합니다.', via: 'layer' },
  { node: 'cache', text: '같은 키의 캐시와 dataUpdatedAt, 무효화 여부를 확인합니다.', via: 'layer' },
];
const network: Step[] = [
  { node: 'fetch', text: 'queryFn의 API 호출이 customFetch를 통과합니다.', via: 'http' },
  { node: 'entry', text: '브라우저는 /api 경로로 요청합니다. AWS는 Nginx, 로컬은 Next.js rewrite가 전달합니다.', via: 'http' },
  { node: 'gateway', text: 'Gateway가 상품 API 경로를 상품 서비스로 라우팅합니다.', via: 'http' },
  { node: 'product', text: '백엔드 서비스가 조회 결과를 응답합니다.', via: 'http' },
  { node: 'gateway', text: 'HTTP 응답이 Gateway를 통해 돌아옵니다.', via: 'response' },
  { node: 'entry', text: '응답이 브라우저 쪽으로 전달됩니다.', via: 'response' },
  { node: 'fetch', text: 'customFetch가 응답 본문을 반환합니다. 도메인 함수가 RsData의 data를 꺼냅니다.', via: 'response' },
  { node: 'cache', text: '성공한 결과가 같은 Query Key의 캐시에 저장되고 갱신 시각이 바뀝니다.', via: 'response' },
  { node: 'ui', text: '구독 중인 화면이 새 캐시 데이터로 갱신됩니다.', via: 'response' },
];
type Mode = 'fresh' | 'stale' | 'miss' | 'invalidated';
const scenarios: Record<Mode, { label: string; steps: Step[]; summary: string }> = {
  fresh: {
    label: 'Fresh 히트', summary: '유효한 캐시를 즉시 사용합니다. 이 마운트에서는 기본 설정상 재요청하지 않습니다.',
    steps: [...begin, { node: 'ui', text: '아직 fresh이므로 캐시 데이터를 바로 표시합니다. 네트워크 요청은 생략합니다.', via: 'response' }],
  },
  stale: {
    label: 'Stale 히트', summary: '기존 데이터를 먼저 보여 주고, 마운트 시 백그라운드에서 다시 조회합니다.',
    steps: [...begin,
      { node: 'ui', text: 'stale 데이터도 남아 있으므로 화면에 즉시 표시할 수 있습니다.', via: 'response' },
      { node: 'cache', text: 'stale 쿼리의 마운트가 기본 백그라운드 재조회를 시작합니다. 기존 데이터는 유지됩니다.', via: 'layer' },
      ...network],
  },
  miss: {
    label: '캐시 미스', summary: '같은 키의 데이터가 없어 첫 응답을 기다립니다.',
    steps: [...begin.map((step, index) => index === 2 ? { ...step, text: '해당 키에 저장된 데이터가 없습니다. 최초 조회를 시작합니다.' } : step), ...network],
  },
  invalidated: {
    label: '무효화 후', summary: 'invalidateQueries는 캐시를 stale로 표시합니다. 활성 쿼리는 기본적으로 재조회합니다.',
    steps: [
      { node: 'cache', text: '결제·취소 등 변경 후 invalidateQueries가 관련 키를 무효화합니다. 이 예시는 활성 쿼리입니다.' },
      ...network,
    ],
  },
};
const profiles = [
  { label: '대회 목록 · 기본값', seconds: 60, source: 'shared/api/query-client.ts', ui: 'views/race-list/ui/RaceListPage.tsx', call: 'productApi.search', service: 'product-service' },
  { label: '검색 제안', seconds: 30, source: 'entities/race/api/race-api.ts', ui: 'views/race-list/ui/RaceListPage.tsx', call: 'productApi.suggest', service: 'product-service' },
  { label: '대회 상세', seconds: 300, source: 'entities/race/api/race-api.ts', ui: 'views/cart/model/use-cart-lines.ts', call: 'fetchRaceDetail → productApi.findRace', service: 'product-service' },
  { label: '종목 이미지', seconds: 600, source: 'entities/race/api/race-api.ts', ui: 'views/my-tickets/model/use-ticket-cards.ts', call: 'fetchCourseFiles → fileApi.findByRef', service: 'file-service' },
];

export function QueryFlowExplorer({ tabs }: { tabs: ReactNode }) {
  const [profile, setProfile] = useState(0);
  const [present, setPresent] = useState(true);
  const [age, setAge] = useState(20);
  const [invalidated, setInvalidated] = useState(false);
  const [stepIndex, setStepIndex] = useState(0);
  const [playing, setPlaying] = useState(false);
  const [started, setStarted] = useState(false);
  const staleTime = profiles[profile].seconds;
  const mode: Mode = !present ? 'miss' : invalidated ? 'invalidated' : age < staleTime ? 'fresh' : 'stale';
  const scenario = scenarios[mode];
  const steps = useMemo(() => scenario.steps.map(s => {
    if (s.node === 'fetch' && s.via === 'http') return { ...s, text: 'queryFn이 ' + profiles[profile].call + '을 호출합니다. 요청이 customFetch를 통과합니다.' };
    if (s.node === 'product') return { ...s, text: profiles[profile].service + '가 조회 결과를 응답합니다.' };
    return s;
  }), [scenario, profile]);
  const sceneNodes = useMemo(() => nodes.map(n => n.id === 'ui' ? { ...n, source: root + profiles[profile].ui }
    : n.id === 'product' ? { ...n, label: profiles[profile].service,
      source: 'backend/' + profiles[profile].service + '/src/main/resources/application-prod.yaml' } : n), [profile]);
  const step = steps[stepIndex] ?? steps[0];
  const view = useMemo<View>(() => {
    const used = new Set(steps.map(s => s.node));
    const edges: View['edges'] = [];
    steps.slice(1).forEach((s, index) => {
      const from = steps[index].node, to = s.node, kind = s.via ?? 'layer';
      const id = [from, to, kind].join(':');
      if (!edges.some(edge => edge.id === id)) edges.push({ id, from, to, kind, source: nodes.find(n => n.id === to)!.source });
    });
    return { title: '쿼리 흐름', subtitle: '', nodes: sceneNodes.filter(n => used.has(n.id)), edges };
  }, [steps, sceneNodes]);
  const currentEdge = useMemo(() => {
    const next = stepIndex < steps.length - 1 ? stepIndex : stepIndex - 1;
    const from = steps[next]?.node, to = steps[next + 1]?.node, kind = steps[next + 1]?.via ?? 'layer';
    return Math.max(0, view.edges.findIndex(e => e.from === from && e.to === to && e.kind === kind));
  }, [stepIndex, steps, view]);
  useEffect(() => {
    if (!playing) return;
    const timer = window.setTimeout(() => {
      if (stepIndex >= steps.length - 2) {
        setStepIndex(steps.length - 1);
        setPlaying(false);
      } else setStepIndex(i => i + 1);
    }, 2000);
    return () => window.clearTimeout(timer);
  }, [playing, stepIndex, steps]);
  function reset() {
    setStepIndex(0);
    setPlaying(false);
    setStarted(false);
  }
  function choose(mode: Mode) {
    setPresent(mode !== 'miss');
    setInvalidated(mode === 'invalidated');
    setAge(mode === 'stale' ? staleTime + Math.ceil(staleTime / 2) : Math.floor(staleTime / 3));
    reset();
  }
  function chooseStep(index: number) {
    setStepIndex(index);
    setPlaying(false);
    setStarted(false);
  }
  function play() {
    if (playing) setPlaying(false);
    else {
      if (stepIndex === steps.length - 1) setStepIndex(0);
      setStarted(true);
      setPlaying(true);
    }
  }
  const nextNode = (id: string) => {
    const index = steps.findIndex((s, i) => i > stepIndex && s.node === id);
    chooseStep(index < 0 ? steps.findIndex(s => s.node === id) : index);
  };
  return <>
    <section className="stage">
      <div className="stage-heading">
        <div className="eyebrow">FRONTEND QUERY FLOW</div>
        <h1>쿼리 흐름</h1>
        <p>화면 마운트 시 캐시 상태에 따라 달라지는 요청 경로</p>
        {tabs}
        <div className="query-scenarios" aria-label="캐시 시나리오">
          {(Object.keys(scenarios) as Mode[]).map(id => <button key={id} className={'flow-tab' + (mode === id ? ' current' : '')}
            aria-pressed={mode === id} onClick={() => choose(id)}>{scenarios[id].label}</button>)}
        </div>
        <p>{scenario.summary}</p>
      </div>
      <div className="canvas-wrap">
        <Scene key={mode} view={view} selected={step.node} spread={0} showAll query="" flowStep={currentEdge}
          flowPlaying={playing} flowStarted={started} onSelect={nextNode} />
        <div className="canvas-hint">노드 선택 · 드래그 회전 · 휠 확대</div>
      </div>
      <div className="controls flow-controls">
          <button className="subtle" disabled={!stepIndex} onClick={() => chooseStep(stepIndex - 1)}>이전</button>
          <button className="subtle" onClick={play}>{playing ? '일시 정지' : '자동 재생'}</button>
          <button className="subtle" disabled={stepIndex === steps.length - 1} onClick={() => chooseStep(stepIndex + 1)}>다음</button>
          <span>{stepIndex + 1} / {steps.length}</span>
      </div>
    </section>
    <aside className="inspector">
      <div className="eyebrow">QUERY STEPS</div>
      <h2>{sceneNodes.find(n => n.id === step.node)?.label}</h2>
      <p className="muted">{step.text}</p>
      <div className="detail-section query-inspector">
        <h3>캐시 상태 실험</h3>
        <div className="query-settings">
          <label>쿼리 <select value={profile} onChange={e => {
            const next = Number(e.target.value);
            setAge(Math.min(age, profiles[next].seconds * 2));
            setProfile(next);
            reset();
          }}>{profiles.map((p, i) => <option key={p.label} value={i}>{p.label}</option>)}</select></label>
          <span>staleTime {staleTime}초</span>
        </div>
        {present && <div className="freshness">
          <div className="freshness-labels"><span>Fresh &lt; {staleTime}초</span><span>Stale ≥ {staleTime}초</span></div>
          <div className="freshness-track"><i style={{ left: Math.min(100, age / (staleTime * 2) * 100) + '%' }} /></div>
          <label>경과 {age}초 <input aria-label="데이터 경과 시간" type="range" min="0" max={staleTime * 2} value={age}
            onChange={e => { setAge(Number(e.target.value)); reset(); }} /></label>
          <label><input type="checkbox" checked={invalidated} onChange={e => { setInvalidated(e.target.checked); reset(); }} /> 무효화</label>
        </div>}
      </div>
      <div className="detail-section"><h3>소스 위치</h3><code>{sceneNodes.find(n => n.id === step.node)?.source}</code></div>
      <div className="detail-section"><h3>전체 단계</h3>
        <ol className="flow-steps">{steps.map((s, index) => <li key={index}>
          <button className={'flow-step' + (index === stepIndex ? ' current' : '')} onClick={() => chooseStep(index)}>
            <span>{index + 1}</span>{sceneNodes.find(n => n.id === s.node)?.label}
          </button>
        </li>)}</ol>
      </div>
      <p className="footnote">fresh는 갱신 시각부터 staleTime까지입니다. 만료 자체가 즉시 요청을 일으키지는 않습니다. 마운트, 창 포커스, 재연결 등 설정된 조건에서 재조회합니다. SSR에서 받은 캐시도 갱신 시각을 유지합니다.</p>
      <div className="detail-section"><h3>쿼리 설정 근거</h3><code>{root + profiles[profile].source}</code></div>
    </aside>
  </>;
}
