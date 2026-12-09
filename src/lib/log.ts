/**
 * Redacting logger. Tokens, OTPs and phone numbers never reach the console,
 * and nothing is printed at all in release builds or under test.
 */

const SENSITIVE_KEY = /token|otp|phone|pin|authorization|password|secret/i;
const JWT_LIKE = /eyJ[\w-]+\.[\w-]+\.[\w-]+/g;
const BEARER = /Bearer\s+[\w.-]+/gi;
const PHONE_LIKE = /(?:\+?91[\s-]?)?\b[6-9]\d{9}\b/g;
const OTP_LIKE = /\b\d{6}\b/g;
const PUSH_TOKEN = /Expo(?:nent)?PushToken\[[^\]]*\]/g;

export function redactString(input: string): string {
  return input
    .replace(JWT_LIKE, '[redacted-jwt]')
    .replace(BEARER, 'Bearer [redacted]')
    .replace(PUSH_TOKEN, '[redacted-push-token]')
    .replace(PHONE_LIKE, '[redacted-phone]')
    .replace(OTP_LIKE, '[redacted-code]');
}

export function redact(value: unknown, depth = 0): unknown {
  if (depth > 4) return '[depth]';
  if (typeof value === 'string') return redactString(value);
  if (Array.isArray(value)) return value.map((v) => redact(v, depth + 1));
  if (value && typeof value === 'object') {
    const out: Record<string, unknown> = {};
    for (const [k, v] of Object.entries(value as Record<string, unknown>)) {
      out[k] = SENSITIVE_KEY.test(k) ? '[redacted]' : redact(v, depth + 1);
    }
    return out;
  }
  return value;
}

const enabled = (): boolean =>
  typeof __DEV__ !== 'undefined' && __DEV__ && process.env.NODE_ENV !== 'test';

export const log = {
  info(message: string, meta?: unknown): void {
    if (!enabled()) return;
    // eslint-disable-next-line no-console
    console.log(`[sandos] ${redactString(message)}`, meta === undefined ? '' : redact(meta));
  },
  warn(message: string, meta?: unknown): void {
    if (!enabled()) return;
    // eslint-disable-next-line no-console
    console.warn(`[sandos] ${redactString(message)}`, meta === undefined ? '' : redact(meta));
  },
};
