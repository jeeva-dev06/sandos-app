import type { ReactNode } from 'react';
import { router } from 'expo-router';
import { EmptyState } from '@/components/ui';
import { useT } from '@/i18n';

export function SignInPrompt({ icon, title, body, reason }: { icon: ReactNode; title: string; body: string; reason: string }) {
  const t = useT();
  return (
    <EmptyState
      icon={icon}
      title={title}
      body={body}
      actionLabel={t('signin.cta')}
      onAction={() => router.push({ pathname: '/auth', params: { reason } })}
    />
  );
}
