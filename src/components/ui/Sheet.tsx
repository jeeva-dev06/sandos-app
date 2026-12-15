import { useEffect, type ReactNode } from 'react';
import {
  KeyboardAvoidingView,
  Modal,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  View,
  useWindowDimensions,
} from 'react-native';
import Animated, { useAnimatedStyle, useSharedValue, withSpring, withTiming } from 'react-native-reanimated';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { X } from 'lucide-react-native';
import { useColors } from '@/theme/ThemeProvider';
import { motion, radius, space } from '@/theme/tokens';
import { Tap } from './Tap';
import { Txt } from './Txt';
import { useT } from '@/i18n';

export interface SheetProps {
  visible: boolean;
  onClose: () => void;
  title?: string;
  subtitle?: string;
  children: ReactNode;
  footer?: ReactNode;
  /** Max share of the screen height (0..1). */
  maxHeight?: number;
  testID?: string;
  scroll?: boolean;
}

/** Spring-animated bottom sheet with scrim, grab handle and safe-area footer. */
export function Sheet({ visible, onClose, title, subtitle, children, footer, maxHeight = 0.88, testID, scroll = true }: SheetProps) {
  const c = useColors();
  const t = useT();
  const insets = useSafeAreaInsets();
  const { height } = useWindowDimensions();
  const y = useSharedValue(height);
  const fade = useSharedValue(0);

  useEffect(() => {
    if (visible) {
      y.value = withSpring(0, motion.springSoft);
      fade.value = withTiming(1, { duration: motion.base });
    } else {
      y.value = height;
      fade.value = 0;
    }
  }, [visible, height, y, fade]);

  const panel = useAnimatedStyle(() => ({ transform: [{ translateY: y.value }] }));
  const scrim = useAnimatedStyle(() => ({ opacity: fade.value }));
  const Body = scroll ? ScrollView : View;

  return (
    <Modal visible={visible} transparent animationType="none" onRequestClose={onClose} statusBarTranslucent>
      <KeyboardAvoidingView style={styles.root} behavior={Platform.OS === 'ios' ? 'padding' : undefined}>
        <Animated.View style={[StyleSheet.absoluteFill, { backgroundColor: c.scrim }, scrim]}>
          <Pressable style={StyleSheet.absoluteFill} onPress={onClose} accessibilityLabel={t('common.closeSheet')} />
        </Animated.View>
        <Animated.View
          testID={testID}
          style={[
            styles.panel,
            { backgroundColor: c.canvas, maxHeight: height * maxHeight, paddingBottom: footer ? 0 : insets.bottom + space.md },
            panel,
          ]}
        >
          <View style={[styles.handle, { backgroundColor: c.hairline }]} />
          {title ? (
            <View style={styles.header}>
              <View style={{ flex: 1 }}>
                <Txt variant="title">{title}</Txt>
                {subtitle ? (
                  <Txt variant="body" tone="muted" style={{ marginTop: 2 }}>
                    {subtitle}
                  </Txt>
                ) : null}
              </View>
              <Tap
                onPress={onClose}
                accessibilityLabel={t('common.close')}
                style={[styles.close, { backgroundColor: c.card, borderColor: c.hairline }]}
              >
                <X size={18} color={c.ink} />
              </Tap>
            </View>
          ) : null}
          <Body
            {...(scroll ? { keyboardShouldPersistTaps: 'handled' as const, contentContainerStyle: styles.content } : { style: styles.content })}
          >
            {children}
          </Body>
          {footer ? (
            <View
              style={[
                styles.footer,
                { borderTopColor: c.hairline, backgroundColor: c.card, paddingBottom: insets.bottom + space.sm },
              ]}
            >
              {footer}
            </View>
          ) : null}
        </Animated.View>
      </KeyboardAvoidingView>
    </Modal>
  );
}

const styles = StyleSheet.create({
  root: { flex: 1, justifyContent: 'flex-end' },
  panel: { borderTopLeftRadius: radius.xl, borderTopRightRadius: radius.xl, overflow: 'hidden' },
  handle: { alignSelf: 'center', width: 40, height: 4, borderRadius: 2, marginTop: space.xs },
  header: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: space.sm,
    paddingHorizontal: space.lg,
    paddingTop: space.md,
    paddingBottom: space.xs,
  },
  close: { width: 40, height: 40, borderRadius: 20, alignItems: 'center', justifyContent: 'center', borderWidth: 1 },
  content: { paddingHorizontal: space.lg, paddingBottom: space.md, gap: space.md },
  footer: { paddingHorizontal: space.lg, paddingTop: space.sm, borderTopWidth: 1 },
});
