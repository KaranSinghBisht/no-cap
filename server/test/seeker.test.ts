import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
const { hasSeekerGenesisTokenMock } = vi.hoisted(() => ({
  hasSeekerGenesisTokenMock: vi.fn(async () => false),
}));

vi.mock("@solana-mobile/skr-genesis-token", () => ({
  hasSeekerGenesisToken: hasSeekerGenesisTokenMock,
}));
import { createApp } from "../src/app.js";
import { SKR_MINT } from "../src/lib/solana/skr.js";
import { clearSeekerStatusCache } from "../src/lib/wallet/seekerStatus.js";
import { issueSessionToken } from "../src/lib/siws.js";
import {
  emptyTokenAccounts,
  mockSolanaRpc,
  tokenAccount,
} from "./solanaRpc.js";

const SECRET = "test-session-secret";
const WALLET = "7r9WLxttZkSYcChPuzSJNmdVbYXVeqmwzDd8ZCNBkosY";
const TOKEN_2022 = "TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb";

const auth = () => ({
  authorization: `Bearer ${issueSessionToken(WALLET, SECRET, Math.floor(Date.now() / 1000)).token}`,
});

beforeEach(() => {
  vi.stubEnv("SESSION_SECRET", SECRET);
  vi.stubEnv("SOLANA_RPC_URL", "https://api.mainnet-beta.solana.com");
  hasSeekerGenesisTokenMock.mockReset();
  hasSeekerGenesisTokenMock.mockResolvedValue(false);
  clearSeekerStatusCache();
});
afterEach(() => {
  vi.unstubAllGlobals();
  vi.unstubAllEnvs();
  vi.restoreAllMocks();
});

describe("wallet seeker", () => {
  it("reports holder status and SKR sum", async () => {
    hasSeekerGenesisTokenMock.mockResolvedValueOnce(true);
    mockSolanaRpc((method, params) => {
      if (method === "getTokenAccountsByOwner") {
        const filter = params[1] as { mint?: string; programId?: string };
        if (filter.mint === SKR_MINT) {
          return {
            context: { slot: 1 },
            value: [
              tokenAccount(SKR_MINT, "3000000", 6),
              tokenAccount(SKR_MINT, "1500000", 6),
            ],
          };
        }
        return emptyTokenAccounts;
      }
      throw new Error(`unexpected ${method}`);
    });
    const res = await createApp().request("/v1/wallet/seeker", {
      headers: auth(),
    });
    expect(res.status).toBe(200);
    const body = await res.json();
    expect(body.address).toBe(WALLET);
    expect(body.seekerGenesis).toBe(true);
    expect(body.skr).toBe(4);
    expect(typeof body.asOf).toBe("string");
  });

  it("reports non-holder with zero SKR", async () => {
    mockSolanaRpc((method) => {
      if (method === "getTokenAccountsByOwner") return emptyTokenAccounts;
      throw new Error(`unexpected ${method}`);
    });
    const res = await createApp().request("/v1/wallet/seeker", {
      headers: auth(),
    });
    const body = await res.json();
    expect(body.seekerGenesis).toBe(false);
    expect(body.skr).toBe(0);
  });

  it("ignores a zero-balance Token-2022 account", async () => {
    mockSolanaRpc((method, params) => {
      if (method === "getTokenAccountsByOwner") {
        const filter = params[1] as { programId?: string };
        if (filter.programId === TOKEN_2022) {
          return {
            context: { slot: 1 },
            value: [
              tokenAccount(
                "Mint1111111111111111111111111111111111",
                "0",
                0,
                TOKEN_2022,
              ),
            ],
          };
        }
        return emptyTokenAccounts;
      }
      throw new Error(`unexpected ${method}`);
    });
    const res = await createApp().request("/v1/wallet/seeker", {
      headers: auth(),
    });
    const body = await res.json();
    expect(body.seekerGenesis).toBe(false);
  });

  it("caches per wallet for 10 minutes", async () => {
    let skrCalls = 0;
    mockSolanaRpc((method) => {
      if (method === "getTokenAccountsByOwner") {
        skrCalls += 1;
        return emptyTokenAccounts;
      }
      throw new Error(`unexpected ${method}`);
    });
    const app = createApp();
    await app.request("/v1/wallet/seeker", { headers: auth() });
    await app.request("/v1/wallet/seeker", { headers: auth() });
    expect(skrCalls).toBe(1);
    const before = skrCalls;
    await app.request("/v1/wallet/seeker", { headers: auth() });
    expect(skrCalls).toBe(before);
  });

  it("502 when RPC fails", async () => {
    vi.stubGlobal("fetch", async () => new Response("fail", { status: 503 }));
    const res = await createApp().request("/v1/wallet/seeker", {
      headers: auth(),
    });
    expect(res.status).toBe(502);
    expect((await res.json()).error.code).toBe("upstream");
  });
});
