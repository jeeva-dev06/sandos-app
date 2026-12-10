import type { MenuItem } from '@/api/types';
import { effectivePrice } from './pricing';

export type FilterKey = 'veg' | 'bestseller' | 'under199' | 'spicy';

export const FILTERS: { key: FilterKey | 'combos'; label: string }[] = [
  { key: 'veg', label: 'Veg Only' },
  { key: 'bestseller', label: 'Bestsellers' },
  { key: 'under199', label: 'Under ₹199' },
  { key: 'spicy', label: 'Spicy' },
  { key: 'combos', label: 'Combos' },
];

export function matchesFilters(item: MenuItem, filters: ReadonlySet<FilterKey>): boolean {
  if (filters.has('veg') && !item.isVeg) return false;
  if (filters.has('bestseller') && !item.isBestseller) return false;
  if (filters.has('under199') && effectivePrice(item) > 199) return false;
  if (filters.has('spicy') && item.spiceLevel !== 'SPICY' && item.spiceLevel !== 'MEDIUM') return false;
  return true;
}

export function searchItems(items: MenuItem[], query: string): MenuItem[] {
  const q = query.trim().toLowerCase();
  if (!q) return [];
  const terms = q.split(/\s+/);
  return items
    .map((i) => {
      const hay = `${i.name} ${i.description} ${i.nameTa ?? ''} ${i.descriptionTa ?? ''}`.toLowerCase();
      if (!terms.every((t) => hay.includes(t))) return null;
      const score = (i.name.toLowerCase().startsWith(q) ? 3 : 0) + (i.name.toLowerCase().includes(q) ? 2 : 0) + (i.isBestseller ? 1 : 0);
      return { i, score };
    })
    .filter((x): x is { i: MenuItem; score: number } => !!x)
    .sort((a, b) => b.score - a.score)
    .map((x) => x.i);
}
