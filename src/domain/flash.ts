import type { FlashDrop } from '@/api/types';
import { formatCountdown, parseIst } from './time';

/** Seconds until a drop ends (0 when over or unparsable). */
export function secondsLeft(drop: Pick<FlashDrop, 'endsAtIst'>, now: Date): number {
  const end = parseIst(drop.endsAtIst);
  return end ? Math.max(0, Math.floor((end.getTime() - now.getTime()) / 1000)) : 0;
}

/** Live drops only: time left and stock left; soonest-ending first. */
export function liveDrops(drops: FlashDrop[] | null | undefined, now: Date): FlashDrop[] {
  return (drops ?? [])
    .filter((d) => d.stockLeft > 0 && secondsLeft(d, now) > 0)
    .sort((a, b) => secondsLeft(a, now) - secondsLeft(b, now));
}

export const flashCountdown = (drop: Pick<FlashDrop, 'endsAtIst'>, now: Date): string => formatCountdown(secondsLeft(drop, now));

/** How many more of a drop the cart may take: drop stock minus what is already in the cart. */
export function flashRoom(drop: Pick<FlashDrop, 'stockLeft'>, inCart: number): number {
  return Math.max(0, drop.stockLeft - Math.max(0, inCart));
}

export function flashSavingsPercent(drop: Pick<FlashDrop, 'flashPrice' | 'originalPrice'>): number {
  if (!(drop.originalPrice > 0) || drop.flashPrice >= drop.originalPrice) return 0;
  return Math.round((1 - drop.flashPrice / drop.originalPrice) * 100);
}
