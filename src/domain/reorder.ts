import type { Category, CustomerOrder, MenuItem, OrderLineModifiers, SelectedModifier } from '@/api/types';
import { availabilityOf, isOrderable } from './availability';
import { itemCap, quantityOfItem, type CartLine, type CartLineDraft } from './cart';
import { unitPriceWithModifiers } from './pricing';
import { tEn, type Tr } from '@/i18n/translate';

export interface ReorderPlan {
  drafts: CartLineDraft[];
  skipped: { name: string; reason: string }[];
}

/**
 * Rebuilds a past order against the LIVE catalog: unavailable dishes are
 * skipped and quantities are clamped to the current kitchen stock.
 */
export function planReorder(
  order: CustomerOrder,
  items: MenuItem[],
  categories: Category[],
  currentLines: CartLine[],
  istHour: number,
  tr: Tr = tEn,
): ReorderPlan {
  const byId = new Map(items.map((i) => [i.id, i]));
  const catById = new Map(categories.map((c) => [c.id, c]));
  const drafts: CartLineDraft[] = [];
  const skipped: ReorderPlan['skipped'] = [];
  const reserved = new Map<number, number>();

  const remaining = (item: MenuItem) =>
    itemCap(item) - quantityOfItem(currentLines, item.id) - (reserved.get(item.id) ?? 0);

  for (const line of order.items) {
    if (line.isCombo) {
      // Combo dishes report their kiosk SKU in menuItemId; the numeric id is `id`.
      const comps = (line.comboItems ?? []).map((c) => ({ c, item: byId.get(c.id) }));
      const bad = comps.find(
        ({ item }) => !item || !isOrderable(availabilityOf(item, catById.get(item.categoryId), istHour, tr)),
      );
      if (bad) {
        skipped.push({ name: line.name, reason: tr('reorder.comboUnavailable', { name: bad.c.name }) });
        continue;
      }
      let qty = line.quantity;
      for (const { c, item } of comps) qty = Math.min(qty, Math.floor(remaining(item as MenuItem) / c.quantity));
      if (qty <= 0) {
        skipped.push({ name: line.name, reason: tr('reorder.outOfStock') });
        continue;
      }
      for (const { c, item } of comps) {
        const it = item as MenuItem;
        reserved.set(it.id, (reserved.get(it.id) ?? 0) + c.quantity * qty);
      }
      drafts.push({
        name: line.name,
        isVeg: comps.every(({ item }) => item?.isVeg),
        unitPrice: comps.reduce((n, { c, item }) => n + unitPriceWithModifiers(item as MenuItem, []) * c.quantity, 0),
        quantity: qty,
        modifiers: [],
        modifierLabels: comps.map(({ c }) => c.name),
        itemTag: line.itemTag || null,
        isCombo: true,
        comboItems: comps.map(({ c }) => ({ menuItemId: c.id, name: c.name, quantity: c.quantity })),
      });
      continue;
    }

    const item = line.menuItemId != null ? byId.get(line.menuItemId) : undefined;
    if (!item) {
      skipped.push({ name: line.name, reason: tr('reorder.offMenu') });
      continue;
    }
    const avail = availabilityOf(item, catById.get(item.categoryId), istHour, tr);
    if (!isOrderable(avail)) {
      skipped.push({ name: line.name, reason: avail.kind === 'later' ? avail.label : tr('reorder.soldOutNow') });
      continue;
    }
    // Map the stored option names back to live option ids; drop options that disappeared.
    const modifiers = rematchModifiers(item, line.modifiers);
    const qty = Math.min(line.quantity, remaining(item));
    if (qty <= 0) {
      skipped.push({ name: line.name, reason: tr('reorder.outOfStock') });
      continue;
    }
    reserved.set(item.id, (reserved.get(item.id) ?? 0) + qty);
    drafts.push({
      menuItemId: item.id,
      name: item.name,
      isVeg: item.isVeg,
      imageUrl: item.imageUrl,
      unitPrice: unitPriceWithModifiers(item, modifiers),
      quantity: qty,
      modifiers,
      modifierLabels: modifierNames(line.modifiers),
      itemTag: line.itemTag || null,
      isCombo: false,
    });
  }
  return { drafts, skipped };
}

/** Every option name a placed line recorded (flavour, spice / ice / sweetness, add-ons). */
export function modifierNames(mods: Partial<OrderLineModifiers> | null | undefined): string[] {
  if (!mods) return [];
  const names = [mods.selectedFlavor, mods.spiceLevel, mods.iceLevel, mods.sweetness, ...(mods.addOns ?? [])];
  return [...new Set(names.filter((n): n is string => typeof n === 'string' && n.trim().length > 0))];
}

/** Stored option names → live `{groupId, optionId}`; single-choice groups keep one option. */
export function rematchModifiers(item: MenuItem, mods: Partial<OrderLineModifiers> | null | undefined): SelectedModifier[] {
  const wanted = new Set(modifierNames(mods).map((n) => n.trim().toLowerCase()));
  const out: SelectedModifier[] = [];
  for (const group of item.modifierGroups) {
    const hits = group.options.filter((o) => o.isAvailable && wanted.has(o.name.trim().toLowerCase()));
    const keep = group.maxSelect <= 1 ? hits.slice(0, 1) : hits.slice(0, Math.max(1, group.maxSelect));
    for (const o of keep) out.push({ groupId: group.id, optionId: o.id });
  }
  return out;
}
