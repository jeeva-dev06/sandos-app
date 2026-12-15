import { GSTIN_REGEX, type DietaryTag, type MenuItem } from '@/api/types';
import { tEn, type Tr } from '@/i18n/translate';

/**
 * What a passport preference rules out, matched against the merchant's
 * free-text `allergens` (v4.0 stores them as typed, e.g. "Gluten", "Dairy").
 */
const TAG_EXCLUDES: Partial<Record<DietaryTag, RegExp>> = {
  EGGLESS: /\begg/i,
  NUT_FREE: /nut|peanut|cashew|almond|pistachio|walnut/i,
  JAIN: /onion|garlic|\begg|potato|root/i,
  GLUTEN_FREE: /gluten|wheat|maida/i,
  DAIRY_FREE: /dairy|milk|cheese|butter|cream|paneer|lactose/i,
  VEGAN: /dairy|milk|cheese|butter|cream|paneer|lactose|\begg|honey/i,
};

/** Preferences that rule out every non-veg dish. */
const VEG_ONLY_TAGS: readonly DietaryTag[] = ['JAIN', 'VEGAN', 'VEG_ONLY'];

/**
 * Allergens in a dish that clash with the passport (lower-cased, as the
 * merchant wrote them), plus "meat" for a non-veg dish under a veg-only
 * preference. Dishes without allergen data never warn (no false alarms).
 */
export function passportConflicts(item: Pick<MenuItem, 'allergens' | 'isVeg'>, tags: readonly DietaryTag[]): string[] {
  const out = new Set<string>();
  const allergens = (item.allergens ?? []).map((a) => a.trim()).filter(Boolean);
  for (const tag of tags) {
    const rule = TAG_EXCLUDES[tag];
    if (!rule) continue;
    for (const a of allergens) if (rule.test(a)) out.add(a.toLowerCase());
  }
  if (!item.isVeg && tags.some((t) => VEG_ONLY_TAGS.includes(t))) out.add('meat');
  return [...out];
}

/** A dish passes the active filter chips only when it carries every selected tag. */
export function matchesDietFilters(item: Pick<MenuItem, 'dietaryTags'>, filters: readonly DietaryTag[]): boolean {
  if (!filters.length) return true;
  const have = new Set(item.dietaryTags ?? []);
  return filters.every((f) => have.has(f));
}

/** Chips only appear when the menu actually carries dietary data (v4.0 catalogs). */
export function menuHasDietData(items: Pick<MenuItem, 'dietaryTags'>[]): boolean {
  return items.some((i) => (i.dietaryTags?.length ?? 0) > 0);
}

/** 15-character GSTIN: state code, PAN, entity number, "Z", checksum (schemas/app.py `GSTIN`). */
export { GSTIN_REGEX };

export function normaliseGstin(v: string): string {
  return v.replace(/\s+/g, '').toUpperCase();
}

export const isValidGstin = (v: string): boolean => GSTIN_REGEX.test(normaliseGstin(v));

/** "380 kcal · 28g Protein" from `caloriesKcal` / `proteinG`; null without either. */
export function macroLine(item: Pick<MenuItem, 'caloriesKcal' | 'proteinG'>, tr: Tr = tEn): string | null {
  const parts: string[] = [];
  if (typeof item.caloriesKcal === 'number' && item.caloriesKcal > 0) parts.push(tr('macro.kcal', { n: Math.round(item.caloriesKcal) }));
  if (typeof item.proteinG === 'number' && item.proteinG > 0) parts.push(tr('macro.protein', { n: Math.round(item.proteinG) }));
  return parts.length ? parts.join(' · ') : null;
}

/** The merchant's portion text ("1 burger · 240 g"); null when blank. */
export function portionLine(item: Pick<MenuItem, 'portionInfo'>): string | null {
  const p = item.portionInfo?.trim();
  return p ? p : null;
}

/**
 * Pre-selects the passport's default spice level in a dish's spice group
 * (a radio group named "Spice…"), matching option names like "Medium" /
 * "Medium Spicy". Returns the option id, or null when nothing matches.
 */
export function spiceDefaultOption(item: Pick<MenuItem, 'modifierGroups'>, level: string | null | undefined): { groupId: number; optionId: number } | null {
  if (!level) return null;
  const want = level.toLowerCase();
  for (const g of item.modifierGroups) {
    if (!/spice|heat/i.test(g.name) || g.maxSelect > 1) continue;
    const opt = g.options.find((o) => o.isAvailable && o.name.toLowerCase().startsWith(want));
    if (opt) return { groupId: g.id, optionId: opt.id };
  }
  return null;
}
