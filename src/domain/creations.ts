import type { MenuItem, SavedCreation, SelectedModifier } from '@/api/types';
import { validateModifiers } from './pricing';

/** Catalog option ids → cart modifiers; ids that are gone or switched off are dropped. */
export function modifiersFromOptionIds(item: MenuItem, optionIds: readonly number[]): SelectedModifier[] {
  const out: SelectedModifier[] = [];
  for (const id of new Set(optionIds)) {
    const group = item.modifierGroups.find((g) => g.options.some((o) => o.id === id && o.isAvailable));
    if (group) out.push({ groupId: group.id, optionId: id });
  }
  return out;
}

export type CreationReady =
  | { ok: true; item: MenuItem; modifiers: SelectedModifier[]; tag: string | null }
  /** The dish is gone, or a required choice no longer resolves: open the sheet instead. */
  | { ok: false; item: MenuItem | null; reason: 'missing' | 'needs-choice' };

export function resolveCreation(c: SavedCreation, itemsById: Map<number, MenuItem>): CreationReady {
  const item = itemsById.get(c.menuItemId) ?? null;
  if (!item) return { ok: false, item: null, reason: 'missing' };
  const modifiers = modifiersFromOptionIds(item, c.optionIds);
  if (!validateModifiers(item, modifiers).ok) return { ok: false, item, reason: 'needs-choice' };
  return { ok: true, item, modifiers, tag: c.itemTag?.trim() ? c.itemTag.trim() : null };
}

/** `SavedCreationIn.label` limit. */
export const CREATION_LABEL_MAX = 120;

/** "Paneer Tikka Sando" + ["Extra cheese"] → "Paneer Tikka Sando · Extra cheese" (≤ 120 chars). */
export function creationName(item: Pick<MenuItem, 'name'>, labels: string[]): string {
  return [item.name, ...labels].join(' · ').slice(0, CREATION_LABEL_MAX);
}
