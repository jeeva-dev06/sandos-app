import type { Allergen, DietaryTag, MenuItem } from '@/api/types';

/** Restrictions a passport tag implies, as allergens a dish must not contain. */
const TAG_EXCLUDES: Partial<Record<DietaryTag, Allergen[]>> = {
  EGGLESS: ['EGG'],
  NUT_FREE: ['NUTS'],
  JAIN: ['ONION_GARLIC', 'EGG'],
};

export const ALLERGEN_LABEL: Record<Allergen, string> = {
  NUTS: 'nuts',
  DAIRY: 'dairy',
  GLUTEN: 'gluten',
  EGG: 'egg',
  SOY: 'soy',
  ONION_GARLIC: 'onion & garlic',
};

/**
 * Allergens in a dish that clash with the passport. Jain also excludes any
 * non-veg dish. Dishes without allergen data never warn (no false alarms).
 */
export function passportConflicts(item: Pick<MenuItem, 'allergens' | 'isVeg'>, tags: readonly DietaryTag[]): string[] {
  const out = new Set<string>();
  const allergens = new Set(item.allergens ?? []);
  for (const tag of tags) {
    for (const a of TAG_EXCLUDES[tag] ?? []) if (allergens.has(a)) out.add(ALLERGEN_LABEL[a]);
  }
  if (tags.includes('JAIN') && !item.isVeg) out.add('meat');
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

/** 15-character GSTIN: state code, PAN, entity number, "Z", checksum. */
export const GSTIN_REGEX = /^\d{2}[A-Z]{5}\d{4}[A-Z][1-9A-Z]Z[0-9A-Z]$/;

export function normaliseGstin(v: string): string {
  return v.replace(/\s+/g, '').toUpperCase();
}

export const isValidGstin = (v: string): boolean => GSTIN_REGEX.test(normaliseGstin(v));

/** "380 kcal · 28g Protein" (protein omitted when unknown); null without macro data. */
export function macroLine(item: Pick<MenuItem, 'macros'>): string | null {
  const m = item.macros;
  if (!m || !(m.kcal > 0)) return null;
  const parts = [`${Math.round(m.kcal)} kcal`];
  if (typeof m.proteinG === 'number' && m.proteinG > 0) parts.push(`${Math.round(m.proteinG)}g Protein`);
  return parts.join(' · ');
}

/** "Serves 1 · 320g"; null without portion data. */
export function portionLine(item: Pick<MenuItem, 'portionInfo'>): string | null {
  const p = item.portionInfo;
  if (!p || !(p.serves > 0)) return null;
  return typeof p.grams === 'number' && p.grams > 0 ? `Serves ${p.serves} · ${Math.round(p.grams)}g` : `Serves ${p.serves}`;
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
