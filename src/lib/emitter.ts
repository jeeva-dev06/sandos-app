type Listener<T> = (payload: T) => void;

/** Minimal typed event emitter used to decouple infrastructure from UI stores. */
export function createEmitter<T>() {
  const listeners = new Set<Listener<T>>();
  return {
    on(listener: Listener<T>): () => void {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    emit(payload: T): void {
      for (const l of [...listeners]) l(payload);
    },
    clear(): void {
      listeners.clear();
    },
  };
}
