import type { MenuItem, SelectedModifier } from '@/api/types';

const round2 = (n: number) => Math.round(n * 100) / 100;

/** Price after the item's own discount (preview only — the quote is authoritative). */
export function effectivePrice(item: Pick<MenuItem, 'price' | 'discountPercent'>): number {
  if (!item.discountPercent) return item.price;
  return Math.round(item.price * (1 - item.discountPercent / 100));
}

export function hasDiscount(item: Pick<MenuItem, 'discountPercent'>): boolean {
  return item.discountPercent > 0;
}

export function modifierDelta(item: MenuItem, selected: SelectedModifier[]): number {
  let total = 0;
  for (const sel of selected) {
    const group = item.modifierGroups.find((g) => g.id === sel.groupId);
    const option = group?.options.find((o) => o.id === sel.optionId);
    if (option) total += option.priceDelta;
  }
  return round2(total);
}

export function modifierLabels(item: MenuItem, selected: SelectedModifier[]): string[] {
  const labels: string[] = [];
  for (const sel of selected) {
    const group = item.modifierGroups.find((g) => g.id === sel.groupId);
    const option = group?.options.find((o) => o.id === sel.optionId);
    if (option) labels.push(option.name);
  }
  return labels;
}

export function unitPriceWithModifiers(item: MenuItem, selected: SelectedModifier[]): number {
  return round2(effectivePrice(item) + modifierDelta(item, selected));
}

export type ModifierValidation = { ok: true } | { ok: false; groupId: number; message: string };

/** Enforces isRequired / minSelect / maxSelect for every group. */
export function validateModifiers(item: MenuItem, selected: SelectedModifier[]): ModifierValidation {
  for (const group of item.modifierGroups) {
    const count = selected.filter((s) => s.groupId === group.id).length;
    const min = group.isRequired ? Math.max(1, group.minSelect) : group.minSelect;
    if (count < min) {
      return { ok: false, groupId: group.id, message: `Choose ${min > 1 ? `${min} options` : 'an option'} for ${group.name}` };
    }
    if (group.maxSelect > 0 && count > group.maxSelect) {
      return { ok: false, groupId: group.id, message: `Pick up to ${group.maxSelect} for ${group.name}` };
    }
  }
  return { ok: true };
}

/** A required single-choice group renders as radio buttons. */
export function isRadioGroup(group: MenuItem['modifierGroups'][number]): boolean {
  return group.maxSelect === 1;
}
