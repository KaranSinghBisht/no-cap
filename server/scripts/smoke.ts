// Live smoke test against the local server (npm run dev in another terminal).
const base = process.env.BASE_URL ?? "http://localhost:8787";
const BONK = "DezXAZ8z7PnrnRJjz3wXBoRgixCa6xjnB7YaB1pPB263";

async function get(path: string) {
  const res = await fetch(base + path);
  return { status: res.status, cc: res.headers.get("cache-control"), body: (await res.json()) as any };
}

const minute = Math.floor(Date.now() / 60000) - 10 * 1440;
const resolve = await get(`/v1/resolve?a=${BONK}`);
console.log("resolve", resolve.status, resolve.cc, resolve.body.items?.map((i: any) => [i.kind, i.symbol]));
const candles = await get(`/v1/candles/${BONK}/${minute}`);
const b = candles.body;
console.log("candles", candles.status, candles.cc, { minute: b.minute?.length, hour: b.hour?.length, lastTradeAt: b.lastTradeAt });
export {};
