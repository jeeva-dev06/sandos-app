import type { FlashDrop } from '@/api/types';
import { formatCountdown, parseIst } from './time';

/**
 * Seconds until a drop ends (0 when over or unparsable). Uses `expiresAtIst`
 * against the device clock; `secondsLeft` from the server is only the value
 * when the response was built.
 */
export function secondsLeft(drop: Pick<FlashDrop, 'expiresAtIst'>, now: Date): number {
  const end = parseIst(drop.expiresAtIst);
  return end ? Math.max(0, Math.floor((end.getTime() - now.getTime()) / 1000)) : 0;
}

/** Live drops only (server `isLive`, stock and time left); soonest-ending first. */
export function liveDrops(drops: FlashDrop[] | null | undefined, now: Date): FlashDrop[] {
  return (drops ?? [])
    .filter((d) => d.isLive !== false && d.remainingQty > 0 && secondsLeft(d, now) > 0)
    .sort((a, b) => secondsLeft(a, now) - secondsLeft(b, now));
}

export const flashCountdown = (drop: Pick<FlashDrop, 'expiresAtIst'>, now: Date): string =>
  formatCountdown(secondsLeft(drop, now));

/** How many more of a drop the cart may take: drop stock minus what is already in the cart. */
export function flashRoom(drop: Pick<FlashDrop, 'remainingQty'>, inCart: number): number {
  return Math.max(0, drop.remainingQty - Math.max(0, inCart));
}

/**
 * Preview of the drop price (`price × (1 − discountPercent / 100)`, to the
 * paisa). Display only — /quote with `flashDropId` is the price of record.
 */
export function flashPreviewPrice(basePrice: number, drop: Pick<FlashDrop, 'discountPercent'>): number {
  const pct = Math.min(100, Math.max(0, drop.discountPercent));
  return Math.round(basePrice * (100 - pct)) / 100;
}
