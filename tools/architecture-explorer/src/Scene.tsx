import { useEffect, useLayoutEffect, useMemo, useRef, useState } from 'react';
import { Canvas, useFrame, useThree } from '@react-three/fiber';
import { Edges, Html, Line, OrbitControls } from '@react-three/drei';
import { AdditiveBlending, Box3, BufferGeometry, CanvasTexture, Group, OrthographicCamera, Shape, Sprite, SRGBColorSpace, Vector3 } from 'three';
import type { ArchitectureNode, View } from './types';

export const colors = {
  frontend: '#48bfff',
  backend: '#24d4b0',
  infra: '#f3ad59',
  storage: '#aa92ff',
  contract: '#ef95ce',
};

type Position = [number, number, number];
type Placed = { node: ArchitectureNode; position: Position };

const flowZones = [
  { label: '프론트엔드', x: -8, z: 0.1, width: 3.1, depth: 6.4, color: '#48bfff' },
  { label: '진입 경로', x: -4.5, z: 0.1, width: 3.1, depth: 6.4, color: '#f3ad59' },
  { label: '상품 서비스', x: 0.1, z: 0.4, width: 5.6, depth: 9, color: '#24d4b0' },
  { label: '데이터베이스', x: 5.6, z: 2.7, width: 3.1, depth: 2.6, color: '#aa92ff' },
];

const logos: Record<string, string[]> = {
  nginx: ['nginx'], web: ['nextjs'], db: ['mysql'], redis: ['redis'], kafka: ['redpanda'],
  'front:overview:router': ['nextjs'],
  elasticsearch: ['elasticsearch'], s3: ['aws'], traefik: ['traefik'], main: ['ec2'], data: ['ec2'],
  monitor: ['grafana', 'prometheus'],
};
const noLogos: string[] = [];
const documentShape = new Shape();
documentShape.moveTo(-0.88, -0.34);
documentShape.lineTo(0.88, -0.34);
documentShape.lineTo(0.88, 0.12);
documentShape.lineTo(0.66, 0.34);
documentShape.lineTo(-0.88, 0.34);
documentShape.closePath();
type LabelEntry = { sprite: Sprite; width: number; height: number; position: Position; selected: boolean };
type LabelRegistry = Map<string, LabelEntry>;

function FlowSignal({ points, color, playing }: {
  points: Position[]; color: string; playing: boolean;
}) {
  const group = useRef<Group>(null);
  const elapsed = useRef(0);
  useFrame((_, delta) => {
    if (!group.current) return;
    if (playing) elapsed.current += delta;
    const progress = Math.min(elapsed.current / 1.75, 1);
    group.current.children.forEach((dot, index) => {
      const t = Math.max(0, progress - index * 0.018);
      dot.visible = index === 0 || t > 0;
      const segment = t * (points.length - 1);
      const segmentIndex = Math.min(Math.floor(segment), points.length - 2);
      dot.position.set(...points[segmentIndex]).lerp(new Vector3(...points[segmentIndex + 1]), segment - segmentIndex);
    });
  });
  return <group ref={group} renderOrder={1100}>
    {Array.from({ length: 9 }, (_, index) => <group key={index}>
      <mesh>
        <sphereGeometry args={[index === 0 ? 0.11 : 0.075 * (1 - index / 10), 12, 12]} />
        <meshBasicMaterial color={index === 0 ? '#ffffff' : color} transparent opacity={1 - index / 10} depthTest={false} toneMapped={false} />
      </mesh>
      {index === 0 && [0.21, 0.36].map(radius => <mesh key={radius}>
        <sphereGeometry args={[radius, 16, 16]} />
        <meshBasicMaterial color={color} transparent opacity={radius === 0.21 ? 0.42 : 0.16}
          blending={AdditiveBlending} depthTest={false} depthWrite={false} toneMapped={false} />
      </mesh>)}
    </group>)}
  </group>;
}

