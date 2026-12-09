import { createEmitter } from '@/lib/emitter';

export type SessionEndReason = 'refresh_failed' | 'logout' | 'server_changed';

/** Fired whenever credentials are wiped so UI state & caches can reset. */
export const sessionEnded = createEmitter<SessionEndReason>();
