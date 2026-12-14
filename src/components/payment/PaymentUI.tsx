import { useEffect, useState } from 'react';
import { ActivityIndicator, Modal, StyleSheet, View } from 'react-native';
import { WebView } from 'react-native-webview';
import { Lock, RotateCcw, Wallet } from 'lucide-react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { Button, Sheet, Tap, Txt } from '@/components/ui';
import { useT } from '@/i18n';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { usePayment } from '@/store/payment';
import { INTERRUPT_KEY, razorpayCheckoutOptions, showTestModeBadge, type PayStep } from '@/domain/payment';
import { nativeRazorpayAvailable, openNativeCheckout, webCheckoutHtml, webMessageResult } from '@/lib/razorpay';
import { haptics } from '@/lib/haptics';

/** The subtle "Test mode" badge beside UPI while the server uses a Razorpay test key. */
export function TestModeBadge() {
  const c = useColors();
  const t = useT();
  const config = usePayment((s) => s.config);
  if (!showTestModeBadge(config)) return null;
  return (
    <View style={[styles.badge, { backgroundColor: c.amberTint }]} testID="razorpay-test-badge">
      <Txt variant="micro" color={c.amber}>
        {t('razorpay.testMode').toUpperCase()}
      </Txt>
    </View>
  );
}

const PROGRESS_KEY = { placing: 'razorpay.placing', creating: 'razorpay.opening', awaiting: 'razorpay.opening', verifying: 'razorpay.verifying' } as const;

/** One quiet line under the pay button while the order, attempt or verification is in flight. */
export function PaymentProgressLine() {
  const c = useColors();
  const t = useT();
  const step = usePayment((s) => s.step);
  const key = PROGRESS_KEY[step.kind as keyof typeof PROGRESS_KEY];
  if (!key) return null;
  return (
    <View style={styles.progress} testID="payment-progress">
      <ActivityIndicator size="small" color={c.accent} />
      <Txt variant="caption" color={c.inkMuted}>
        {t(key)}
      </Txt>
    </View>
  );
}

interface InterruptedProps {
  onRetry: () => void;
  onSwitchCash: () => void;
  onSignIn: () => void;
  /** Delivery pays at the door, pickup / dine-in at the counter. */
  cashAtCounter: boolean;
}

/**
 * Cancelled, failed or unconfirmed payments keep the cart and the order: retry on the same order, or pay by
 * cash instead. A missing sign-in gets its own calm prompt — never the server's raw "Not authenticated".
 */
export function PaymentInterruptedSheet({ onRetry, onSwitchCash, onSignIn, cashAtCounter }: InterruptedProps) {
  const c = useColors();
  const t = useT();
  const step = usePayment((s) => s.step);
  const dismiss = usePayment((s) => s.dismiss);
  const visible = step.kind === 'interrupted';
  const interrupted = step.kind === 'interrupted' ? step : null;

  if (interrupted?.reason === 'SIGN_IN') {
    return (
      <Sheet visible={visible} onClose={dismiss} title={t('razorpay.signInTitle')} testID="payment-signin-sheet">
        <View style={{ gap: space.md }}>
          <View style={[styles.lock, { backgroundColor: c.accentTint }]}>
            <Lock size={22} color={c.accent} />
          </View>
          <Txt color={c.inkMuted}>{t('razorpay.signInNeeded')}</Txt>
          <Button testID="payment-signin" label={t('razorpay.signInToPay')} onPress={onSignIn} />
          <Tap onPress={dismiss} style={styles.textAction} haptic="tap" testID="payment-signin-close">
            <Txt variant="label" color={c.inkMuted}>
              {t('razorpay.close')}
            </Txt>
          </Tap>
        </View>
      </Sheet>
    );
  }

  return (
    <Sheet visible={visible} onClose={dismiss} title={t('razorpay.title')} testID="payment-interrupted-sheet">
      <View style={{ gap: space.md }}>
        <Txt color={c.inkMuted} testID="payment-interrupted-message">
          {interrupted ? t(INTERRUPT_KEY[interrupted.reason]) : ''}
        </Txt>
        {interrupted?.detail ? (
          <Txt variant="caption" color={c.inkSubtle}>
            {interrupted.detail}
          </Txt>
        ) : null}
        <Button testID="payment-retry" label={t('razorpay.retry')} icon={<RotateCcw size={16} color={c.onAccent} />} onPress={onRetry} />
        <Button
          testID="payment-switch-cash"
          variant="secondary"
          label={t(cashAtCounter ? 'razorpay.switchCounter' : 'razorpay.switchCash')}
          icon={<Wallet size={16} color={c.accent} />}
          onPress={onSwitchCash}
        />
      </View>
    </Sheet>
  );
}

/**
 * Opens Razorpay once per attempt: the native SDK in EAS builds, else web Checkout in a WebView (Expo Go).
 * The result goes back to the payment store, which verifies with the server before anything is cleared.
 */
export function RazorpayGatewayHost() {
  const step = usePayment((s) => s.step);
  const gatewayOpened = usePayment((s) => s.gatewayOpened);
  const handle = usePayment((s) => s.handleGatewayResult);
  const [web, setWeb] = useState<string | null>(null);
  const insets = useSafeAreaInsets();
  const c = useColors();

  useEffect(() => {
    if (step.kind !== 'awaiting' || step.opened) return;
    gatewayOpened();
    const options = razorpayCheckoutOptions(step.rzp, step.order);
    if (nativeRazorpayAvailable()) {
      void openNativeCheckout(options).then((r) => {
        if (r.kind === 'success') haptics.success();
        void handle(r);
      });
    } else {
      setWeb(webCheckoutHtml(options));
    }
  }, [step, gatewayOpened, handle]);

  const closeWeb = (result: Parameters<typeof handle>[0]) => {
    setWeb(null);
    void handle(result);
  };

  return (
    <Modal visible={web !== null} animationType="slide" onRequestClose={() => closeWeb({ kind: 'cancelled' })} presentationStyle="pageSheet">
      <View style={{ flex: 1, backgroundColor: c.canvas, paddingBottom: insets.bottom }} testID="razorpay-web-checkout">
        {web ? (
          <WebView
            originWhitelist={['*']}
            source={{ html: web, baseUrl: 'https://checkout.razorpay.com' }}
            javaScriptEnabled
            onMessage={(e) => {
              const r = webMessageResult(e.nativeEvent.data);
              if (r) closeWeb(r);
            }}
          />
        ) : null}
      </View>
    </Modal>
  );
}

export const isPaymentStepBusy = (s: PayStep) => s.kind === 'placing' || s.kind === 'creating' || s.kind === 'awaiting' || s.kind === 'verifying';

const styles = StyleSheet.create({
  badge: { paddingHorizontal: space.xs, paddingVertical: 2, borderRadius: radius.pill, alignSelf: 'flex-start' },
  progress: { flexDirection: 'row', alignItems: 'center', gap: space.xs, justifyContent: 'center', paddingTop: space.xs },
  lock: { width: 48, height: 48, borderRadius: 24, alignItems: 'center', justifyContent: 'center' },
  textAction: { alignItems: 'center', paddingVertical: space.sm },
});