function NodeLabel({ id, position, registry, label, icons, selected, dimmed }: {
  id: string; position: Position; registry: LabelRegistry;
  label: string; icons: string[]; selected: boolean; dimmed: boolean;
}) {
  const sprite = useRef<Sprite>(null);
  const { texture, width, height, draw, images } = useMemo(() => {
    const canvas = document.createElement('canvas');
    const context = canvas.getContext('2d')!;
    const font = '600 13px system-ui, sans-serif';
    context.font = font;
    const width = Math.ceil(context.measureText(label).width) + 16 + icons.length * 21;
    const height = 26;
    canvas.width = width * 2;
    canvas.height = height * 2;
    const texture = new CanvasTexture(canvas);
    texture.colorSpace = SRGBColorSpace;
    const images: HTMLImageElement[] = [];
    function draw() {
      context.setTransform(2, 0, 0, 2, 0, 0);
      context.clearRect(0, 0, width, height);
      context.fillStyle = '#111c29';
      context.beginPath();
      context.roundRect(0, 0, width, height, 5);
      context.fill();
      context.strokeStyle = '#41526a';
      context.stroke();
      images.forEach((image, index) => {
        if (!image.complete || !image.naturalWidth) return;
        const x = 5 + index * 21;
        context.fillStyle = '#e6edf5';
        context.fillRect(x, 5, 17, 16);
        context.drawImage(image, x + 1, 6, 15, 14);
      });
      context.font = font;
      context.textBaseline = 'middle';
      context.fillStyle = '#eef6ff';
      context.fillText(label, 8 + icons.length * 21, height / 2);
      texture.needsUpdate = true;
    }
    for (const icon of icons) {
      const image = new Image();
      image.src = '/logos/' + icon + '.svg';
      images.push(image);
    }
    draw();
    return { texture, width, height, draw, images };
  }, [label, icons]);

  useEffect(() => {
    for (const image of images) image.addEventListener('load', draw);
    draw();
    return () => {
      for (const image of images) image.removeEventListener('load', draw);
      texture.dispose();
    };
  }, [images, draw, texture]);

  useLayoutEffect(() => {
    if (!sprite.current) return;
    registry.set(id, { sprite: sprite.current, width, height, position, selected });
    return () => { registry.delete(id); };
  }, [id, registry, width, height, position, selected]);

  return <sprite ref={sprite} position={[0, 0.48, 0]} renderOrder={selected ? 1001 : 1000} raycast={() => {}}>
    <spriteMaterial map={texture} transparent opacity={dimmed ? 0.65 : 1} depthTest={false} depthWrite={false} toneMapped={false} />
  </sprite>;
}

function place(view: View, spread: number): Placed[] {
  if (view.nodes.every(node => node.position)) {
    return view.nodes.map(node => ({ node, position: node.position! }));
  }
  const layers = [...new Set(view.nodes.map(n => n.layer))].sort((a, b) => a - b);
  const result: Placed[] = [];
  for (const [level, layer] of layers.entries()) {
    const nodes = view.nodes.filter(n => n.layer === layer);
    const columns = Math.min(8, Math.ceil(Math.sqrt(nodes.length * 1.35)));
    const rows = Math.ceil(nodes.length / columns);
    nodes.forEach((node, i) => {
      const row = Math.floor(i / columns);
      const rowSize = Math.min(columns, nodes.length - row * columns);
      result.push({
        node,
        position: [
          (i % columns - (rowSize - 1) / 2) * 2.65,
          (level - (layers.length - 1) / 2) * (2.3 + spread * 2.4),
          (row - (rows - 1) / 2) * 2.05,
        ],
      });
    });
  }
  return result;
}

function Fit({ placed }: { placed: Placed[] }) {
  const { camera, size, invalidate } = useThree();
  useLayoutEffect(() => {
    const ortho = camera as OrthographicCamera;
    ortho.updateMatrixWorld();
    const bounds = new Box3();
    for (const { position } of placed) {
      for (const x of [-1.18, 1.18]) for (const y of [-0.3, 0.65]) for (const z of [-0.65, 0.65]) {
        const point = new Vector3(position[0] + x, position[1] + y, position[2] + z);
        point.applyMatrix4(ortho.matrixWorldInverse);
        bounds.expandByPoint(point);
      }
    }
    if (placed[0]?.node.id === 'web' && placed[0].node.position) {
      for (const zone of flowZones) {
        for (const x of [-zone.width / 2, zone.width / 2]) for (const z of [-zone.depth / 2, zone.depth / 2]) {
          bounds.expandByPoint(new Vector3(zone.x + x, -0.45, zone.z + z).applyMatrix4(ortho.matrixWorldInverse));
        }
      }
    }
    if (bounds.isEmpty()) return;
    const dimensions = bounds.getSize(new Vector3());
    ortho.zoom = Math.min(size.width / (dimensions.x + 2), size.height / (dimensions.y + 2)) * 0.86;
    ortho.updateProjectionMatrix();
    invalidate();
  }, [camera, size, placed, invalidate]);
  return null;
}

