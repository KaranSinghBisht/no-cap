export interface CgRef {
  id: string;
  type: string;
}

export interface CgResource {
  id: string;
  type: string;
  attributes: Record<string, unknown>;
  relationships?: Record<string, { data?: CgRef | CgRef[] | null }>;
}

export interface CgMulti {
  data?: CgResource[];
  included?: CgResource[];
}

export interface CgOhlcv {
  data?: { attributes?: { ohlcv_list?: unknown } };
}

export type Candle = [number, number, number, number, number, number];
