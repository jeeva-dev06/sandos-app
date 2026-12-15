import { useCallback, useMemo, useState } from 'react';
import type { MenuItem, SelectedModifier } from '@/api/types';
import { haptics } from '@/lib/haptics';
import { useCart } from '@/store/cart';
import { toast } from '@/store/toast';
import { useFavorites, useToggleFavorite } from './useAccount';
import { draftFor, useCartActions } from './useCartActions';
import { useRequireAuth } from './useRequireAuth';
import { tNow } from '@/i18n';
import { kotLabel } from '@/components/menu/CustomizeSheet';

/** Shared wiring for every screen that renders DishCards. */
export function useMenuHandlers() {
  const { add, increment } = useCartActions();
  const decrement = useCart((s) => s.decrement);
  const [customizing, setCustomizing] = useState<MenuItem | null>(null);
  const favorites = useFavorites();
  const toggle = useToggleFavorite();
  const requireAuth = useRequireAuth();
  const favIds = useMemo(() => new Set(favorites.data?.menuItemIds ?? []), [favorites.data]);

  const onQuickAdd = useCallback(
    (item: MenuItem) => {
      const r = add(draftFor(item));
      if (r.ok) haptics.success();
    },
    [add],
  );

  const onConfirmCustomize = useCallback(
    (item: MenuItem, modifiers: SelectedModifier[], itemTag: string | null, quantity: number) => {
      const r = add(draftFor(item, modifiers, itemTag, quantity));
      if (r.ok) {
        haptics.success();
        setCustomizing(null);
        if (itemTag) toast(tNow('menu.taggedToast', { tag: kotLabel(itemTag, tNow) }), 'success');
      }
    },
    [add],
  );

  const onToggleFavorite = useCallback(
    (item: MenuItem) =>
      requireAuth(() => {
        const on = !favIds.has(item.id);
        toggle.mutate(
          { menuItemId: item.id, on },
          { onError: () => toast(tNow('fav.failed'), 'error') },
        );
        if (on) toast(tNow('fav.saved', { name: item.name }));
      }, 'favorites'),
    [requireAuth, favIds, toggle],
  );

  return {
    favIds,
    customizing,
    setCustomizing,
    onQuickAdd,
    onConfirmCustomize,
    onToggleFavorite,
    onIncrementLine: increment,
    onDecrementLine: decrement,
    onCustomize: setCustomizing,
  };
}