function FlowZones() {
  return <>{flowZones.map(zone => <group key={zone.label} position={[zone.x, -0.45, zone.z]}>
    <mesh rotation={[-Math.PI / 2, 0, 0]}>
      <planeGeometry args={[zone.width, zone.depth]} />
      <meshBasicMaterial color={zone.color} transparent opacity={0.045} depthWrite={false} />
      <Edges color={zone.color} />
    </mesh>
    <Html position={[0, 0.03, zone.depth / 2 + 0.25]} center zIndexRange={[0, 0]} style={{ pointerEvents: 'none' }}>
      <span className="flow-zone-label" style={{ color: zone.color }}>{zone.label}</span>
    </Html>
  </group>)}</>;
}

function LabelLayout({ registry, count }: { registry: LabelRegistry; count: number }) {
  const lines = useRef<BufferGeometry>(null);
  const points = useMemo(() => new Float32Array(count * 6), [count]);
  useFrame(({ camera, size }) => {
    camera.updateMatrixWorld();
    const ortho = camera as OrthographicCamera;
    const geometry = lines.current?.getAttribute('position');
    const right = new Vector3().setFromMatrixColumn(camera.matrixWorld, 0);
    const up = new Vector3().setFromMatrixColumn(camera.matrixWorld, 1);
    const entries = [...registry.values()].map(entry => {
      const anchor = new Vector3(...entry.position).add(new Vector3(0, 0.48, 0));
      const projected = anchor.clone().project(camera);
      return { ...entry, anchor, x: (projected.x + 1) * size.width / 2, y: (1 - projected.y) * size.height / 2, z: projected.z };
    }).sort((a, b) => Number(b.selected) - Number(a.selected) || a.y - b.y);
    const occupied: { left: number; right: number; top: number; bottom: number }[] = [];
    let lineIndex = 0;
    for (const entry of entries) {
      entry.sprite.visible = entry.z >= -1 && entry.z <= 1;
      if (!entry.sprite.visible) continue;
      const candidates: [number, number][] = [[0, 0]];
      for (let step = 1; step <= 12; step++) {
        const distance = step * (entry.height + 3);
        candidates.push([0, -distance], [0, distance]);
      }
      let offset: [number, number] = [0, 0];
      for (const [dx, dy] of candidates) {
        const rect = {
          left: entry.x + dx - entry.width / 2 - 2, right: entry.x + dx + entry.width / 2 + 2,
          top: entry.y + dy - entry.height / 2 - 2, bottom: entry.y + dy + entry.height / 2 + 2,
        };
        if (rect.top < 0 || rect.bottom > size.height) continue;
        if (occupied.some(r => rect.left < r.right && rect.right > r.left && rect.top < r.bottom && rect.bottom > r.top)) continue;
        offset = [dx, dy];
        occupied.push(rect);
        break;
      }
      entry.sprite.scale.set(entry.width / ortho.zoom, entry.height / ortho.zoom, 1);
      entry.sprite.position.set(0, 0.48, 0)
        .addScaledVector(right, offset[0] / ortho.zoom)
        .addScaledVector(up, -offset[1] / ortho.zoom);
      if ((offset[0] || offset[1]) && geometry && lineIndex < count) {
        const end = entry.anchor.clone().addScaledVector(right, offset[0] / ortho.zoom).addScaledVector(up, -offset[1] / ortho.zoom);
        geometry.setXYZ(lineIndex * 2, entry.anchor.x, entry.anchor.y, entry.anchor.z);
        geometry.setXYZ(lineIndex * 2 + 1, end.x, end.y, end.z);
        lineIndex++;
      }
    }
    if (lines.current && geometry) {
      lines.current.setDrawRange(0, lineIndex * 2);
      geometry.needsUpdate = true;
    }
  });
  return <lineSegments frustumCulled={false} renderOrder={999}>
    <bufferGeometry ref={lines}>
      <bufferAttribute attach="attributes-position" args={[points, 3]} />
    </bufferGeometry>
    <lineBasicMaterial color="#a6b8cc" transparent opacity={0.55} depthTest={false} />
  </lineSegments>;
}

