import type { UpsellItem } from '@/api/types';

/** The server already sends display-ready tags ("Unlocks Free Delivery", "Pairs Well", "Bestseller"). */
export function upsellLabel(u: Pick<UpsellItem, 'upsellTag'>): string {
  return (u.upsellTag ?? '').trim() || 'Pairs Well';
}

export const unlocksFreeDelivery = (u: Pick<UpsellItem, 'upsellTag'>): boolean =>
  upsellLabel(u).toLowerCase().includes('free delivery');

/** Hide dishes already in the cart and anything the live menu says can't be ordered now. */
export function visibleUpsells(list: UpsellItem[], inCart: Set<number>, orderable: (id: number) => boolean, max = 8): UpsellItem[] {
  const seen = new Set<number>();
  return list
    .filter((u) => {
      if (seen.has(u.id) || inCart.has(u.id) || !orderable(u.id)) return false;
      seen.add(u.id);
      return true;
    })
    .slice(0, max);
}
