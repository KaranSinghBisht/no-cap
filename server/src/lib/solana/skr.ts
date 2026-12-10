import { address, type Rpc } from "@solana/kit";
import type { GetTokenAccountsByOwnerApi } from "@solana/rpc-api";

/** SKR SPL mint published on https://solanamobile.com/skr */
export const SKR_MINT = "SKRbvo6Gf7GondiT3BbTfuRDPqLWei4j2Qy2NPGZhW3";

type SkrRpc = Rpc<GetTokenAccountsByOwnerApi>;

/** Sums whole-token SKR balance across all token accounts for the mint. */
export async function fetchSkrBalance(rpc: SkrRpc, owner: string): Promise<number> {
  const response = await rpc
    .getTokenAccountsByOwner(address(owner), { mint: address(SKR_MINT) }, { encoding: "jsonParsed", commitment: "confirmed" })
    .send();
  let total = 0;
  for (const entry of response.value) {
    const amount = entry.account.data.parsed.info.tokenAmount;
    const ui = amount.uiAmountString ?? (amount.uiAmount != null ? String(amount.uiAmount) : "0");
    const whole = Math.floor(Number(ui));
    if (Number.isFinite(whole) && whole > 0) total += whole;
  }
  return total;
}