function Block({ item, registry, selected, dimmed, onSelect }: {
  item: Placed; registry: LabelRegistry; selected: boolean; dimmed: boolean; onSelect: () => void;
}) {
  const [hovered, setHovered] = useState(false);
  const color = colors[item.node.kind];
  const kind = item.node.kind;
  const icons = logos[item.node.id] ?? noLogos;
  return <group position={item.position}>
    <mesh
      scale={kind === 'infra' ? [1.15, 1, 0.7] : kind === 'storage' ? [1.35, 1, 0.85] : [1, 1, 1]}
      onClick={event => { event.stopPropagation(); onSelect(); }}
      onPointerOver={event => { event.stopPropagation(); setHovered(true); document.body.style.cursor = 'pointer'; }}
      onPointerOut={() => { setHovered(false); document.body.style.cursor = ''; }}
    >
      {kind === 'infra' ? <cylinderGeometry args={[0.94, 0.94, 0.46, 6]} />
        : kind === 'storage' ? <cylinderGeometry args={[0.72, 0.72, 0.62, 32]} />
        : kind === 'contract' ? <extrudeGeometry args={[documentShape, { depth: 0.14, bevelEnabled: false }]} />
        : <boxGeometry args={[2.12, kind === 'frontend' ? 0.26 : 0.46, 1.12]} />}
      <meshStandardMaterial color={color} transparent opacity={dimmed ? 0.12 : selected || hovered ? 0.76 : 0.42} roughness={0.4} depthWrite={false} />
      <Edges color={color} threshold={kind === 'storage' ? 35 : 15} />
      {kind === 'contract' && [-0.13, 0.08].map(y => <mesh key={y} position={[-0.18, y, 0.15]}>
        <boxGeometry args={[1.05, 0.025, 0.015]} />
        <meshBasicMaterial color={color} transparent opacity={dimmed ? 0.15 : 0.85} />
      </mesh>)}
      {kind === 'frontend' && <mesh position={[0, 0.15, 0]}>
        <boxGeometry args={[1.78, 0.035, 0.78]} />
        <meshBasicMaterial color={color} transparent opacity={dimmed ? 0.12 : 0.5} />
        <Edges color={color} />
      </mesh>}
    </mesh>
    <NodeLabel id={item.node.id} position={item.position} registry={registry}
      label={item.node.label?.trim() || item.node.id} icons={icons} selected={selected} dimmed={dimmed} />
  </group>;
}

