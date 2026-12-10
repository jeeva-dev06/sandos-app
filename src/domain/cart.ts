import { MAX_ITEM_QTY, type MenuItem, type OrderLineInput, type SelectedModifier } from '@/api/types';

export interface CartComboComponent {
  menuItemId: number;
  name: string;
  quantity: number;
  modifiers?: SelectedModifier[];
}

export interface CartLine {
  key: string;
  /** Undefined for combo lines. */
  menuItemId?: number;
  name: string;
  isVeg: boolean;
  imageUrl?: string | null;
  /** Client-side preview price per unit; the server quote is authoritative. */
  unitPrice: number;
  quantity: number;
  modifiers: SelectedModifier[];
  modifierLabels: string[];
  itemTag: string | null;
  isCombo: boolean;
  comboItems?: CartComboComponent[];
}

export type CartLineDraft = Omit<CartLine, 'key' | 'quantity'> & { quantity?: number };

/** Max a single dish may reach: live stock, capped by the server limit of 50. */
export function itemCap(item: Pick<MenuItem, 'stockCount'> | undefined): number {
  const stock = item?.stockCount;
  return typeof stock === 'number' ? Math.max(0, Math.min(stock, MAX_ITEM_QTY)) : MAX_ITEM_QTY;
}

export function normaliseTag(tag: string | null | undefined): string | null {
  const t = (tag ?? '').trim().replace(/\s+/g, ' ').slice(0, 40);
  return t.length ? t : null;
}

function modsKey(mods: SelectedModifier[] = []): string {
  return [...mods]
    .sort((a, b) => a.groupId - b.groupId || a.optionId - b.optionId)
    .map((m) => `${m.groupId}:${m.optionId}`)
    .join(',');
}

/** Identical dish + modifiers + KOT tag merge into one line; anything else is a new line. */
export function lineKey(draft: Pick<CartLineDraft, 'menuItemId' | 'modifiers' | 'itemTag' | 'isCombo' | 'comboItems'>): string {
  const tag = normaliseTag(draft.itemTag) ?? '';
  if (draft.isCombo) {
    const parts = (draft.comboItems ?? [])
      .map((c) => `${c.menuItemId}x${c.quantity}[${modsKey(c.modifiers)}]`)
      .sort()
      .join('+');
    return `combo|${parts}|${tag}`;
  }
  return `item|${draft.menuItemId}|${modsKey(draft.modifiers)}|${tag}`;
}

/**
 * Units of a menu item already committed in the cart — across every
 * modifier variant AND inside combos.
 */
export function quantityOfItem(lines: CartLine[], menuItemId: number): number {
  let total = 0;
  for (const line of lines) {
    if (line.isCombo) {
      for (const c of line.comboItems ?? []) {
        if (c.menuItemId === menuItemId) total += c.quantity * line.quantity;
      }
    } else if (line.menuItemId === menuItemId) {
      total += line.quantity;
    }
  }
  return total;
}

/** Units of each menu item one unit of this line consumes. */
export function unitsPerLine(line: Pick<CartLine, 'isCombo' | 'menuItemId' | 'comboItems'>): Map<number, number> {
  const m = new Map<number, number>();
  if (line.isCombo) {
    for (const c of line.comboItems ?? []) m.set(c.menuItemId, (m.get(c.menuItemId) ?? 0) + c.quantity);
  } else if (line.menuItemId !== undefined) {
    m.set(line.menuItemId, 1);
  }
  return m;
}

export type CapLookup = (menuItemId: number) => number;

/** How many more units of `line` can be added without breaching any cap. */
export function remainingFor(
  lines: CartLine[],
  line: Pick<CartLine, 'isCombo' | 'menuItemId' | 'comboItems'>,
  capOf: CapLookup,
): number {
  let remaining = Number.POSITIVE_INFINITY;
  for (const [id, per] of unitsPerLine(line)) {
    const left = capOf(id) - quantityOfItem(lines, id);
    remaining = Math.min(remaining, Math.floor(left / per));
  }
  return Number.isFinite(remaining) ? Math.max(0, remaining) : 0;
}

export function cartCount(lines: CartLine[]): number {
  return lines.reduce((n, l) => n + l.quantity, 0);
}

export function cartPreviewTotal(lines: CartLine[]): number {
  return Math.round(lines.reduce((n, l) => n + l.unitPrice * l.quantity, 0) * 100) / 100;
}

/** Server limit for a KOT tag (`AppLineIn.tag`). The app keeps it tighter (40). */
export const SERVER_TAG_MAX = 60;

/**
 * Cart → `AppLineIn[]` for /quote, /orders and /upsells.
 * Modifiers travel as catalog option ids; the KOT tag as `tag` ("" for none —
 * the server field is a plain string and rejects null).
 */
export function toOrderLines(lines: CartLine[]): OrderLineInput[] {
  return lines.map((l) => {
    const tag = (normaliseTag(l.itemTag) ?? '').slice(0, SERVER_TAG_MAX);
    if (l.isCombo) {
      return {
        quantity: l.quantity,
        isCombo: true,
        comboItems: (l.comboItems ?? []).map((c) => ({ menuItemId: c.menuItemId, quantity: c.quantity })),
        tag,
      };
    }
    return {
      menuItemId: l.menuItemId,
      quantity: l.quantity,
      optionIds: [...new Set(l.modifiers.map((m) => m.optionId))],
      tag,
    };
  });
}

/** Distinct numeric dish ids in the cart, combo components included (`UpsellIn.cartItemIds`). */
export function cartItemIds(lines: CartLine[]): number[] {
  const ids = new Set<number>();
  for (const l of lines) {
    if (l.isCombo) (l.comboItems ?? []).forEach((c) => ids.add(c.menuItemId));
    else if (l.menuItemId != null) ids.add(l.menuItemId);
  }
  return [...ids].sort((a, b) => a - b).slice(0, 100);
}
