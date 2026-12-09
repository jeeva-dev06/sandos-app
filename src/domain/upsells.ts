import type { UpsellHighlight, UpsellItem } from '@/api/types';

const LABEL: Record<UpsellHighlight, string> = {
  UNLOCKS_FREE_DELIVERY: 'Unlocks Free Delivery',
  PAIRS_WELL: 'Pairs Well',
  BESTSELLER: 'Bestseller',
  APP_EXCLUSIVE: 'App Exclusive',
};

export function upsellLabel(u: Pick<UpsellItem, 'highlight' | 'highlightLabel'>): string {
  return (u.highlightLabel ?? '').trim() || LABEL[u.highlight] || 'Pairs Well';
}

/** Hide dishes already in the cart and anything the live menu says can't be ordered now. */
export function visibleUpsells(list: UpsellItem[], inCart: Set<number>, orderable: (id: number) => boolean, max = 8): UpsellItem[] {
  const seen = new Set<number>();
  return list
    .filter((u) => {
      if (seen.has(u.menuItemId) || inCart.has(u.menuItemId) || !orderable(u.menuItemId)) return false;
      seen.add(u.menuItemId);
      return true;
    })
    .slice(0, max);
}
