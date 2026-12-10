import type { MiddlewareHandler } from "hono";
import { unauthorized } from "./errors.js";
import { requireSecret, verifySessionToken } from "./siws.js";

export type SessionVariables = { Variables: { address: string } };

/** Requires `Authorization: Bearer <token>`, sets the signed-in address on the context. */
export const requireSession: MiddlewareHandler<SessionVariables> = async (c, next) => {
  const secret = requireSecret();
  const header = c.req.header("authorization") ?? "";
  const token = header.startsWith("Bearer ") ? header.slice("Bearer ".length).trim() : "";
  const address = token ? verifySessionToken(token, secret, Math.floor(Date.now() / 1000)) : null;
  if (!address) throw unauthorized();
  c.set("address", address);
  await next();
};
