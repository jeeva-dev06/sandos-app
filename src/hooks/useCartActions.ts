import { useCallback } from 'react';
import type { MenuItem, SelectedModifier } from '@/api/types';
import { itemCap, type CartLineDraft } from '@/domain/cart';
import { modifierLabels, unitPriceWithModifiers } from '@/domain/pricing';
import { haptics } from '@/lib/haptics';
import { useCart, type AddResult } from '@/store/cart';
import { toast } from '@/store/toast';
import { useMenu } from './useCatalog';
import { tEn, type Tr } from '@/i18n/translate';
import { tNow } from '@/i18n';

export function draftFor(item: MenuItem, modifiers: SelectedModifier[] = [], itemTag: string | null = null, quantity = 1): CartLineDraft {
  return {
    menuItemId: item.id,
    name: item.name,
    isVeg: item.isVeg,
    imageUrl: item.imageUrl,
    unitPrice: unitPriceWithModifiers(item, modifiers),
    quantity,
    modifiers,
    modifierLabels: modifierLabels(item, modifiers),
    itemTag,
    isCombo: false,
  };
}

export function limitMessage(r: Extract<AddResult, { ok: false }>, name?: string, tr: Tr = tEn): string {
  return r.reason === 'MAX_QTY'
    ? name
      ? tr('cart.maxFor', { n: r.cap, name })
      : tr('cart.max', { n: r.cap })
    : r.cap === 0
      ? tr('cart.soldOutName', { name: name ?? tr('cart.thisItem') })
      : tr('cart.onlyKitchen', { n: r.cap });
}

/** Cart mutations bound to the live catalog's stock caps, with haptic + toast feedback. */
export function useCartActions() {
  const { itemsById, store } = useMenu();
  const bindStore = useCart((s) => s.bindStore);
  const capOf = useCallback((id: number) => itemCap(itemsById.get(id)), [itemsById]);

  const ensureStore = useCallback(() => {
    if (store) bindStore(store.code);
  }, [store, bindStore]);

  const report = useCallback((r: AddResult, name?: string) => {
    if (r.ok) {
      if (r.clamped) {
        haptics.warn();
        toast(tNow('cart.clamped', { n: r.added }));
      }
    } else {
      haptics.warn();
      toast(limitMessage(r, name, tNow), 'error');
    }
    return r;
  }, []);

  const add = useCallback(
    (draft: CartLineDraft) => {
      ensureStore();
      return report(useCart.getState().add(draft, capOf), draft.name);
    },
    [capOf, ensureStore, report],
  );

  const increment = useCallback(
    (key: string, name?: string) => report(useCart.getState().increment(key, capOf), name),
    [capOf, report],
  );

  const addMany = useCallback(
    (drafts: CartLineDraft[]) => {
      ensureStore();
      return useCart.getState().addMany(drafts, capOf);
    },
    [capOf, ensureStore],
  );

  return { add, increment, addMany, capOf };
}
