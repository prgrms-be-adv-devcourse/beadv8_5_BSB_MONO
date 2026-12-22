import { useMemo, useState } from 'react';
import { createRoot } from 'react-dom/client';
import architecture from 'virtual:architecture';
import { colors, Scene } from './Scene';
import { FlowExplorer } from './FlowExplorer';
import { QueryFlowExplorer } from './QueryFlowExplorer';
import type { EdgeKind, Kind, RenderRoute } from './types';
import './style.css';

const navigation = [
  { id: 'system', label: '시스템', icon: 'system' },
  { id: 'infrastructure', label: '인프라', icon: 'infra' },
  { id: 'frontend', label: '프론트엔드', icon: 'front' },
  { id: 'backend', label: '백엔드', icon: 'back' },
  { id: 'flow', label: '플로우', icon: 'flow' },
] as const;
const paths: Record<string, string> = {
  system: 'M12 2 22 7 12 12 2 7 12 2Zm-10 9 10 5 10-5M2 16l10 5 10-5',
  infra: 'M3 4h18v6H3zM3 14h18v6H3zM6 7h2m-2 10h2',
  front: 'M3 4h18v16H3zM3 8h18m-14 4-2 2 2 2m10-4 2 2-2 2',
  back: 'M12 2 21 7v10l-9 5-9-5V7zM3 7l9 5 9-5m-9 5v10',
  flow: 'M4 5h6v5H4zM14 14h6v5h-6zM10 7.5h5a2 2 0 0 1 2 2V14m-3-3 3 3 3-3',
  search: 'M10 3a7 7 0 1 0 0 14 7 7 0 0 0 0-14Zm5 12 6 6',
  reset: 'M3 11a9 9 0 1 1 2 7M3 4v7h7',
  arrow: 'M4 12h15m-6-6 6 6-6 6',
  cube: 'M12 2 22 7v10l-10 5-10-5V7zM2 7l10 5 10-5m-10 5v10',
};
function Icon({ name, size = 18 }: { name: string; size?: number }) {
  return <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true"><path d={paths[name]} /></svg>;
}
const kindNames: Record<Kind, string> = { frontend: '프론트엔드', backend: '백엔드', infra: '인프라', storage: '데이터', contract: '데이터 형식' };
const edgeNames: Record<EdgeKind, string> = { http: 'HTTP', storage: '데이터', broker: '메시지 브로커', deploy: '배치', layer: '계층', response: '응답' };
const frontendTabs = [
  { id: 'frontend', label: '구성' },
  { id: 'frontend/@rendering', label: '렌더링' },
  { id: 'frontend/@state', label: '캐시·상태' },
  { id: 'frontend/@query-flow', label: '쿼리 흐름' },
  { id: 'frontend/@analytics', label: 'GA4·GTM' },
  { id: 'frontend/@orval', label: 'OpenAPI·Orval' },
];
const routeModes: { id: RenderRoute['mode']; label: string }[] = [
  { id: 'request', label: '요청 의존 · SSR 후보' },
  { id: 'static', label: '정적 생성 · SSG 후보' },
  { id: 'client', label: '클라이언트 조회 예시' },
  { id: 'unknown', label: '빌드 확인 필요' },
];

function RouteInventory({ routes }: { routes: RenderRoute[] }) {
  return <div className="detail-section">
    <h3>라우트별 렌더링 근거</h3>
    <p className="muted">페이지 소스 기준 추정입니다. 레이아웃과 빌드 결과에 따라 실제 방식은 달라질 수 있습니다.</p>
    {routeModes.map(mode => {
      const matches = routes.filter(route => route.mode === mode.id);
      return matches.length > 0 && <details className="route-group" key={mode.id}>
        <summary>{mode.label} <small>{matches.length}</small></summary>
        {matches.map(route => <div className="route-entry" key={route.source}>
          <strong>{route.route}</strong><code>{route.source}</code>
          {route.clientSource && <><small>클라이언트 조회 코드</small><code>{route.clientSource}</code></>}
        </div>)}
      </details>;
    })}
  </div>;
}

