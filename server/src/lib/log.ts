/** Errors only. Never pass request data, URLs or headers: they could carry secrets. */
export function logError(event: string, detail?: string): void {
  const safe = detail ? ` ${detail.replace(/[^\w .:-]/g, "").slice(0, 120)}` : "";
  process.stderr.write(`[error] ${event}${safe}\n`);
}
