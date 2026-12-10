import type { CatalogResponse, Daypart, DaypartContext, StoreBranch } from '@/api/types';
import { formatIstTime, parseIst, toIstIso } from './time';

/** IST hour → daypart, mirroring `DAYPARTS` in services/catalog.py (for v3.x servers without `daypartContext`). */
export function daypartForHour(hour: number): Daypart {
  const h = ((Math.floor(hour) % 24) + 24) % 24;
  if (h >= 5 && h < 11) return 'MORNING';
  if (h >= 11 && h < 16) return 'LUNCH';
  if (h >= 16 && h < 22) return 'EVENING';
  return 'LATE_NIGHT';
}

export interface ResolvedDaypart {
  daypart: Daypart;
  /** Server greeting ("Lunch time"), null on v3.x. */
  greeting: string | null;
  /** Server subtitle, null on v3.x. */
  subtitle: string | null;
}

/** The server's context when present, else one derived from the IST hour. */
export function resolveDaypart(ctx: DaypartContext | null | undefined, istHour: number): ResolvedDaypart {
  if (ctx && ctx.currentDaypart) {
    return {
      daypart: ctx.currentDaypart,
      greeting: ctx.greeting?.trim() || null,
      subtitle: ctx.subtitle?.trim() || null,
    };
  }
  return { daypart: daypartForHour(istHour), greeting: null, subtitle: null };
}

export type KitchenState =
  | { kind: 'open' }
  /** Closed for the day (or not yet open): browse + pre-order for opening time. */
  | { kind: 'closed'; opensAt: Date | null; opensAtLabel: string | null }
  /** Open hours, but the merchant paused online orders. */
  | { kind: 'paused' };

/**
 * Whether the kitchen takes orders right now. v4.0 sends
 * `daypartContext.isStoreOpen` / `nextOpenTimeIst`; on v3.x only
 * `isAcceptingOnlineOrders` exists.
 */
export function kitchenState(
  catalog: Pick<CatalogResponse, 'daypartContext'> | null | undefined,
  store: Pick<StoreBranch, 'isAcceptingOnlineOrders'> | null | undefined,
): KitchenState {
  const ctx = catalog?.daypartContext;
  if (ctx && ctx.isStoreOpen === false) {
    const opensAt = parseIst(ctx.nextOpenTimeIst);
    return { kind: 'closed', opensAt, opensAtLabel: opensAt ? formatIstTime(opensAt) : null };
  }
  if (store && store.isAcceptingOnlineOrders === false) return { kind: 'paused' };
  return { kind: 'open' };
}

/** First pre-order slot: 15 minutes after opening, rounded up to the next quarter hour. */
export const PREORDER_LEAD_MINUTES = 15;

export function preorderSlot(opensAt: Date, now: Date = new Date()): string {
  const base = Math.max(opensAt.getTime(), now.getTime()) + PREORDER_LEAD_MINUTES * 60_000;
  const quarter = 15 * 60_000;
  return toIstIso(new Date(Math.ceil(base / quarter) * quarter));
}

const SHORTCUT_HINTS: Record<Daypart, RegExp> = {
  MORNING: /breakfast|morning|coffee|tea/i,
  LUNCH: /lunch|meal|main|sando|sandwich|bowl|burger/i,
  EVENING: /snack|side|starter|fries|chaat|shake/i,
  LATE_NIGHT: /late|night|dessert|shake|sweet/i,
};

/** The hero shortcut's category: the first category whose name fits the daypart (the server names none). */
export function shortcutCategoryId(daypart: Daypart, categories: { id: number; name: string }[]): number | null {
  return categories.find((c) => SHORTCUT_HINTS[daypart].test(c.name))?.id ?? null;
}
