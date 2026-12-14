import { useEffect, useRef, useState, type ComponentRef } from 'react';
import { KeyboardAvoidingView, Platform, Pressable, ScrollView, StyleSheet, TextInput, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { ShieldCheck, Sparkles, X } from 'lucide-react-native';
import { ApiError } from '@/api/client';
import { requestOtp, verifyOtp } from '@/api/endpoints';
import { PHONE_REGEX } from '@/api/types';
import { haptics } from '@/lib/haptics';
import { formatPhone } from '@/lib/format';
import { useSession } from '@/store/session';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { fonts, radius, space } from '@/theme/tokens';
import { Button, Tap, TextField, Txt } from '@/components/ui';

export const OTP_LENGTH = 6;
export const RESEND_SECONDS = 30;

const REASON_COPY: Record<string, string> = {
  checkout: 'Sign in to place your order — your cart is saved.',
  upi: 'Sign in with OTP to pay via UPI — your cart is saved and payment continues right after.',
  favorites: 'Sign in to save dishes you love.',
  orders: 'Sign in to track your orders live.',
  profile: 'Sign in to earn Sandos Rewards on every order.',
  addresses: 'Sign in to save your delivery addresses.',
};

export function OtpBoxes({ value, onChange, autoFocus = true }: { value: string; onChange: (v: string) => void; autoFocus?: boolean }) {
  const c = useColors();
  const ref = useRef<ComponentRef<typeof TextInput>>(null);
  return (
    <Pressable onPress={() => ref.current?.focus()} accessibilityLabel="One-time password" style={styles.boxes}>
      {Array.from({ length: OTP_LENGTH }, (_, i) => {
        const ch = value[i];
        const focused = i === Math.min(value.length, OTP_LENGTH - 1);
        return (
          <View
            key={i}
            testID={`otp-box-${i}`}
            style={[styles.box, { backgroundColor: c.card, borderColor: focused ? c.accent : ch ? c.ink : c.hairline }]}
          >
            <Txt variant="title" tabular>
              {ch ?? ''}
            </Txt>
          </View>
        );
      })}
      <TextInput
        ref={ref}
        testID="otp-input"
        value={value}
        onChangeText={(t) => onChange(t.replace(/\D/g, '').slice(0, OTP_LENGTH))}
        keyboardType="number-pad"
        textContentType="oneTimeCode"
        autoComplete="sms-otp"
        autoFocus={autoFocus}
        maxLength={OTP_LENGTH}
        caretHidden
        style={styles.hiddenInput}
      />
    </Pressable>
  );
}

export function AuthScreen({ reason, onDone }: { reason?: string; onDone: () => void }) {
  const c = useColors();
  const insets = useSafeAreaInsets();
  const signIn = useSession((s) => s.signIn);
  const [step, setStep] = useState<'phone' | 'otp'>('phone');
  const [phone, setPhone] = useState('');
  const [otp, setOtp] = useState('');
  const [devOtp, setDevOtp] = useState<string | null>(null);
  const [seconds, setSeconds] = useState(0);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const verifying = useRef(false);

  useEffect(() => {
    if (seconds <= 0) return;
    const t = setTimeout(() => setSeconds((s) => s - 1), 1000);
    return () => clearTimeout(t);
  }, [seconds]);

  const phoneValid = PHONE_REGEX.test(phone);

  const sendOtp = async () => {
    if (!phoneValid || busy) return;
    setBusy(true);
    setError(null);
    try {
      const res = await requestOtp(phone);
      setDevOtp(res.devOtp ?? null);
      setStep('otp');
      setOtp('');
      setSeconds(RESEND_SECONDS);
      haptics.success();
    } catch (e) {
      haptics.error();
      setError(e instanceof ApiError ? e.detail : 'Could not send OTP');
    } finally {
      setBusy(false);
    }
  };

  const verify = async (code: string) => {
    if (code.length !== OTP_LENGTH || verifying.current) return;
    verifying.current = true;
    setBusy(true);
    setError(null);
    try {
      const res = await verifyOtp(phone, code);
      await signIn(res);
      haptics.success();
      toast(res.customer.name ? `Welcome back, ${res.customer.name.split(' ')[0]}` : 'You’re signed in', 'success');
      onDone();
    } catch (e) {
      haptics.error();
      setOtp('');
      setError(e instanceof ApiError ? e.detail : 'That code didn’t work');
    } finally {
      verifying.current = false;
      setBusy(false);
    }
  };

  const onOtpChange = (v: string) => {
    setOtp(v);
    setError(null);
    if (v.length === OTP_LENGTH) void verify(v);
  };

  return (
    <KeyboardAvoidingView style={{ flex: 1, backgroundColor: c.canvas }} behavior={Platform.OS === 'ios' ? 'padding' : undefined} testID="auth-screen">
      <ScrollView keyboardShouldPersistTaps="handled" contentContainerStyle={[styles.body, { paddingTop: insets.top + space.md, paddingBottom: insets.bottom + space.xl }]}>
        <View style={styles.top}>
          <View style={[styles.mark, { backgroundColor: c.accent }]}>
            <Txt variant="title" color={c.onAccent}>
              S
            </Txt>
          </View>
          <Tap onPress={onDone} accessibilityLabel="Close" style={[styles.close, { backgroundColor: c.card, borderColor: c.hairline }]}>
            <X size={18} color={c.ink} />
          </Tap>
        </View>

        {step === 'phone' ? (
          <View style={{ gap: space.md }}>
            <View style={{ gap: space.xs }}>
              <Txt variant="display">Order direct from Sandos</Txt>
              <Txt variant="body" tone="muted">
                {(reason && REASON_COPY[reason]) || 'Log in or sign up with your mobile number.'}
              </Txt>
            </View>
            <TextField
              testID="phone-input"
              label="Mobile number"
              value={phone}
              onChangeText={(t) => {
                setPhone(t.replace(/\D/g, '').slice(0, 10));
                setError(null);
              }}
              keyboardType="phone-pad"
              autoComplete="tel"
              textContentType="telephoneNumber"
              autoFocus
              maxLength={10}
              placeholder="98765 43210"
              error={error ?? (phone.length === 10 && !phoneValid ? 'Enter a valid Indian mobile number' : null)}
              style={{ fontFamily: fonts.semibold, fontSize: 17, letterSpacing: 1 }}
              prefix={
                <Txt variant="bodyStrong" style={{ fontSize: 17 }}>
                  🇮🇳 +91
                </Txt>
              }
            />
            <Button testID="send-otp" label="Get OTP" disabled={!phoneValid} loading={busy} loadingLabel="Sending OTP…" onPress={() => void sendOtp()} />
            <View style={styles.trust}>
              <ShieldCheck size={14} color={c.veg} />
              <Txt variant="caption" tone="muted">
                We never share your number. No spam, ever.
              </Txt>
            </View>
          </View>
        ) : (
          <View style={{ gap: space.md }}>
            <View style={{ gap: space.xs }}>
              <Txt variant="display">Enter the code</Txt>
              <Txt variant="body" tone="muted">
                Sent to {formatPhone(phone)} ·{' '}
                <Txt
                  variant="bodyStrong"
                  tone="accent"
                  onPress={() => {
                    setStep('phone');
                    setOtp('');
                    setError(null);
                  }}
                >
                  Change
                </Txt>
              </Txt>
            </View>
            <OtpBoxes value={otp} onChange={onOtpChange} />
            {error ? (
              <Txt variant="caption" tone="danger" testID="otp-error">
                {error}
              </Txt>
            ) : null}
            {devOtp ? (
              <Tap
                testID="dev-otp-pill"
                onPress={() => onOtpChange(devOtp)}
                style={[styles.devPill, { backgroundColor: c.accentTint, borderColor: c.hairline }]}
              >
                <Sparkles size={14} color={c.accent} />
                <Txt variant="caption" tone="accent">
                  Test build · tap to autofill code
                </Txt>
              </Tap>
            ) : null}
            <Button
              testID="verify-otp"
              label="Verify & continue"
              disabled={otp.length !== OTP_LENGTH}
              loading={busy}
              loadingLabel="Verifying…"
              onPress={() => void verify(otp)}
            />
            <View style={styles.resend}>
              {seconds > 0 ? (
                <Txt variant="caption" tone="muted" tabular testID="resend-timer">
                  Resend code in 0:{String(seconds).padStart(2, '0')}
                </Txt>
              ) : (
                <Tap testID="resend-otp" onPress={() => void sendOtp()} style={{ minHeight: 44, justifyContent: 'center' }}>
                  <Txt variant="bodyStrong" tone="accent">
                    Resend code
                  </Txt>
                </Tap>
              )}
            </View>
          </View>
        )}
      </ScrollView>
    </KeyboardAvoidingView>
  );
}

const styles = StyleSheet.create({
  body: { paddingHorizontal: space.lg, gap: space.xl },
  top: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center' },
  mark: { width: 48, height: 48, borderRadius: radius.md, alignItems: 'center', justifyContent: 'center' },
  close: { width: 44, height: 44, borderRadius: 22, borderWidth: 1, alignItems: 'center', justifyContent: 'center' },
  boxes: { flexDirection: 'row', gap: space.xs, justifyContent: 'space-between' },
  box: { flex: 1, height: 56, borderRadius: radius.md, borderWidth: 1.5, alignItems: 'center', justifyContent: 'center' },
  hiddenInput: { position: 'absolute', width: '100%', height: '100%', opacity: 0.01, color: 'transparent' },
  trust: { flexDirection: 'row', alignItems: 'center', gap: 6, justifyContent: 'center' },
  devPill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    alignSelf: 'center',
    paddingHorizontal: space.sm,
    minHeight: 36,
    borderRadius: radius.pill,
    borderWidth: 1,
  },
  resend: { alignItems: 'center' },
});
