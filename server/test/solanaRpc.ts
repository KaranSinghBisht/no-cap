import { vi } from "vitest";
import { json } from "./helpers.js";

export type RpcResponder = (method: string, params: unknown[]) => unknown;

/** Stubs global fetch for Solana JSON-RPC POST bodies. */
export function mockSolanaRpc(respond: RpcResponder): string[] {
  const methods: string[] = [];
  vi.stubGlobal("fetch", async (input: string | URL, init?: RequestInit) => {
    const url = String(input);
    if (!init?.body) return json({ error: "bad" }, 400);
    const req = JSON.parse(String(init.body)) as {
      method: string;
      params: unknown[];
      id: number;
    };
    methods.push(req.method);
    try {
      const result = respond(req.method, req.params);
      return json({
        jsonrpc: "2.0",
        id: req.id,
        result: JSON.parse(
          JSON.stringify(result, (_k, v) =>
            typeof v === "bigint" ? Number(v) : v,
          ),
        ),
      });
    } catch {
      return json(
        {
          jsonrpc: "2.0",
          id: req.id,
          error: { code: -32000, message: "rpc failed" },
        },
        200,
      );
    }
  });
  return methods;
}

export const emptyTokenAccounts = {
  context: { slot: 1 },
  value: [],
};

export function tokenAccount(
  mint: string,
  amount: string,
  decimals = 0,
  program = "TokenkegQfeZyiNwAJbNbGKPFXCWuBvf9Ss623VQ5DA",
) {
  return {
    pubkey: "TokenAcc11111111111111111111111111111111",
    account: {
      executable: false,
      lamports: 2_039_280,
      owner: program,
      rentEpoch: 0,
      data: {
        program:
          program === "TokenzQdBNbLqP5VEhdkAS6EPFLC1PHnBqCXEpPxuEb"
            ? "spl-token-2022"
            : "spl-token",
        parsed: {
          type: "account",
          info: {
            mint,
            owner: "Owner11111111111111111111111111111111",
            tokenAmount: {
              amount,
              decimals,
              uiAmount: Number(amount) / 10 ** decimals,
              uiAmountString: String(Number(amount) / 10 ** decimals),
            },
          },
        },
        space: 165,
      },
    },
  };
}
