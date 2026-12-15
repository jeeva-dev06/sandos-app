/**
 * The decluttered v3.2 Home, ported from Android (`HomeV32Domain.kt`, `Milestone1Domain.kt`): one smart filter
 * rail (Veg, 10-Min Express, Bestseller, Under ₹199, Vibes ▾), Your Usual de-duplication, the single
 * honest ETA / kitchen-pace line and the HAPPY15 quick-apply pill. Pure, so it is unit-tested.
 */
import type { MenuItem, StoreBranch } from '@/api/types';
import type { HappyHourInfo } from '@/api/v33';
import type { StringKey } from '@/i18n';
import { effectivePrice } from './pricing';

export type RailChip = 'veg' | 'express' | 'bestseller' | 'under199';
export const RAIL_CHIPS: { key: RailChip; labelKey: StringKey | null; label: string }[] = [
  { key: 'veg', labelKey: 'chip.veg', label: 'Veg' },
  { key: 'express', labelKey: 'express.chip', label: '10-Min Express' },
  { key: 'bestseller', labelKey: 'chip.bestseller', label: 'Bestseller' },
  { key: 'under199', labelKey: 'chip.under199', label: 'Under ₹199' },
];

export type Vibe = 'SPICY_FIERY' | 'HIGH_PROTEIN' | 'RAINY_COMFORT' | 'UNDER_250_FILLING';
export const VIBES: { key: Vibe; labelKey: StringKey }[] = [
  { key: 'SPICY_FIERY', labelKey: 'mood.spicyFiery' },
  { key: 'HIGH_PROTEIN', labelKey: 'mood.highProtein' },
  { key: 'RAINY_COMFORT', labelKey: 'mood.rainyComfort' },
  { key: 'UNDER_250_FILLING', labelKey: 'mood.under250' },
];

export interface HomeFilters {
  query: string;
  categoryId: number | null;
  chips: RailChip[];
  vibe: Vibe | null;
}

export const NO_FILTERS: HomeFilters = { query: '', categoryId: null, chips: [], vibe: null };

/** Chips and vibe switched on (not search or category, which have their own controls): the "Clear (n)" count. */
export const activeCount = (f: HomeFilters): number => f.chips.length + (f.vibe ? 1 : 0);

/** Anything at all narrows the list, so the empty state offers a reset. */
export const isNarrowed = (f: HomeFilters): boolean => activeCount(f) > 0 || f.query.trim() !== '' || f.categoryId !== null;

export const toggleChip = (f: HomeFilters, chip: RailChip): HomeFilters => ({
  ...f,
  chips: f.chips.includes(chip) ? f.chips.filter((c) => c !== chip) : [...f.chips, chip],
});

/** "Clear (n)": every chip and vibe off; search and category stay. */
export const clearedChips = (f: HomeFilters): HomeFilters => ({ ...f, chips: [], vibe: null });

/** The empty state's "Reset filters": back to the full menu. */
export const resetAll = (): HomeFilters => NO_FILTERS;

const FAST_CATEGORY = /drink|beverage|shake|cooler|coffee|tea|fries|side|snack|dessert|quick/i;
const PROTEIN_NAME = /chicken|paneer|egg|mutton|fish|tikka|kebab|grill|protein/i;
const COMFORT = /parotta|sando|soup|fries|tea|chai|coffee|crispy|melt|cheese|bun|toast/i;
const LIGHT_DRINK = /water|soda|lime|mojito|cooler|ice tea|lemon/i;

/** Ready within 12 minutes (or, without a prep time, a quick category such as drinks, fries or sides). */
export function isExpressDish(item: Pick<MenuItem, 'isAvailable' | 'prepTimeMins' | 'name'>, categoryName = ''): boolean {
  if (!item.isAvailable) return false;
  if (item.prepTimeMins != null && item.prepTimeMins > 0) return item.prepTimeMins <= 12;
  return FAST_CATEGORY.test(categoryName) || FAST_CATEGORY.test(item.name);
}

/** "~10m" badge for quick dishes, else null. */
export function fastFireMinutes(item: Pick<MenuItem, 'isAvailable' | 'prepTimeMins' | 'name'>, categoryName = ''): number | null {
  if (!isExpressDish(item, categoryName)) return null;
  return Math.min(12, Math.max(1, item.prepTimeMins || 10));
}

export function matchesVibe(item: MenuItem, vibe: Vibe): boolean {
  switch (vibe) {
    case 'SPICY_FIERY': {
      const lvl = (item.spiceLevel ?? '').toUpperCase();
      return lvl === 'SPICY' || lvl === 'MEDIUM' || /spicy|peri|fiery|chilli/i.test(item.name);
    }
    case 'HIGH_PROTEIN':
      return (item.dietaryTags ?? []).includes('HIGH_PROTEIN') || (item.proteinG ?? 0) >= 18 || PROTEIN_NAME.test(item.name);
    case 'RAINY_COMFORT':
      return COMFORT.test(item.name) || COMFORT.test(item.description ?? '');
    case 'UNDER_250_FILLING':
      return effectivePrice(item) <= 250 && ((item.caloriesKcal ?? 380) >= 280 || !LIGHT_DRINK.test(item.name));
  }
}

function matchesQuery(item: MenuItem, categoryName: string, query: string): boolean {
  const terms = query.trim().toLowerCase().split(/\s+/).filter(Boolean);
  if (terms.length === 0) return true;
  const hay = `${item.name} ${item.description ?? ''} ${item.nameTa ?? ''} ${item.descriptionTa ?? ''} ${categoryName}`.toLowerCase();
  return terms.every((t) => hay.includes(t));
}