function World({ view, selected, spread, showAll, query, onSelect, flowStep, flowPlaying, flowStarted }: {
  view: View; selected: string | null; spread: number; showAll: boolean; query: string;
  onSelect: (id: string) => void; flowStep?: number; flowPlaying?: boolean; flowStarted?: boolean;
}) {
  const { camera } = useThree();
  const placed = useMemo(() => place(view, spread), [view, spread]);
  const registry = useRef<LabelRegistry>(new Map()).current;
  const positions = useMemo(() => new Map(placed.map(p => [p.node.id, p.position])), [placed]);
  const roundTrip = flowStep !== undefined && view.edges.some(e => e.kind === 'response');
  const connected = useMemo(() => new Set(view.edges.filter(e => e.from === selected || e.to === selected).flatMap(e => [e.from, e.to])), [view, selected]);
  const floor = Math.min(...placed.map(p => p.position[1]), 0) - 1.1;
  return <>
    <ambientLight intensity={1.7} />
    <directionalLight position={[5, 12, 8]} intensity={2.2} />
    <gridHelper args={[36, 36, '#25384b', '#192737']} position={[0, floor, 0]} />
    {flowStep !== undefined && view.nodes[0]?.id === 'web' && view.nodes[0].position && <FlowZones />}
    {view.edges.map((e, index) => {
      const from = positions.get(e.from), to = positions.get(e.to);
      if (!from || !to) return null;
      const incident = e.from === selected || e.to === selected;
      if (view.focusConnections && !selected && !showAll) return null;
      const defaultVisible = e.kind === 'http' && (e.from === 'gateway' || e.from === 'nginx' || e.from === 'web');
      if (selected ? !incident && !showAll : !showAll && (view.defaultEdges
        ? !view.defaultEdges.includes(e.id)
        : !defaultVisible && e.kind !== 'layer')) return null;
      const descending = from[1] > to[1];
      const sameLayer = from[1] === to[1];
      const side = Math.sign(to[0] - from[0]) || 1;
      const offset = roundTrip && !sameLayer ? (e.kind === 'response' ? 0.35 : -0.35) : 0;
      let start: Position = sameLayer
        ? [from[0] + side * 1.06, from[1] + 0.24, from[2]]
        : [from[0] + offset, from[1] + (descending ? -0.24 : 0.24), from[2]];
      let end: Position = sameLayer
        ? [to[0] - side * 1.06, to[1] + 0.24, to[2]]
        : [to[0] + offset, to[1] + (descending ? 0.24 : -0.24), to[2]];
      const grouped = !!view.nodes[0]?.position;
      if (grouped) {
        const dx = to[0] - from[0], dy = to[1] - from[1], dz = to[2] - from[2];
        const scale = Math.max(Math.abs(dx) / 1.15, Math.abs(dy) / 0.3, Math.abs(dz) / 0.6);
        if (scale) {
          start = [from[0] + dx / scale, from[1] + dy / scale, from[2] + dz / scale];
          end = [to[0] - dx / scale, to[1] - dy / scale, to[2] - dz / scale];
        }
      }
      const paired = grouped && view.edges.some(other => other.from === e.to && other.to === e.from);
      const a = new Vector3(...start), b = new Vector3(...end);
      const points: Position[] = [start, end];
      if (paired) {
        const direction = b.clone().sub(a).normalize();
        const control = a.clone().lerp(b, 0.5)
          .add(new Vector3().crossVectors(direction, new Vector3(0, 1, 0)).normalize().multiplyScalar(0.65));
        points.splice(0, 2, ...Array.from({ length: 17 }, (_, i) => {
          const t = i / 16;
          return a.clone().multiplyScalar((1 - t) ** 2)
            .addScaledVector(control, 2 * (1 - t) * t).addScaledVector(b, t * t).toArray() as Position;
        }));
      }
      const flowColor = e.kind === 'response' ? '#57e5a8' : e.kind === 'broker' ? '#f3ad59' : e.kind === 'storage' ? '#aa92ff' : e.kind === 'layer' && !roundTrip ? '#24d4b0' : '#48bfff';
      const color = flowStep !== undefined ? flowColor : incident ? '#e3f7ff' : e.kind === 'storage' ? '#aa92ff' : e.kind === 'broker' ? '#f3ad59' : '#718da7';
      const active = flowStep !== undefined && index === Math.min(flowStep, view.edges.length - 1);
      const opacity = flowStep !== undefined ? (active ? 1 : e.kind === 'response' ? 0.38 : 0.28) : incident ? 0.9 : selected ? 0.13 : 0.48;
      const arrowIndex = Math.floor((points.length - 1) * 0.68);
      const arrowPosition = new Vector3(...points[arrowIndex]).lerp(new Vector3(...points[arrowIndex + 1]), 0.5);
      const direction = new Vector3(...points[arrowIndex + 1]).sub(new Vector3(...points[arrowIndex])).normalize();
      const normal = new Vector3().crossVectors(direction, camera.position.clone().sub(arrowPosition)).normalize();
      const back = arrowPosition.clone().addScaledVector(direction, -0.18);
      const chevron = [
        back.clone().addScaledVector(normal, 0.11).toArray() as Position,
        arrowPosition.toArray() as Position,
        back.clone().addScaledVector(normal, -0.11).toArray() as Position,
      ];
      return <group key={e.id}>
        <Line points={points} color={color} lineWidth={flowStep !== undefined ? (active ? 2 : 1) : incident ? 1.8 : 1} transparent opacity={opacity}
          dashed={e.kind === 'broker' || e.kind === 'deploy'} dashSize={0.15} gapSize={0.1} />
        {active && <Line points={chevron} color={color} lineWidth={2} />}
        {flowStarted && index === flowStep && <FlowSignal points={points} color={flowColor} playing={!!flowPlaying} />}
      </group>;
    })}
    {placed.map(item => <Block key={item.node.id} item={item} registry={registry} selected={item.node.id === selected}
      dimmed={!!(query && !item.node.label.toLowerCase().includes(query.toLowerCase())) || !!(flowStep === undefined && selected && item.node.id !== selected && !connected.has(item.node.id))}
      onSelect={() => onSelect(item.node.id)} />)}
    <LabelLayout registry={registry} count={placed.length} />
    <OrbitControls makeDefault enableDamping minZoom={8} maxZoom={160} />
    <Fit placed={placed} />
  </>;
}

export function Scene(props: {
  view: View; selected: string | null; spread: number; showAll: boolean; query: string;
  onSelect: (id: string) => void; flowStep?: number; flowPlaying?: boolean; flowStarted?: boolean;
}) {
  return <Canvas orthographic camera={{ position: props.view.nodes[0]?.position ? [8, 13, 25] : [7, 12, 21], zoom: 32, near: 0.1, far: 200 }}
    dpr={[1, 2]} fallback={<div className="canvas-fallback">이 브라우저에서 WebGL을 사용할 수 없습니다.</div>}>
    <World {...props} />
  </Canvas>;
}
