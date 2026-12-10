import { useEffect, useState } from 'react';

/** A clock that ticks every `ms` while `active` (countdowns). Stops ticking when inactive. */
export function useNow(ms = 1000, active = true): Date {
  const [now, setNow] = useState(() => new Date());
  useEffect(() => {
    if (!active) return;
    setNow(new Date());
    const t = setInterval(() => setNow(new Date()), ms);
    return () => clearInterval(t);
  }, [ms, active]);
  return now;
}
