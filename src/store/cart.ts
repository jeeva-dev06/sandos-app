import AsyncStorage from '@react-native-async-storage/async-storage';
import { create } from 'zustand';
import { createJSONStorage, persist } from 'zustand/middleware';
import { MAX_ITEM_QTY } from '@/api/types';
import {
  lineKey,
  normaliseTag,
  remainingFor,
  unitsPerLine,
  type CapLookup,
  type CartLine,
  type CartLineDraft,
} from '@/domain/cart';
import { newClientOrderId } from '@/lib/ids';
import { StorageKeys } from '@/lib/storageKeys';

export type AddResult =
  | { ok: true; added: number; clamped: boolean }
  | { ok: false; reason: 'STOCK' | 'MAX_QTY'; cap: number };

interface CartState {
  storeCode: string | null;
  lines: CartLine[];
  offerCode: string | null;
  redeemPoints: boolean;
  /** Idempotency key for the pending checkout; reset on any cart change. */
  clientOrderId: string | null;
  /**
   * v4.0 flash drop claimed from the home banner. Sent as `flashDropId` on
   * /quote and /orders while the dish is in the cart; the server prices it.
   */
  flashDrop: CartFlashDrop | null;

  add: (draft: CartLineDraft, capOf: CapLookup) => AddResult;
  addMany: (drafts: CartLineDraft[], capOf: CapLookup) => number;
  increment: (key: string, capOf: CapLookup) => AddResult;
  decrement: (key: string) => void;
  remove: (key: string) => void;
  setTag: (key: string, tag: string | null) => void;
  setOfferCode: (code: string | null) => void;
  setRedeemPoints: (on: boolean) => void;
  setFlashDrop: (drop: CartFlashDrop | null) => void;
  bindStore: (storeCode: string) => void;
  clear: () => void;
  ensureClientOrderId: () => string;
  /** A fresh idempotency key, after the online order it guarded was cancelled. */
  resetClientOrderId: () => void;
}

export interface CartFlashDrop {
  id: number;
  menuItemId: number;
}

/** The flashDropId to send: only while the drop's dish is still in the cart. */
export function activeFlashDropId(
  drop: CartFlashDrop | null | undefined,
  lines: Pick<CartLine, 'menuItemId' | 'isCombo'>[],
): number | null {
  if (!drop) return null;
  return lines.some((l) => !l.isCombo && l.menuItemId === drop.menuItemId) ? drop.id : null;
}

function limitFailure(line: Pick<CartLine, 'isCombo' | 'menuItemId' | 'comboItems'>, capOf: CapLookup): AddResult {
  let cap = MAX_ITEM_QTY;
  for (const id of unitsPerLine(line).keys()) cap = Math.min(cap, capOf(id));
  return { ok: false, reason: cap >= MAX_ITEM_QTY ? 'MAX_QTY' : 'STOCK', cap };
}

export const useCart = create<CartState>()(
  persist(
    (set, get) => ({
      storeCode: null,
      lines: [],
      offerCode: null,
      redeemPoints: false,
      clientOrderId: null,
      flashDrop: null,

      add: (draft, capOf) => {
        const itemTag = normaliseTag(draft.itemTag);
        const key = lineKey({ ...draft, itemTag });
        const lines = get().lines;
        const requested = Math.max(1, draft.quantity ?? 1);
        const allowed = remainingFor(lines, draft, capOf);
        if (allowed <= 0) return limitFailure(draft, capOf);
        const qty = Math.min(requested, allowed);
        const existing = lines.find((l) => l.key === key);
        const next = existing
          ? lines.map((l) => (l.key === key ? { ...l, quantity: l.quantity + qty } : l))
          : [...lines, { ...draft, itemTag, key, quantity: qty }];
        set({ lines: next, clientOrderId: null });
        return { ok: true, added: qty, clamped: qty < requested };
      },

      addMany: (drafts, capOf) => {
        let added = 0;
        for (const d of drafts) {
          const r = get().add(d, capOf);
          if (r.ok) added += r.added;
        }
        return added;
      },

      increment: (key, capOf) => {
        const line = get().lines.find((l) => l.key === key);
        if (!line) return { ok: false, reason: 'STOCK', cap: 0 };
        if (remainingFor(get().lines, line, capOf) <= 0) return limitFailure(line, capOf);
        set({
          lines: get().lines.map((l) => (l.key === key ? { ...l, quantity: l.quantity + 1 } : l)),
          clientOrderId: null,
        });
        return { ok: true, added: 1, clamped: false };
      },

      decrement: (key) =>
        set({
          lines: get()
            .lines.map((l) => (l.key === key ? { ...l, quantity: l.quantity - 1 } : l))
            .filter((l) => l.quantity > 0),
          clientOrderId: null,
        }),

      remove: (key) => set({ lines: get().lines.filter((l) => l.key !== key), clientOrderId: null }),

      setTag: (key, tag) => {
        const lines = get().lines;
        const line = lines.find((l) => l.key === key);
        if (!line) return;
        const itemTag = normaliseTag(tag);
        const newKey = lineKey({ ...line, itemTag });
        const others = lines.filter((l) => l.key !== key);
        const target = others.find((l) => l.key === newKey);
        const next = target
          ? others.map((l) => (l.key === newKey ? { ...l, quantity: l.quantity + line.quantity } : l))
          : lines.map((l) => (l.key === key ? { ...l, itemTag, key: newKey } : l));
        set({ lines: next, clientOrderId: null });
      },

      setOfferCode: (code) =>
        set({ offerCode: code ? code.trim().toUpperCase() : null, clientOrderId: null }),

      setRedeemPoints: (on) => set({ redeemPoints: on, clientOrderId: null }),

      setFlashDrop: (drop) => set({ flashDrop: drop, clientOrderId: null }),

      bindStore: (storeCode) => {
        if (get().storeCode === storeCode) return;
        set({ storeCode, lines: [], offerCode: null, redeemPoints: false, clientOrderId: null, flashDrop: null });
      },

      clear: () => set({ lines: [], offerCode: null, redeemPoints: false, clientOrderId: null, flashDrop: null }),

      resetClientOrderId: () => set({ clientOrderId: null }),

      ensureClientOrderId: () => {
        const existing = get().clientOrderId;
        if (existing) return existing;
        const id = newClientOrderId();
        set({ clientOrderId: id });
        return id;
      },
    }),
    {
      name: StorageKeys.cart,
      storage: createJSONStorage(() => AsyncStorage),
      version: 1,
      partialize: (s) => ({
        storeCode: s.storeCode,
        lines: s.lines,
        offerCode: s.offerCode,
        redeemPoints: s.redeemPoints,
        clientOrderId: s.clientOrderId,
        flashDrop: s.flashDrop,
      }),
    },
  ),
);
