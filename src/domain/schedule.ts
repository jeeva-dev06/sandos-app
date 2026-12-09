import { formatIstTime, toIstIso } from './time';

export type ScheduleChoice = 'ASAP' | '+30' | '+45' | '+60';

export const SCHEDULE_CHOICES: ScheduleChoice[] = ['ASAP', '+30', '+45', '+60'];

export function scheduleOffsetMinutes(choice: ScheduleChoice): number {
  return choice === 'ASAP' ? 0 : Number(choice.slice(1));
}

/** `scheduledFor` payload value: null for ASAP, otherwise an IST ISO timestamp. */
export function scheduledForValue(choice: ScheduleChoice, now: Date = new Date()): string | null {
  const mins = scheduleOffsetMinutes(choice);
  if (!mins) return null;
  return toIstIso(new Date(now.getTime() + mins * 60_000));
}

export function scheduleLabel(choice: ScheduleChoice, now: Date = new Date()): string {
  if (choice === 'ASAP') return 'ASAP';
  const mins = scheduleOffsetMinutes(choice);
  return `${formatIstTime(new Date(now.getTime() + mins * 60_000))}`;
}
