import { useEffect, useState } from 'react';
import { istHourFloat } from '@/domain/time';

/** Current IST hour (fractional), refreshed every minute for dayparting badges. */
export function useIstHour(): number {
  const [hour, setHour] = useState(() => istHourFloat());
  useEffect(() => {
    const t = setInterval(() => setHour(istHourFloat()), 60_000);
    return () => clearInterval(t);
  }, []);
  return hour;
}
