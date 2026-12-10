/** IST helpers. Sandos kitchens operate on Asia/Kolkata (UTC+05:30, no DST). */

export const IST_OFFSET_MINUTES = 330;

export function istParts(now: Date = new Date()): { hour: number; minute: number; date: Date } {
  const shifted = new Date(now.getTime() + IST_OFFSET_MINUTES * 60_000);
  return { hour: shifted.getUTCHours(), minute: shifted.getUTCMinutes(), date: shifted };
}

/** IST calendar day as "YYYY-MM-DD". */
export function istDateKey(now: Date = new Date()): string {
  return istParts(now).date.toISOString().slice(0, 10);
}

/** Fractional IST hour, e.g. 17.5 for 5:30 PM. */
export function istHourFloat(now: Date = new Date()): number {
  const { hour, minute } = istParts(now);
  return hour + minute / 60;
}

/**
 * Whether `hour` falls in [from, to). Windows may wrap midnight (e.g. 22 → 2).
 * Null/undefined bounds mean "always".
 */
export function isWithinHours(
  from: number | null | undefined,
  to: number | null | undefined,
  hour: number,
): boolean {
  if (from === null || from === undefined || to === null || to === undefined) return true;
  if (from === to) return true;
  return from < to ? hour >= from && hour < to : hour >= from || hour < to;
}

/** 17 → "5 PM", 0 → "12 AM", 12.5 → "12:30 PM". */
export function formatHour(hour: number): string {
  const h = Math.floor(hour) % 24;
  const m = Math.round((hour - Math.floor(hour)) * 60);
  const suffix = h < 12 ? 'AM' : 'PM';
  const h12 = h % 12 === 0 ? 12 : h % 12;
  return m ? `${h12}:${String(m).padStart(2, '0')} ${suffix}` : `${h12} ${suffix}`;
}

/** "HH:MM" → fractional hour. */
export function parseHHMM(value: string | null | undefined): number | null {
  if (!value) return null;
  const m = /^(\d{1,2}):(\d{2})/.exec(value);
  if (!m) return null;
  return Number(m[1]) + Number(m[2]) / 60;
}

/** ISO-8601 string carrying an explicit +05:30 offset. */
export function toIstIso(date: Date): string {
  const { date: s } = istParts(date);
  const pad = (n: number) => String(n).padStart(2, '0');
  return (
    `${s.getUTCFullYear()}-${pad(s.getUTCMonth() + 1)}-${pad(s.getUTCDate())}` +
    `T${pad(s.getUTCHours())}:${pad(s.getUTCMinutes())}:00+05:30`
  );
}

export function formatIstTime(date: Date): string {
  const { hour, minute } = istParts(date);
  return formatHour(hour + minute / 60);
}

/** Pretty-prints a backend "…Ist" timestamp ("2026-12-09T19:42:10" or with offset). */
export function formatIstStamp(stamp: string | null | undefined): string {
  if (!stamp) return '';
  const m = /^(\d{4})-(\d{2})-(\d{2})[T ](\d{2}):(\d{2})/.exec(stamp);
  if (!m) return stamp;
  const months = ['Jan', 'Feb', 'Mar', 'Apr', 'May', 'Jun', 'Jul', 'Aug', 'Sep', 'Oct', 'Nov', 'Dec'];
  const hour = Number(m[4]) + Number(m[5]) / 60;
  return `${Number(m[3])} ${months[Number(m[2]) - 1] ?? ''} · ${formatHour(hour)}`;
}

/** Parses a backend "…Ist" stamp; naive stamps ("2026-12-09T19:42:10") are read as IST. */
export function parseIst(stamp: string | null | undefined): Date | null {
  if (!stamp) return null;
  const naive = /^\d{4}-\d{2}-\d{2}[T ]\d{2}:\d{2}(:\d{2}(\.\d+)?)?$/.test(stamp.trim());
  const d = new Date(naive ? `${stamp.trim().replace(' ', 'T')}+05:30` : stamp);
  return Number.isNaN(d.getTime()) ? null : d;
}

/** 2052 s → "34:12"; 3725 s → "1:02:05". Never negative. */
export function formatCountdown(totalSeconds: number): string {
  const s = Math.max(0, Math.floor(totalSeconds));
  const h = Math.floor(s / 3600);
  const m = Math.floor((s % 3600) / 60);
  const sec = String(s % 60).padStart(2, '0');
  return h > 0 ? `${h}:${String(m).padStart(2, '0')}:${sec}` : `${m}:${sec}`;
}
