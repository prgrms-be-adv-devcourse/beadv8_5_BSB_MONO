export type Kind = 'frontend' | 'backend' | 'infra' | 'storage' | 'contract';
export type EdgeKind = 'http' | 'storage' | 'broker' | 'deploy' | 'layer' | 'response';
export type ArchitectureNode = {
  id: string;
  label: string;
  kind: Kind;
  layer: number;
  source: string;
  port?: number;
  detail?: string;
  description?: string;
  examples?: string[];
  fileCount?: number;
  position?: [number, number, number];
};
export type Edge = { id: string; from: string; to: string; kind: EdgeKind; source: string };
export type RenderRoute = { route: string; mode: 'client' | 'request' | 'static' | 'unknown'; source: string; clientSource?: string };
export type View = { title: string; subtitle: string; nodes: ArchitectureNode[]; edges: Edge[]; focusConnections?: boolean; defaultEdges?: string[]; routes?: RenderRoute[] };
export type Architecture = { views: Record<string, View>; counts: { services: number; workloads: number; infra: number } };
