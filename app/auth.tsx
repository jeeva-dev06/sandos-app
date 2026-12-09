import { router, useLocalSearchParams } from 'expo-router';
import { AuthScreen } from '@/screens/AuthScreen';

export default function AuthRoute() {
  const { reason } = useLocalSearchParams<{ reason?: string }>();
  return <AuthScreen reason={reason} onDone={() => (router.canGoBack() ? router.back() : router.replace('/'))} />;
}
