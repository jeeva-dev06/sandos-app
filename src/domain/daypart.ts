import type { CatalogResponse, Daypart, DaypartContext, StoreBranch } from '@/api/types';
import { formatIstTime, parseIst, toIstIso } from './time';

/** IST hour → daypart, used when the server sends no `daypartContext` (v3.x). */
export function daypartForHour(hour: number): Daypart {
  const h = ((Math.floor(hour) % 24) + 24) % 24;
  if (h >= 5 && h < 11) return 'BREAKFAST';
  if (h >= 11 && h < 16) return 'LUNCH';
  if (h >= 16 && h < 19) return 'EVENING';
  if (h >= 19 && h < 23) return 'DINNER';
  return 'LATE_NIGHT';
}

/** The server's context when present, else one derived from the IST hour. */
export function resolveDaypart(ctx: DaypartContext | null | undefined, istHour: number): Pick<DaypartContext, 'daypart' | 'categoryId'> & { label: string | null; greeting: string | null } {
  if (ctx && ctx.daypart) {
    return { daypart: ctx.daypart, label: ctx.label?.trim() || null, greeting: ctx.greeting?.trim() || null, categoryId: ctx.categoryId ?? null };
  }
  return { daypart: daypartForHour(istHour), label: null, greeting: null, categoryId: null };
}

export type KitchenState =
  | { kind: 'open' }
  /** Closed for the day (or not yet open): browse + pre-order for opening time. */
  | { kind: 'closed'; opensAt: Date | null; opensAtLabel: string | null }
  /** Open hours, but the merchant paused online orders. */
  | { kind: 'paused' };

/**
 * Whether the kitchen takes orders right now. v4.0 sends `isStoreOpen` /
 * `opensAtIst`; on v3.x only `isAcceptingOnlineOrders` exists.
 */
export function kitchenState(
  catalog: Pick<CatalogResponse, 'isStoreOpen' | 'opensAtIst'> | null | undefined,
  store: Pick<StoreBranch, 'isAcceptingOnlineOrders'> | null | undefined,
): KitchenState {
  if (catalog?.isStoreOpen === false) {
    const opensAt = parseIst(catalog.opensAtIst);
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
  BREAKFAST: /breakfast|morning|coffee|tea/i,
  LUNCH: /lunch|meal|main|sando|sandwich|bowl/i,
  EVENING: /snack|side|starter|fries|chaat/i,
  DINNER: /dinner|main|meal|sando|sandwich/i,
  LATE_NIGHT: /late|night|dessert|shake|sweet/i,
};

/** The hero shortcut's category: the server's pick, else the first category whose name fits the daypart. */
export function shortcutCategoryId(
  daypart: Daypart,
  categories: { id: number; name: string }[],
  serverPick?: number | null,
): number | null {
  if (serverPick != null && categories.some((c) => c.id === serverPick)) return serverPick;
  return categories.find((c) => SHORTCUT_HINTS[daypart].test(c.name))?.id ?? null;
}
