import { StyleSheet, View } from 'react-native';
import { router } from 'expo-router';
import { Bell } from 'lucide-react-native';
import { badgeLabel } from '@/domain/notifications';
import { useIsAuthed } from '@/hooks/useAccount';
import { useUnreadCount } from '@/hooks/useNotifications';
import { useColors } from '@/theme/ThemeProvider';
import { radius } from '@/theme/tokens';
import { Tap, Txt } from '@/components/ui';

/** Minimal bell with an Ember unread dot; only for signed-in customers. */
export function NotificationBell() {
  const c = useColors();
  const authed = useIsAuthed();
  const unread = useUnreadCount();
  if (!authed) return null;
  const label = badgeLabel(unread);
  return (
    <Tap
      testID="notification-bell"
      onPress={() => router.push('/notifications')}
      accessibilityRole="button"
      accessibilityLabel={label ? `Notifications, ${unread} unread` : 'Notifications'}
      style={[styles.btn, { backgroundColor: c.card, borderColor: c.hairline }]}
    >
      <Bell size={20} color={c.ink} strokeWidth={1.8} />
      {label ? (
        <View testID="notification-badge" style={[styles.badge, { backgroundColor: c.accent, borderColor: c.canvas }]}>
          <Txt variant="micro" tone="onAccent" tabular style={{ fontSize: 9, lineHeight: 11, letterSpacing: 0 }}>
            {label}
          </Txt>
        </View>
      ) : null}
    </Tap>
  );
}

const styles = StyleSheet.create({
  btn: { width: 44, height: 44, borderRadius: 22, borderWidth: 1, alignItems: 'center', justifyContent: 'center' },
  badge: {
    position: 'absolute',
    top: 4,
    right: 4,
    minWidth: 16,
    height: 16,
    paddingHorizontal: 3,
    borderRadius: radius.pill,
    borderWidth: 1.5,
    alignItems: 'center',
    justifyContent: 'center',
  },
});
