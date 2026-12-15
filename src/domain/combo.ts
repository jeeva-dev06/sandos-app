import type { Category, MenuItem } from '@/api/types';
import { formatINR } from '@/lib/format';
import { effectivePrice } from './pricing';
import { tEn, type Tr } from '@/i18n/translate';

export const COMBO_FLAT_CAP = 65;
export const COMBO_PERCENT = 0.25;

/** A slot name in the customer language (Main, Side, Beverage). */
export const slotLabel = (s: Pick<ComboSlot, 'key'>, tr: Tr = tEn): string => tr(`combo.slot.${s.key}`);

export interface ComboSlot {
  key: 'main' | 'side' | 'beverage';
  label: string;
  categoryId: number;
}

const MATCHERS: { key: ComboSlot['key']; label: string; re: RegExp }[] = [
  { key: 'main', label: 'Main', re: /burger|sandwich|wrap|main|pizza|roll|meal|biryani|rice|bowl|sando/i },
  { key: 'side', label: 'Side', re: /side|fries|snack|starter|appeti|nugget|dessert/i },
  { key: 'beverage', label: 'Beverage', re: /beverage|drink|shake|cooler|juice|coffee|tea|mocktail|soda|lassi/i },
];

/** Picks the three combo categories (Main · Side · Beverage) from the live catalog. */
export function comboSlots(categories: Category[]): ComboSlot[] {
  const sorted = [...categories].sort((a, b) => a.displayOrder - b.displayOrder);
  const used = new Set<number>();
  const slots: ComboSlot[] = [];
  for (const m of MATCHERS) {
    const cat = sorted.find((c) => !used.has(c.id) && m.re.test(c.name));
    if (cat) {
      used.add(cat.id);
      slots.push({ key: m.key, label: m.label, categoryId: cat.id });
    }
  }
  // Fall back to the first unused categories so the builder always has 3 slots.
  for (const m of MATCHERS) {
    if (slots.some((s) => s.key === m.key)) continue;
    const cat = sorted.find((c) => !used.has(c.id));
    if (!cat) break;
    used.add(cat.id);
    slots.push({ key: m.key, label: cat.name, categoryId: cat.id });
  }
  const order = MATCHERS.map((m) => m.key);
  return slots.sort((a, b) => order.indexOf(a.key) - order.indexOf(b.key));
}

/** Combo saving preview: min(₹65, 25% of the combo's item total). */
export function comboDiscountPreview(itemsTotal: number): number {
  return Math.min(COMBO_FLAT_CAP, Math.round(itemsTotal * COMBO_PERCENT));
}

export type ComboSelection = Partial<Record<ComboSlot['key'], MenuItem>>;

export interface ComboProgress {
  filled: number;
  total: number;
  complete: boolean;
  itemsTotal: number;
  discount: number;
  message: string;
}

export function comboProgress(slots: ComboSlot[], selection: ComboSelection, tr: Tr = tEn): ComboProgress {
  const picked = slots.map((s) => selection[s.key]).filter((x): x is MenuItem => !!x);
  const itemsTotal = picked.reduce((n, i) => n + effectivePrice(i), 0);
  const missing = slots.filter((s) => !selection[s.key]);
  const complete = slots.length === 3 && missing.length === 0;
  const discount = complete ? comboDiscountPreview(itemsTotal) : 0;
  let message: string;
  if (complete) {
    message = tr('combo.unlocked', { amount: formatINR(discount) });
  } else if (missing.length === 1) {
    message = tr('combo.addOne', { slot: missing[0] ? slotLabel(missing[0], tr) : '', amount: formatINR(COMBO_FLAT_CAP) });
  } else {
    const parts = slots.map((s) => tr('combo.oneOf', { slot: slotLabel(s, tr) }));
    const list = parts.length > 1 ? tr('combo.and', { a: parts.slice(0, -1).join(', '), b: parts[parts.length - 1]! }) : parts.join('');
    message = tr('combo.pickAll', { list, amount: formatINR(COMBO_FLAT_CAP) });
  }
  return { filled: picked.length, total: slots.length, complete, itemsTotal, discount, message };
}
