import type { Category, CustomerOrder, MenuItem } from '@/api/types';
import { availabilityOf, isOrderable } from './availability';
import { itemCap, quantityOfItem, type CartLine, type CartLineDraft } from './cart';
import { unitPriceWithModifiers } from './pricing';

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
      const comps = (line.comboItems ?? []).map((c) => ({ c, item: byId.get(c.menuItemId) }));
      const bad = comps.find(
        ({ item }) => !item || !isOrderable(availabilityOf(item, catById.get(item.categoryId), istHour)),
      );
      if (bad) {
        skipped.push({ name: line.name, reason: `${bad.c.name} is unavailable` });
        continue;
      }
      let qty = line.quantity;
      for (const { c, item } of comps) qty = Math.min(qty, Math.floor(remaining(item as MenuItem) / c.quantity));
      if (qty <= 0) {
        skipped.push({ name: line.name, reason: 'Out of stock' });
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
        itemTag: line.itemTag ?? null,
        isCombo: true,
        comboItems: comps.map(({ c }) => ({ menuItemId: c.menuItemId, name: c.name, quantity: c.quantity })),
      });
      continue;
    }

    const item = line.menuItemId != null ? byId.get(line.menuItemId) : undefined;
    if (!item) {
      skipped.push({ name: line.name, reason: 'No longer on the menu' });
      continue;
    }
    const avail = availabilityOf(item, catById.get(item.categoryId), istHour);
    if (!isOrderable(avail)) {
      skipped.push({ name: line.name, reason: avail.kind === 'later' ? avail.label : 'Sold out right now' });
      continue;
    }
    // Map modifier names back to live option ids; drop options that disappeared.
    const modifiers = line.modifiers.flatMap((m) => {
      const group = item.modifierGroups.find((g) => g.name === m.groupName);
      const opt = group?.options.find((o) => o.name === m.optionName && o.isAvailable);
      return group && opt ? [{ groupId: group.id, optionId: opt.id }] : [];
    });
    const qty = Math.min(line.quantity, remaining(item));
    if (qty <= 0) {
      skipped.push({ name: line.name, reason: 'Out of stock' });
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
      modifierLabels: line.modifiers.map((m) => m.optionName),
      itemTag: line.itemTag ?? null,
      isCombo: false,
    });
  }
  return { drafts, skipped };
}
