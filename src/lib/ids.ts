import { randomUUID } from 'expo-crypto';

/** RFC-4122 v4 id used as the idempotency key for order placement. */
export function newClientOrderId(): string {
  return randomUUID();
}
