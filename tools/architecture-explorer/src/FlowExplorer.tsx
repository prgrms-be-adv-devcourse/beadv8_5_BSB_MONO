import { useEffect, useMemo, useRef, useState } from 'react';
import { Scene } from './Scene';
import { flows, flowView } from './flowData';

export function FlowExplorer() {
  const [flowIndex, setFlowIndex] = useState(0);
  const [stepIndex, setStepIndex] = useState(0);
  const [playing, setPlaying] = useState(false);
  const [started, setStarted] = useState(false);
  const clock = useRef({ flowIndex: 0, stepIndex: 0, elapsed: 0 });
  const flow = flows[flowIndex];
  const view = useMemo(() => flowView(flow), [flow]);
  const step = flow.steps[stepIndex];
  function selectNode(id: string) {
    const matches = flow.steps.flatMap((s, index) => (s.nodeId ?? s.id) === id ? [index] : []);
    const next = matches.find(index => index > stepIndex);
    chooseStep(next ?? matches[0] ?? stepIndex);
  }

  useEffect(() => {
    if (clock.current.flowIndex !== flowIndex || clock.current.stepIndex !== stepIndex) {
      clock.current = { flowIndex, stepIndex, elapsed: 0 };
    }
    if (!playing) return;
    const start = performance.now();
    let completed = false;
    const timer = window.setTimeout(() => {
      completed = true;
      if (stepIndex >= flow.steps.length - 2) {
        setStepIndex(flow.steps.length - 1);
        setPlaying(false);
      } else setStepIndex(i => i + 1);
    }, Math.max(0, 2000 - clock.current.elapsed));
    return () => {
      window.clearTimeout(timer);
      if (!completed) clock.current.elapsed = Math.min(2000, clock.current.elapsed + performance.now() - start);
    };
  }, [playing, stepIndex, flowIndex, flow]);

  function chooseFlow(index: number) {
    setFlowIndex(index);
    setStepIndex(0);
    setPlaying(false);
    setStarted(false);
  }
  function chooseStep(index: number) {
    setStepIndex(index);
    setPlaying(false);
    setStarted(false);
  }
  function togglePlay() {
    if (playing) setPlaying(false);
    else {
      if (stepIndex === flow.steps.length - 1) setStepIndex(0);
      setStarted(true);
      setPlaying(true);
    }
  }

  return <>
    <section className="stage">
      <div className="stage-heading">
        <div className="eyebrow">REQUEST & EVENT FLOW</div>
        <h1>플로우</h1>
        <p>코드에 정의된 통신 경로를 단계별로 살펴봅니다.</p>
        <div className="flow-tabs" aria-label="플로우 사례">
          {flows.map((item, index) => <button key={item.id} className={index === flowIndex ? 'flow-tab current' : 'flow-tab'}
            aria-pressed={index === flowIndex} onClick={() => chooseFlow(index)}>{item.title}</button>)}
        </div>
        <p>{flow.summary}</p>
        {flow.id === 'communication' && <div className="flow-legend">
          <span><i className="request-dot" /> 요청</span>
          <span><i className="response-dot" /> 응답</span>
          <span><i className="database-dot" /> DB 조회</span>
          <span><i className="contract-dot" /> DTO · 응답 형식</span>
        </div>}
      </div>
      <div className="canvas-wrap">
        <Scene key={flow.id} view={view} selected={step.nodeId ?? step.id} spread={0.25} showAll query="" flowStep={stepIndex}
          flowPlaying={playing} flowStarted={started}
          onSelect={selectNode} />
        <div className="canvas-hint">노드 선택 · 드래그 회전 · 휠 확대</div>
      </div>
      <div className="controls flow-controls">
        <button className="subtle" disabled={stepIndex === 0} onClick={() => chooseStep(stepIndex - 1)}>이전</button>
        <button className="subtle" onClick={togglePlay}>{playing ? '일시 정지' : '자동 재생'}</button>
        <button className="subtle" disabled={stepIndex === flow.steps.length - 1} onClick={() => chooseStep(stepIndex + 1)}>다음</button>
        <span>{stepIndex + 1} / {flow.steps.length}</span>
      </div>
    </section>
    <aside className="inspector">
      <div className="eyebrow">FLOW STEPS</div>
      <h2>{step.label}</h2>
      <p className="muted">{step.description}</p>
      <div className="detail-section"><h3>소스 위치</h3><code>{step.source}</code></div>
      <div className="detail-section">
        <h3>전체 단계</h3>
        <ol className="flow-steps">
          {flow.steps.map((item, index) => <li key={item.id}>
            <button className={index === stepIndex ? 'flow-step current' : 'flow-step'} aria-current={index === stepIndex ? 'step' : undefined}
              onClick={() => chooseStep(index)}><span>{index + 1}</span>{item.label}</button>
          </li>)}
        </ol>
      </div>
      <p className="footnote">소스에서 확인한 대표 경로입니다. 실제 요청이나 메시지를 실행하지 않습니다.</p>
    </aside>
  </>;
}
