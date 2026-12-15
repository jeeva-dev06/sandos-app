import { useEffect, useState } from 'react';
import { StyleSheet, View, TouchableOpacity } from 'react-native';
import { Clock } from 'lucide-react-native';
import { useTheme } from '@/theme/ThemeProvider';
import { space } from '@/theme/tokens';
import { Txt } from '@/components/ui';
import { useT } from '@/i18n';

export function SnoozeBanner({
  onlineOrdersPausedUntil,
  onlinePauseReason,
  onExpire,
  onSchedule,
}: {
  onlineOrdersPausedUntil?: string | null;
  onlinePauseReason?: string | null;
  onExpire?: () => void;
  onSchedule?: (timeIso: string) => void;
}) {
  const { colors } = useTheme();
  const t = useT();
  const [timeLeft, setTimeLeft] = useState<{ mins: number; secs: number } | null>(null);

  useEffect(() => {
    if (!onlineOrdersPausedUntil) {
      setTimeLeft(null);
      return;
    }

    const updateTimer = () => {
      const now = new Date().getTime();
      const target = new Date(onlineOrdersPausedUntil).getTime();
      const diff = Math.max(0, Math.floor((target - now) / 1000));

      if (diff <= 0) {
        setTimeLeft(null);
        if (onExpire) onExpire();
        return;
      }

      const mins = Math.floor(diff / 60);
      const secs = diff % 60;
      setTimeLeft({ mins, secs });
    };

    updateTimer();
    const interval = setInterval(updateTimer, 1000);
    return () => clearInterval(interval);
  }, [onlineOrdersPausedUntil, onExpire]);

  if (!onlineOrdersPausedUntil || !timeLeft) return null;

  const formattedTime = `${timeLeft.mins.toString().padStart(2, '0')}:${timeLeft.secs.toString().padStart(2, '0')}`;

  // Format target reopening time (e.g. 8:45 PM)
  const targetDate = new Date(onlineOrdersPausedUntil);
  const reopenTimeStr = targetDate.toLocaleTimeString([], { hour: 'numeric', minute: '2-digit' });

  return (
    <View
      style={[
        styles.container,
        {
          backgroundColor: colors.amberTint,
          borderColor: colors.amber,
        },
      ]}
    >
      <View style={styles.topRow}>
        <Clock size={20} color={colors.amber} />
        <View style={{ flex: 1 }}>
          <Txt variant="bodyStrong" color={colors.ink}>
            {t('snooze.title', { time: reopenTimeStr, left: formattedTime })}
          </Txt>
          {onlinePauseReason ? (
            <Txt variant="caption" tone="muted" style={{ marginTop: 2 }}>
              {onlinePauseReason}
            </Txt>
          ) : null}
        </View>
      </View>

      {onSchedule ? (
        <TouchableOpacity
          activeOpacity={0.8}
          onPress={() => onSchedule(onlineOrdersPausedUntil)}
          style={[styles.scheduleBtn, { backgroundColor: colors.amber }]}
        >
          <Txt variant="caption" color="#FFFFFF" style={{ fontWeight: '600' }}>
            {t('snooze.schedule', { time: reopenTimeStr })}
          </Txt>
        </TouchableOpacity>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    padding: space.md,
    borderRadius: 12,
    borderWidth: 1,
    gap: space.xs,
    marginHorizontal: space.md,
    marginVertical: space.xs,
  },
  topRow: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: space.xs,
  },
  scheduleBtn: {
    paddingVertical: 8,
    paddingHorizontal: 12,
    borderRadius: 8,
    alignSelf: 'flex-start',
    marginTop: 4,
  },
});
