import { useEffect, useRef, useState } from 'react';
import { ScrollView, StyleSheet, Switch, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import Constants from 'expo-constants';
import { router } from 'expo-router';
import { useQueryClient } from '@tanstack/react-query';
import {
  ChevronRight,
  Gift,
  Languages,
  Leaf,
  LogOut,
  MapPin,
  Moon,
  Pencil,
  ReceiptText,
  Scale,
  Server,
  PartyPopper,
  ShieldCheck,
  Ticket,
  UserRound,
  Wallet,
} from 'lucide-react-native';
import { ApiError } from '@/api/client';
import { DEFAULT_SERVER_URL, useServerConfig, validateServerUrl } from '@/config/serverUrl';
import { currentMapsLabel } from '@/config/mapsEngine';
import { useIsAuthed, useUpdateMe } from '@/hooks/useAccount';
import { useTabScreenBottomPadding } from '@/hooks/useBottomInset';
import { haptics } from '@/lib/haptics';
import { formatINR, formatPhone } from '@/lib/format';
import { useT } from '@/i18n';
import { useRiderPreview } from '@/store/live';
import { useWalletBalance } from '@/hooks/useFlagship';
import { LanguagePill } from '@/components/home/LanguagePill';
import { usePrefs } from '@/store/prefs';
import { useSession } from '@/store/session';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Button, Card, Divider, Sheet, Tap, TextField, Txt } from '@/components/ui';

export const DEV_UNLOCK_TAPS = 5;
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/;

function Row({
  icon,
  label,
  value,
  onPress,
  right,
  testID,
}: {
  icon: React.ReactNode;
  label: string;
  value?: string;
  onPress?: () => void;
  right?: React.ReactNode;
  testID?: string;
}) {
  const c = useColors();
  const body = (
    <>
      <View style={[styles.rowIcon, { backgroundColor: c.cardSunken }]}>{icon}</View>
      <View style={{ flex: 1 }}>
        <Txt variant="bodyStrong">{label}</Txt>
        {value ? (
          <Txt variant="caption" tone="muted" numberOfLines={1}>
            {value}
          </Txt>
        ) : null}
      </View>
      {right ?? (onPress ? <ChevronRight size={18} color={c.inkSubtle} /> : null)}
    </>
  );
  return onPress ? (
    <Tap testID={testID} onPress={onPress} scaleTo={0.99} style={styles.row}>
      {body}
    </Tap>
  ) : (
    <View testID={testID} style={styles.row}>
      {body}
    </View>
  );
}

export function ServerUrlPanel() {
  const c = useColors();
  const qc = useQueryClient();
  const { baseUrl, setBaseUrl, resetToDefault } = useServerConfig();
  const [draft, setDraft] = useState(baseUrl);
  const [error, setError] = useState<string | null>(null);
  useEffect(() => setDraft(baseUrl), [baseUrl]);
  const t = useT();
  const simulateRider = useRiderPreview((s) => s.simulate);
  const setSimulateRider = useRiderPreview((s) => s.setSimulate);

  const save = async () => {
    const v = validateServerUrl(draft);
    if (!v.ok) {
      setError(v.error);
      haptics.error();
      return;
    }
    setError(null);
    const res = await setBaseUrl(v.url);
    qc.clear();
    haptics.success();
    toast(res.ok && res.hostChanged ? t('server.changed') : t('server.saved'), 'success');
  };

  return (
    <Card testID="server-url-panel" style={{ gap: space.sm }}>
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: space.xs }}>
        <Server size={16} color={c.accent} />
        <Txt variant="subheading">{t('server.title')}</Txt>
      </View>
      <TextField
        testID="server-url-input"
        value={draft}
        onChangeText={(t) => {
          setDraft(t);
          setError(null);
        }}
        autoCapitalize="none"
        autoCorrect={false}
        keyboardType="url"
        placeholder={DEFAULT_SERVER_URL}
        error={error}
        hint={t('server.hint')}
      />
      <View style={{ flexDirection: 'row', gap: space.sm }}>
        <Button label={t('common.reset')} variant="ghost" size="md" style={{ flex: 1 }} onPress={() => void resetToDefault().then(() => qc.clear())} />
        <Button testID="server-url-save" label={t('common.save')} size="md" style={{ flex: 1 }} onPress={() => void save()} />
      </View>
      <Txt variant="caption" tone="muted" numberOfLines={1} testID="maps-engine-line">
        {currentMapsLabel()}
      </Txt>
      {/* v3.4.0: try the live tracker without the Rider app. Off (default) = only real rider GPS moves it. */}
      <View style={{ flexDirection: 'row', alignItems: 'center', gap: space.sm }}>
        <View style={{ flex: 1, gap: 2 }}>
          <Txt variant="bodyStrong">{t('server.simulateRider')}</Txt>
          <Txt variant="caption" tone="muted">
            {t('server.simulateRiderHint')}
          </Txt>
        </View>
        <Switch
          testID="simulate-rider-toggle"
          value={simulateRider}
          onValueChange={setSimulateRider}
          trackColor={{ true: c.accent, false: c.hairline }}
          thumbColor={c.card}
        />
      </View>
    </Card>
  );
}

