import * as Haptics from 'expo-haptics';

const safe = (p: Promise<void>) => {
  p.catch(() => undefined);
};

export const haptics = {
  tap: () => safe(Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Light)),
  firm: () => safe(Haptics.impactAsync(Haptics.ImpactFeedbackStyle.Medium)),
  select: () => safe(Haptics.selectionAsync()),
  success: () => safe(Haptics.notificationAsync(Haptics.NotificationFeedbackType.Success)),
  warn: () => safe(Haptics.notificationAsync(Haptics.NotificationFeedbackType.Warning)),
  error: () => safe(Haptics.notificationAsync(Haptics.NotificationFeedbackType.Error)),
};
