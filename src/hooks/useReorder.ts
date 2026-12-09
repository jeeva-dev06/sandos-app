import { useCallback } from 'react';
import { router } from 'expo-router';
import type { CustomerOrder } from '@/api/types';
import { planReorder } from '@/domain/reorder';
import { istHourFloat } from '@/domain/time';
import { haptics } from '@/lib/haptics';
import { pluralize } from '@/lib/format';
import { useCart } from '@/store/cart';
import { toast } from '@/store/toast';
import { useCartActions } from './useCartActions';
import { useMenu } from './useCatalog';

/** 1-tap reorder that re-checks live stock & dayparting before filling the cart. */
export function useReorder() {
  const { items, categories } = useMenu();
  const { addMany } = useCartActions();
  return useCallback(
    (order: CustomerOrder) => {
      const plan = planReorder(order, items, categories, useCart.getState().lines, istHourFloat());
      const added = plan.drafts.length ? addMany(plan.drafts) : 0;
      if (added === 0) {
        haptics.warn();
        toast(plan.skipped[0] ? `${plan.skipped[0].name}: ${plan.skipped[0].reason}` : 'Nothing to reorder right now', 'error');
        return;
      }
      haptics.success();
      toast(
        plan.skipped.length
          ? `${pluralize(added, 'item')} added · ${plan.skipped.length} unavailable`
          : `${pluralize(added, 'item')} added to cart`,
        plan.skipped.length ? 'neutral' : 'success',
      );
      router.push('/checkout');
    },
    [items, categories, addMany],
  );
}