export function ProfileScreen() {
  const c = useColors();
  const insets = useSafeAreaInsets();
  const bottomPad = useTabScreenBottomPadding();
  const authed = useIsAuthed();
  const customer = useSession((s) => s.customer);
  const signOut = useSession((s) => s.signOut);
  const { theme, setTheme, locale } = usePrefs();
  const t = useT();
  const walletBalance = useWalletBalance();
  const update = useUpdateMe();
  const [editOpen, setEditOpen] = useState(false);
  const [name, setName] = useState('');
  const [email, setEmail] = useState('');
  const [emailError, setEmailError] = useState<string | null>(null);
  const [devUnlocked, setDevUnlocked] = useState(false);
  const taps = useRef(0);
  const tapTimer = useRef<ReturnType<typeof setTimeout> | null>(null);
  const version = Constants.expoConfig?.version ?? '1.0.0';

  useEffect(() => () => {
    if (tapTimer.current) clearTimeout(tapTimer.current);
  }, []);

  const onVersionTap = () => {
    taps.current += 1;
    if (tapTimer.current) clearTimeout(tapTimer.current);
    tapTimer.current = setTimeout(() => {
      taps.current = 0;
    }, 1500);
    if (taps.current >= DEV_UNLOCK_TAPS) {
      taps.current = 0;
      setDevUnlocked((v) => !v);
      haptics.success();
    }
  };

  const initials = (customer?.name ?? '').split(' ').map((p) => p[0]).join('').slice(0, 2).toUpperCase();

  return (
    <View style={{ flex: 1, backgroundColor: c.canvas, paddingTop: insets.top }} testID="profile-screen">
      <ScrollView contentContainerStyle={{ padding: space.md, gap: space.md, paddingBottom: bottomPad }}>
        <Txt variant="display">{t('profile.title')}</Txt>

        {authed ? (
          <>
            <Card style={styles.identity}>
              <View style={[styles.avatar, { backgroundColor: c.accentTint }]}>
                {initials ? (
                  <Txt variant="title" tone="accent">
                    {initials}
                  </Txt>
                ) : (
                  <UserRound size={26} color={c.accent} />
                )}
              </View>
              <View style={{ flex: 1 }}>
                <Txt variant="heading">{customer?.name || t('profile.regular')}</Txt>
                <Txt variant="caption" tone="muted" tabular>
                  {customer ? formatPhone(customer.phone) : ''}
                </Txt>
                {customer?.email ? (
                  <Txt variant="caption" tone="muted">
                    {customer.email}
                  </Txt>
                ) : null}
              </View>
              <Tap
                testID="edit-profile"
                accessibilityLabel={t('profile.edit')}
                onPress={() => {
                  setName(customer?.name ?? '');
                  setEmail(customer?.email ?? '');
                  setEmailError(null);
                  setEditOpen(true);
                }}
                style={[styles.edit, { borderColor: c.hairline }]}
              >
                <Pencil size={16} color={c.ink} />
              </Tap>
            </Card>

            <Tap
              testID="loyalty-card"
              onPress={() => router.push('/rewards')}
              scaleTo={0.99}
              accessibilityRole="button"
              accessibilityLabel={t('profile.loyaltyA11y', { n: customer?.loyaltyPoints ?? 0 })}
              style={[styles.loyalty, { backgroundColor: c.ink }]}
            >
              <View style={{ flexDirection: 'row', alignItems: 'center', gap: space.xs }}>
                <Gift size={18} color={c.amber} />
                <Txt variant="micro" color={c.amber}>
                  {t('profile.rewardsCaps')}
                </Txt>
              </View>
              <Txt variant="display" color={c.inverseInk} tabular>
                {customer?.loyaltyPoints ?? 0}
                <Txt variant="body" color={c.inverseInk}>
                  {t('profile.points')}
                </Txt>
              </Txt>
              <View style={{ flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between', gap: space.xs }}>
                <Txt variant="caption" color={c.inverseInk} style={{ opacity: 0.75, flex: 1 }} tabular>
                  {t('profile.ordersLine', { n: customer?.totalOrders ?? 0 })}
                </Txt>
                <View style={{ flexDirection: 'row', alignItems: 'center', gap: 2 }}>
                  <Txt variant="label" color={c.amber} style={{ fontSize: 13 }}>
                    {t('profile.activity')}
                  </Txt>
                  <ChevronRight size={16} color={c.amber} />
                </View>
              </View>
            </Tap>
          </>
        ) : (
          <Card style={{ gap: space.sm }}>
            <Txt variant="heading">{t('profile.signInTitle')}</Txt>
            <Txt variant="body" tone="muted">
              {t('profile.signInBody')}
            </Txt>
            <Button testID="profile-signin" label={t('signin.cta')} onPress={() => router.push({ pathname: '/auth', params: { reason: 'profile' } })} />
          </Card>
        )}

        <Card padded={false}>
          {authed ? (
            <>
              <Row icon={<ReceiptText size={18} color={c.ink} />} label={t('profile.myOrders')} onPress={() => router.navigate('/orders')} />
              <Divider style={{ marginLeft: 64 }} />
              <Row icon={<MapPin size={18} color={c.ink} />} label={t('profile.addresses')} value={t('profile.addressesValue')} onPress={() => router.push('/addresses')} testID="row-addresses" />
              <Divider style={{ marginLeft: 64 }} />
              <Row icon={<Gift size={18} color={c.ink} />} label={t('profile.rewardsRow')} value={t('profile.rewardsValue')} onPress={() => router.push('/rewards')} testID="row-rewards" />
              <Divider style={{ marginLeft: 64 }} />
              <Row icon={<PartyPopper size={18} color={c.ink} />} label={t('catering.title')} value={t('profile.cateringValue')} onPress={() => router.push('/catering')} testID="row-catering" />
              <Divider style={{ marginLeft: 64 }} />
              <Row
                icon={<Wallet size={18} color={c.ink} />}
                label={t('profile.wallet')}
                value={typeof walletBalance === 'number' ? formatINR(walletBalance) : t('profile.walletValue')}
                onPress={() => router.push('/wallet')}
                testID="row-wallet"
              />
              <Divider style={{ marginLeft: 64 }} />
              <Row icon={<Ticket size={18} color={c.ink} />} label={t('profile.pass')} value={t('profile.passValue')} onPress={() => router.push('/pass')} testID="row-pass" />
              <Divider style={{ marginLeft: 64 }} />
              <Row icon={<Leaf size={18} color={c.ink} />} label={t('profile.passport')} value={t('profile.passportValue')} onPress={() => router.push('/passport')} testID="row-passport" />
              <Divider style={{ marginLeft: 64 }} />
            </>
          ) : null}
          <Row
            icon={<Moon size={18} color={c.ink} />}
            label={t('profile.darkMode')}
            value={theme === 'dark' ? t('profile.themeDark') : t('profile.themeLight')}
            right={
              <Switch
                testID="theme-toggle"
                value={theme === 'dark'}
                onValueChange={(v) => {
                  haptics.select();
                  setTheme(v ? 'dark' : 'light');
                }}
                trackColor={{ true: c.accent, false: c.hairline }}
                thumbColor={c.card}
              />
            }
          />
          <Divider style={{ marginLeft: 64 }} />
          <Row icon={<Languages size={18} color={c.ink} />} label={t('profile.language')} value={locale === 'ta' ? 'தமிழ்' : 'English'} right={<LanguagePill />} />
          <Divider style={{ marginLeft: 64 }} />
          <Row icon={<ShieldCheck size={18} color={c.ink} />} label={t('profile.direct')} value={t('profile.directValue')} />
          <Divider style={{ marginLeft: 64 }} />
          <Row icon={<Scale size={18} color={c.ink} />} label={t('profile.legal')} value={t('profile.legalValue')} onPress={() => router.push('/legal')} testID="row-legal" />
        </Card>

        {authed ? (
          <Card padded={false}>
            <Row icon={<LogOut size={18} color={c.danger} />} label={t('profile.delete')} value={t('profile.danger')} onPress={() => router.push('/delete-account')} testID="row-delete-account" />
          </Card>
        ) : null}

        {authed ? (
          <Button
            testID="logout"
            label={t('profile.logout')}
            variant="danger"
            size="md"
            icon={<LogOut size={16} color={c.danger} />}
            onPress={() =>
              void signOut().then(() => {
                haptics.success();
                toast(t('profile.signedOut'));
              })
            }
          />
        ) : null}

        {devUnlocked ? <ServerUrlPanel /> : null}

        <Tap testID="app-version" haptic={false} scaleTo={1} onPress={onVersionTap} style={styles.version} accessibilityLabel={t('profile.versionA11y', { v: version })}>
          <Txt variant="caption" tone="subtle" tabular>
            Sandos v{version}
          </Txt>
        </Tap>
      </ScrollView>

      <Sheet
        visible={editOpen}
        onClose={() => setEditOpen(false)}
        title={t('profile.edit')}
        footer={
          <Button
            testID="save-profile"
            label={t('common.save')}
            loading={update.isPending}
            loadingLabel={t('common.saving')}
            onPress={() => {
              if (email && !EMAIL.test(email.trim())) {
                setEmailError(t('profile.badEmail'));
                return;
              }
              update.mutate(
                { name: name.trim(), ...(email.trim() ? { email: email.trim() } : {}) },
                {
                  onSuccess: () => {
                    haptics.success();
                    setEditOpen(false);
                    toast(t('profile.updated'), 'success');
                  },
                  onError: (e) => toast(e instanceof ApiError ? e.detail : t('profile.saveFailed'), 'error'),
                },
              );
            }}
          />
        }
      >
        <TextField label={t('profile.name')} value={name} onChangeText={setName} autoComplete="name" maxLength={60} />
        <TextField
          label={t('profile.email')}
          value={email}
          onChangeText={(t) => {
            setEmail(t);
            setEmailError(null);
          }}
          autoCapitalize="none"
          keyboardType="email-address"
          autoComplete="email"
          error={emailError}
        />
      </Sheet>
    </View>
  );
}

const styles = StyleSheet.create({
  identity: { flexDirection: 'row', alignItems: 'center', gap: space.md },
  avatar: { width: 56, height: 56, borderRadius: 28, alignItems: 'center', justifyContent: 'center' },
  edit: { width: 44, height: 44, borderRadius: 22, borderWidth: 1, alignItems: 'center', justifyContent: 'center' },
  loyalty: { borderRadius: radius.xl, padding: space.lg, gap: space.xs },
  row: { flexDirection: 'row', alignItems: 'center', gap: space.sm, paddingHorizontal: space.md, minHeight: 64 },
  rowIcon: { width: 36, height: 36, borderRadius: 18, alignItems: 'center', justifyContent: 'center' },
  version: { alignSelf: 'center', minHeight: 48, justifyContent: 'center', paddingHorizontal: space.lg },
});