function App() {
  const [viewId, setViewId] = useState('system');
  const [selected, setSelected] = useState<string | null>(null);
  const [history, setHistory] = useState<string[]>([]);
  const [query, setQuery] = useState('');
  const [spread, setSpread] = useState(0.45);
  const [showAll, setShowAll] = useState(false);
  const [reset, setReset] = useState(0);
  const view = architecture.views[viewId] ?? architecture.views.system;
  const node = view.nodes.find(n => n.id === selected);
  const matches = useMemo(() => view.nodes.filter(n => n.label.toLowerCase().includes(query.toLowerCase())), [view, query]);
  const links = view.edges.filter(e => e.from === selected || e.to === selected);
  const rootView = viewId.split('/')[0];
  function navigate(id: string, drill = false) {
    if (id !== 'flow' && !architecture.views[id]) return;
    setHistory(old => drill ? [...old, viewId] : []);
    setViewId(id);
    setSelected(null);
    setQuery('');
    setReset(n => n + 1);
  }
  function back() {
    const previous = history[history.length - 1];
    if (!previous) return;
    setViewId(previous);
    setHistory(h => h.slice(0, -1));
    setSelected(null);
    setQuery('');
    setReset(n => n + 1);
  }
  function resetView() {
    setSelected(null);
    setQuery('');
    setSpread(0.45);
    setShowAll(false);
    setReset(n => n + 1);
  }
  const frontendTabBar = <div className="flow-tabs" aria-label="프론트엔드 관점">
    {frontendTabs.map(tab => <button key={tab.id} className={tab.id === viewId ? 'flow-tab current' : 'flow-tab'}
      aria-pressed={tab.id === viewId} onClick={() => navigate(tab.id)}>{tab.label}</button>)}
  </div>;

  return <div className="app">
    <header className="topbar">
      <div className="brand"><div className="brand-mark"><Icon name="cube" size={25} /></div><div><strong>CrewRun</strong><span>Architecture Explorer</span></div></div>
      <div className="status"><i /> 저장소 스냅샷 <span className="status-divider" /> LOCAL</div>
    </header>
    <main className="workspace">
      <aside className="sidebar">
        <div className="eyebrow">EXPLORER</div>
        <nav aria-label="아키텍처 뷰">
          {navigation.map(item => <button key={item.id} className={'nav-item ' + (rootView === item.id ? 'current' : '')} onClick={() => navigate(item.id)}>
            <Icon name={item.icon} /><span>{item.label}</span>
          </button>)}
        </nav>
        {viewId !== 'flow' && viewId !== 'frontend/@query-flow' && <div className="sidebar-section">
          <div className="eyebrow">현재 뷰 검색</div>
          <label className="search"><Icon name="search" size={16} /><input value={query} onChange={e => setQuery(e.target.value)} placeholder="노드 검색" /></label>
          <div className="node-list">
            {matches.map(n => <button key={n.id} className={'list-item ' + (selected === n.id ? 'chosen' : '')} onClick={() => setSelected(n.id)}>
              <i style={{ background: colors[n.kind] }} /><span>{n.label}</span>
            </button>)}
            {matches.length === 0 && <p className="empty">검색 결과가 없습니다.</p>}
          </div>
        </div>}
        <div className="sidebar-footer">BUKANG / MONOREPO</div>
      </aside>
      {viewId === 'flow' ? <FlowExplorer /> : viewId === 'frontend/@query-flow' ? <QueryFlowExplorer tabs={frontendTabBar} /> : <>
      <section className="stage">
        <div className="stage-heading">
          <div className="eyebrow">ARCHITECTURE VIEW</div>
          <div className="heading-row"><h1>{view.title}</h1>{history.length > 0 && <button className="subtle" onClick={back}>← 뒤로</button>}</div>
          <p>{view.subtitle}</p>
          {frontendTabs.some(tab => tab.id === viewId) && frontendTabBar}
        </div>
        <div className="canvas-wrap">
          <Scene key={reset} view={view} selected={selected} spread={spread} showAll={showAll} query={query} onSelect={setSelected} />
          <div className="canvas-hint">드래그 회전 · 휠 확대 · 우클릭 이동</div>
        </div>
        <div className="controls">
          <label className="spread"><span>계층 분리</span><input type="range" min="0" max="1" step="0.01" value={spread} onChange={e => setSpread(Number(e.target.value))} /></label>
          <label className="toggle"><input type="checkbox" checked={showAll} onChange={e => setShowAll(e.target.checked)} /> 모든 연결</label>
          <button className="subtle" onClick={resetView}><Icon name="reset" size={15} /> 초기화</button>
        </div>
      </section>
      <aside className="inspector">
        <div className="eyebrow">INSPECTOR</div>
        {node ? <>
          <div className="kind-tag" style={{ color: colors[node.kind], borderColor: colors[node.kind] + '55' }}>{kindNames[node.kind]}</div>
          <h2>{node.label}</h2>
          {node.description && <p className="muted">{node.description}</p>}
          {node.port && <p className="muted">포트 {node.port}</p>}
          <div className="detail-section"><h3>소스 위치</h3><code>{node.source}</code></div>
          {node.examples && node.examples.length > 0 && <div className="detail-section">
            <h3>대표 구성 파일 <small>{node.fileCount}개</small></h3>
            {node.examples.map(file => <p key={file}><code>{file}</code></p>)}
          </div>}
          {node.detail && architecture.views[node.detail] && <button className="primary" onClick={() => navigate(node.detail!, true)}>내부 구조 보기 <Icon name="arrow" size={16} /></button>}
          <div className="detail-section"><h3>연결 <small>{links.length}</small></h3>
            {links.length === 0 && <p className="muted">이 뷰에 표시된 연결이 없습니다.</p>}
            {links.map(link => {
              const other = view.nodes.find(n => n.id === (link.from === selected ? link.to : link.from));
              return <button key={link.id} className="connection" onClick={() => setSelected(other?.id ?? null)} title={link.source}>
                <span>{link.from === selected ? '→' : '←'} {other?.label}</span><small>{edgeNames[link.kind]}</small>
              </button>;
            })}
          </div>
        </> : <>
          <h2>전체 보기</h2>
          <p className="muted">{viewId === 'frontend'
            ? 'Next.js가 URL에 맞는 화면을 선택하고, 화면은 기능과 도메인 및 공통 기반을 조합합니다.'
            : '노드를 선택하면 소스 위치와 연결을 확인할 수 있습니다.'}</p>
          <div className="stats"><div><strong>{view.nodes.length}</strong><span>노드</span></div><div><strong>{view.edges.length}</strong><span>연결</span></div></div>
          {viewId === 'frontend' && <div className="detail-section">
            <h3>구조 읽기</h3>
            <p className="muted">App Router가 Shop, Seller, Admin, Auth, Desktop 라우트를 구성합니다.</p>
            <p className="muted">Views와 Widgets가 화면을 조립하고 Features와 Entities가 사용자 행동과 도메인을 담당합니다.</p>
            <p className="muted">Shared는 공통 UI와 API를 제공합니다. API 요청은 Gateway로 전달됩니다.</p>
            <p className="footnote">선은 라우팅, 대표 import 의존성, API 연결을 나타냅니다. 모든 연결 옵션으로 추가 의존성을 볼 수 있습니다.</p>
          </div>}
          {viewId === 'frontend/@orval' && <div className="detail-section">
            <h3>생성과 사용</h3>
            <p className="muted">OpenAPI와 보충 명세를 Orval이 읽어 서비스별 코드를 생성합니다.</p>
            <p className="muted">화면은 도메인 API를 통해 생성 타입과 요청 함수를 사용합니다. 폼은 Zod, 목 응답은 MSW를 사용합니다.</p>
            <p className="footnote">상품 서비스를 예로 표시했습니다. 생성 코드는 커밋되며 실제 요청은 customFetch를 거칩니다.</p>
          </div>}
        </>}
        {view.routes && <RouteInventory routes={view.routes} />}
        <div className="detail-section legend"><h3>범례</h3>
          {(Object.keys(colors) as Kind[]).map(kind => <div key={kind}><i style={{ background: colors[kind] }} />{kindNames[kind]}</div>)}
        </div>
        <p className="footnote">저장소 설정과 디렉터리 기준입니다. 실행 중인 서버 상태는 표시하지 않습니다.</p>
      </aside>
      </>}
    </main>
  </div>;
}

createRoot(document.getElementById('root')!).render(<App />);
