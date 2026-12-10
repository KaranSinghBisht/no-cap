import { Hono } from "hono";
import { requireSession, type SessionVariables } from "../lib/session.js";
import { getSeekerStatus } from "../lib/wallet/seekerStatus.js";

export const seekerRoute = new Hono<SessionVariables>();

seekerRoute.get("/seeker", requireSession, async (c) => {
  const address = c.get("address");
  const body = await getSeekerStatus(address);
  c.header("Cache-Control", "private, no-store");
  return c.json(body);
});