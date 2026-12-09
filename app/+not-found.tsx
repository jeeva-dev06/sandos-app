import { View } from 'react-native';
import { router } from 'expo-router';
import { UtensilsCrossed } from 'lucide-react-native';
import { useColors } from '@/theme/ThemeProvider';
import { EmptyState } from '@/components/ui';

export default function NotFound() {
  const c = useColors();
  return (
    <View style={{ flex: 1, justifyContent: 'center', backgroundColor: c.canvas }}>
      <EmptyState
        icon={<UtensilsCrossed size={28} color={c.accent} />}
        title="This page isn’t on the menu"
        actionLabel="Back to home"
        onAction={() => router.replace('/')}
      />
    </View>
  );
}
