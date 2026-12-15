import { useCallback } from 'react';
import { router } from 'expo-router';
import type { CustomerOrder } from '@/api/types';
import { planReorder } from '@/domain/reorder';
import { istHourFloat } from '@/domain/time';
import { haptics } from '@/lib/haptics';
import { useCart } from '@/store/cart';
import { toast } from '@/store/toast';
import { useCartActions } from './useCartActions';
import { useMenu } from './useCatalog';
import { useT } from '@/i18n';

/** 1-tap reorder that re-checks live stock & dayparting before filling the cart. */
export function useReorder() {
  const { items, categories } = useMenu();
  const { addMany } = useCartActions();
  const t = useT();
  return useCallback(
    (order: CustomerOrder) => {
      const plan = planReorder(order, items, categories, useCart.getState().lines, istHourFloat(), t);
      const added = plan.drafts.length ? addMany(plan.drafts) : 0;
      if (added === 0) {
        haptics.warn();
        toast(plan.skipped[0] ? t('reorder.skipped', plan.skipped[0]) : t('reorder.nothing'), 'error');
        return;
      }
      haptics.success();
      const items1 = (n: number) => t(n === 1 ? 'cart.itemsOne' : 'cart.itemsMany', { n });
      toast(
        plan.skipped.length
          ? t('reorder.addedSome', { items: items1(added), n: plan.skipped.length })
          : t('reorder.added', { items: items1(added) }),
        plan.skipped.length ? 'neutral' : 'success',
      );
      router.push('/checkout');
    },
    [items, categories, addMany, t],
  );
}
