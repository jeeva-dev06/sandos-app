import type { UpsellItem } from '@/api/types';
import { tEn, type StringKey, type Tr } from '@/i18n/translate';

/** The server's own tags we can say in the customer's language; any other tag is shown as sent. */
const UPSELL_TAG_KEYS: Record<string, StringKey> = {
  'pairs well': 'upsell.pairsWell',
  'unlocks free delivery': 'upsell.freeDelivery',
  bestseller: 'upsell.bestseller',
};

/** The server already sends display-ready tags ("Unlocks Free Delivery", "Pairs Well", "Bestseller"). */
export function upsellLabel(u: Pick<UpsellItem, 'upsellTag'>, tr: Tr = tEn): string {
  const tag = (u.upsellTag ?? '').trim();
  const known = UPSELL_TAG_KEYS[tag.toLowerCase()];
  if (known) return tr(known);
  return tag || tr('upsell.pairsWell');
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
