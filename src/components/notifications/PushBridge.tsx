import { useEffect, useRef } from 'react';
import { router } from 'expo-router';
import { useQueryClient } from '@tanstack/react-query';
import { patchMe } from '@/api/endpoints';
import { queryKeys } from '@/api/queryClient';
import { useServerConfig } from '@/config/serverUrl';
import { trackerHrefForPush } from '@/domain/notifications';
import { configureNotificationHandling, subscribeToNotifications, syncPushToken } from '@/lib/notifications';
import { useBanner } from '@/store/banner';
import { useSession } from '@/store/session';

/** Delay before the one-time permission prompt, so it never fights the sign-in modal closing. */
export const PROMPT_DELAY_MS = 1_200;

/**
 * Wires push into the app: foreground banner, tap → /tracker/[orderId], and
 * token sync after sign-in. Renders nothing; safe in Expo Go and emulators.
 */
export function PushBridge() {
  const qc = useQueryClient();
  const authed = useSession((s) => s.status === 'authenticated');
  const signedInAt = useSession((s) => s.signedInAt);
  const baseUrl = useServerConfig((s) => s.baseUrl);
  const lastPrompted = useRef<number | null>(null);

  useEffect(() => {
    configureNotificationHandling();
    return subscribeToNotifications({
      onForeground: (n) => {
        void qc.invalidateQueries({ queryKey: queryKeys.notifications });
        useBanner.getState().show({ title: n.title, body: n.body, href: trackerHrefForPush(n.data) });
      },
      onOpen: (n) => {
        const href = trackerHrefForPush(n.data);
        void qc.invalidateQueries({ queryKey: queryKeys.notifications });
        if (href) router.push(href);
      },
    });
  }, [qc]);

  useEffect(() => {
    if (!authed) return;
    // Prompt only right after an OTP sign-in in this run; otherwise just keep a granted token in sync.
    const prompt = signedInAt !== null && lastPrompted.current !== signedInAt;
    if (prompt) lastPrompted.current = signedInAt;
    const t = setTimeout(() => void syncPushToken({ prompt, baseUrl, patch: patchMe }), prompt ? PROMPT_DELAY_MS : 0);
    return () => clearTimeout(t);
  }, [authed, signedInAt, baseUrl]);

  return null;
}
