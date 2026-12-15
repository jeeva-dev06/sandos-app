import type { Category, MenuItem } from '@/api/types';
import { formatHour, isWithinHours } from './time';
import { tEn, type Tr } from '@/i18n/translate';

export const LOW_STOCK_THRESHOLD = 5;

export type Availability =
  | { kind: 'available' }
  | { kind: 'low'; left: number }
  | { kind: 'soldOut' }
  | { kind: 'later'; fromHour: number; label: string };

/**
 * Live kitchen availability for a dish: sold-out flags and stock come from the
 * KDS, dayparting windows (item or category) are evaluated in IST.
 */
export function availabilityOf(
  item: MenuItem,
  category: Category | undefined,
  istHour: number,
  tr: Tr = tEn,
): Availability {
  if (!item.isAvailable || item.stockCount === 0) return { kind: 'soldOut' };

  const windows: { from?: number | null; to?: number | null }[] = [
    { from: category?.availableFromHour, to: category?.availableToHour },
    { from: item.availableFromHour, to: item.availableToHour },
  ];
  for (const w of windows) {
    if (!isWithinHours(w.from, w.to, istHour)) {
      const fromHour = w.from as number;
      return { kind: 'later', fromHour, label: tr('avail.at', { time: formatHour(fromHour) }) };
    }
  }

  if (typeof item.stockCount === 'number' && item.stockCount <= LOW_STOCK_THRESHOLD) {
    return { kind: 'low', left: item.stockCount };
  }
  return { kind: 'available' };
}

export const isOrderable = (a: Availability): boolean => a.kind === 'available' || a.kind === 'low';

export function stockLabel(a: Availability, tr: Tr = tEn): string | null {
  switch (a.kind) {
    case 'low':
      return tr('avail.onlyLeft', { n: a.left });
    case 'soldOut':
      return tr('avail.soldOut');
    case 'later':
      return a.label;
    default:
      return null;
  }
}