export function matchesHomeFilters(item: MenuItem, categoryName: string, f: HomeFilters): boolean {
  if (!matchesQuery(item, categoryName, f.query)) return false;
  if (f.categoryId !== null && item.categoryId !== f.categoryId) return false;
  for (const chip of f.chips) {
    if (chip === 'veg' && !item.isVeg) return false;
    if (chip === 'bestseller' && !item.isBestseller) return false;
    if (chip === 'under199' && effectivePrice(item) > 199) return false;
    if (chip === 'express' && !isExpressDish(item, categoryName)) return false;
  }
  return !f.vibe || matchesVibe(item, f.vibe);
}

export function filterHomeMenu(
  items: MenuItem[],
  categories: { id: number; name: string }[],
  f: HomeFilters,
): MenuItem[] {
  const names = new Map(categories.map((c) => [c.id, c.name] as const));
  return items.filter((i) => matchesHomeFilters(i, names.get(i.categoryId) ?? '', f));
}

/** Dish counts for the Vibes sheet, so a vibe that matches nothing says so before it is picked. */
export function vibeCounts(items: MenuItem[], categories: { id: number; name: string }[], f: HomeFilters): Record<Vibe, number> {
  const base = { ...f, vibe: null };
  const pool = filterHomeMenu(items, categories, base);
  return Object.fromEntries(VIBES.map((v) => [v.key, pool.filter((i) => matchesVibe(i, v.key)).length])) as Record<Vibe, number>;
}

/* ── Your Usual de-duplication ────────────────────────────────────────────── */

export function usualDishIds(usual: { menuItemId: number; isAvailable: boolean }[] | null | undefined, items: MenuItem[]): Set<number> {
  const orderable = new Set(items.filter((i) => i.isAvailable).map((i) => i.id));
  return new Set((usual ?? []).filter((u) => u.isAvailable && orderable.has(u.menuItemId)).map((u) => u.menuItemId));
}

/** A shelf shown right under "Your Usual" without repeating the usual's dishes. */
export const withoutUsual = (shelf: MenuItem[], usualIds: Set<number>): MenuItem[] =>
  usualIds.size === 0 ? shelf : shelf.filter((i) => !usualIds.has(i.id));

/** Keeps every dish but moves the usual's dishes out of the first `lead` places. */
export function deferUsualFromLead(items: MenuItem[], usualIds: Set<number>, lead = 2): MenuItem[] {
  if (usualIds.size === 0 || items.length === 0) return items;
  const others = items.filter((i) => !usualIds.has(i.id));
  if (others.length === 0) return items;
  const head = others.slice(0, lead);
  const headIds = new Set(head.map((i) => i.id));
  return [...head, ...items.filter((i) => !headIds.has(i.id))];
}

/* ── HAPPY15 promo pill ───────────────────────────────────────────────────── */

export const normalisePromoCode = (code: string | null | undefined): string | null => {
  const c = (code ?? '').trim().toUpperCase();
  return c || null;
};

/** The Happy Hour code the pill can apply right now, or null. */
export const happyHourCode = (info: HappyHourInfo | null | undefined): string | null =>
  info?.enabled && info.live_now ? normalisePromoCode(info.offer_code) : null;

/** Whether `code` is in use: picked in the app (cart) or already accepted by the server's quote. */
export function isPromoApplied(cartCode: string | null | undefined, quoteCode: string | null | undefined, code: string): boolean {
  const wanted = normalisePromoCode(code);
  if (!wanted) return false;
  return normalisePromoCode(cartCode) === wanted || normalisePromoCode(quoteCode) === wanted;
}

/** The pill shows while Happy Hour is live, until dismissed for that code today (IST date). */
export const showPromoPill = (code: string | null, dismissedKey: string | null, istDate: string): boolean =>
  !!code && dismissedKey !== `${code}:${istDate}`;

/* ── Honest header status ─────────────────────────────────────────────────── */

export type Pace = 'LOW' | 'MODERATE' | 'BUSY';

/** The one live line under the branch selector: a mode-aware ETA and the kitchen's pace. */
export function headerStatus(
  store: Pick<StoreBranch, 'liveDeliveryEtaMins' | 'livePickupEtaMins' | 'estimatedDeliveryMins' | 'liveKitchenLoad'> | null | undefined,
  mode: string,
  prepMins?: number | null,
): { etaMins: number | null; pace: Pace } | null {
  if (!store) return null;
  const prep = prepMins && prepMins > 0 ? prepMins : null;
  const eta = mode === 'DELIVERY' ? store.liveDeliveryEtaMins ?? store.estimatedDeliveryMins ?? prep : prep ?? store.livePickupEtaMins;
  const load = String(store.liveKitchenLoad ?? '').toUpperCase();
  const pace: Pace = load === 'HIGH' || load === 'BUSY' ? 'BUSY' : load === 'MEDIUM' || load === 'MODERATE' ? 'MODERATE' : 'LOW';
  return { etaMins: eta && eta > 0 ? eta : null, pace };
}

/** "Your Usual" lists each dish once (the server may repeat a dish ordered with different options). */
export function dedupeUsual<T extends { menuItemId: number }>(usual: T[] | null | undefined): T[] {
  const seen = new Set<number>();
  return (usual ?? []).filter((u) => (seen.has(u.menuItemId) ? false : (seen.add(u.menuItemId), true)));
}

/** IST calendar date (YYYY-MM-DD), the day a dismissed promo pill stays hidden for. */
export function istDate(now: Date = new Date()): string {
  return new Date(now.getTime() + 5.5 * 3_600_000).toISOString().slice(0, 10);
}
