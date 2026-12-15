import { View } from 'react-native';
import { router } from 'expo-router';
import { UtensilsCrossed } from 'lucide-react-native';
import { useColors } from '@/theme/ThemeProvider';
import { EmptyState } from '@/components/ui';
import { useT } from '@/i18n';

export default function NotFound() {
  const c = useColors();
  const t = useT();
  return (
    <View style={{ flex: 1, justifyContent: 'center', backgroundColor: c.canvas }}>
      <EmptyState
        icon={<UtensilsCrossed size={28} color={c.accent} />}
        title={t('nf.title')}
        actionLabel={t('nf.back')}
        onAction={() => router.replace('/')}
      />
    </View>
  );
}
