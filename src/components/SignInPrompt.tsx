import type { ReactNode } from 'react';
import { router } from 'expo-router';
import { EmptyState } from '@/components/ui';

export function SignInPrompt({ icon, title, body, reason }: { icon: ReactNode; title: string; body: string; reason: string }) {
  return (
    <EmptyState
      icon={icon}
      title={title}
      body={body}
      actionLabel="Sign in with OTP"
      onAction={() => router.push({ pathname: '/auth', params: { reason } })}
    />
  );
}
