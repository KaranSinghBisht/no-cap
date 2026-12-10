export type ErrorCode =
  | "bad_request"
  | "not_found"
  | "not_configured"
  | "rate_limited"
  | "upstream"
  | "internal"
  | "unauthorized"
  | "bad_signature"
  | "expired"
  | "bad_message"
  | "receipt_limit"
  | "receipts_paused"
  | "bad_receipt";

export class AppError extends Error {
  constructor(
    readonly status: 400 | 401 | 404 | 429 | 500 | 502 | 503,
    readonly code: ErrorCode,
    message: string,
  ) {
    super(message);
    this.name = "AppError";
  }
}

export function errorBody(code: ErrorCode, message: string) {
  return { error: { code, message } };
}

export const badRequest = (message: string) =>
  new AppError(400, "bad_request", message);
export const unauthorized = (message = "Sign in to continue.") =>
  new AppError(401, "unauthorized", message);
export const upstreamError = () =>
  new AppError(502, "upstream", "Price data provider failed.");
export const solanaUpstreamError = () =>
  new AppError(502, "upstream", "The Solana network did not answer. Try again.");
export const upstreamRateLimited = () =>
  new AppError(
    503,
    "rate_limited",
    "Price data provider is busy. Try again shortly.",
  );
