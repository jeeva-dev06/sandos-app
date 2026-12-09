interface Persisted {
  persist: { hasHydrated: () => boolean; onFinishHydration: (fn: () => void) => () => void };
}

/** Resolves once a zustand `persist` store has rehydrated from AsyncStorage. */
export function waitForHydration(store: Persisted, timeoutMs = 1500): Promise<void> {
  if (store.persist.hasHydrated()) return Promise.resolve();
  return new Promise((resolve) => {
    const t = setTimeout(resolve, timeoutMs);
    const unsub = store.persist.onFinishHydration(() => {
      clearTimeout(t);
      unsub();
      resolve();
    });
  });
}
