import { RefreshControl, ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { router } from 'expo-router';
import { Wallet } from 'lucide-react-native';
import { WALLET_LABEL, rupeeTone, signedRupees, sortWallet } from '@/domain/wallet';
import { formatIstStamp } from '@/domain/time';
import { useIsAuthed } from '@/hooks/useAccount';
import { useWallet } from '@/hooks/useFlagship';
import { formatINR } from '@/lib/format';
import { useSession } from '@/store/session';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { SignInPrompt } from '@/components/SignInPrompt';
import { Card, Divider, EmptyState, ListSkeleton, ScreenHeader, Tap, Txt } from '@/components/ui';

/** Sandos Wallet: balance + signed ledger (refunds, apology credits, payments). */
export function WalletScreen() {
  const c = useColors();
  const insets = useSafeAreaInsets();
  const authed = useIsAuthed();
  const q = useWallet();
  const profileBalance = useSession((s) => s.customer?.walletBalance);
  const balance = q.data?.walletBalance ?? (typeof profileBalance === 'number' ? profileBalance : null);
  const tx = sortWallet(q.data?.transactions ?? []);

  return (
    <View style={{ flex: 1, backgroundColor: c.canvas }} testID="wallet-screen">
      <ScreenHeader title="Sandos Wallet" subtitle="Refunds & credits, spendable at checkout" />
      {!authed ? (
        <SignInPrompt icon={<Wallet size={28} color={c.accent} />} title="Sign in to see your wallet" body="Refunds and apology credits land here instantly." reason="wallet" />
      ) : q.isLoading ? (
        <ListSkeleton rows={4} height={72} />
      ) : (
        <ScrollView
          contentContainerStyle={{ padding: space.md, gap: space.md, paddingBottom: insets.bottom + space.xxl }}
          refreshControl={<RefreshControl refreshing={q.isRefetching} onRefresh={() => void q.refetch()} tintColor={c.accent} />}
        >
          <View style={[styles.hero, { backgroundColor: c.ink }]} testID="wallet-hero">
            <Txt variant="micro" color={c.amber}>
              BALANCE
            </Txt>
            <Txt variant="display" color={c.inverseInk} tabular testID="wallet-balance" style={{ fontSize: 40, lineHeight: 46 }}>
              {balance === null ? '—' : formatINR(balance)}
            </Txt>
            <Txt variant="caption" color={c.inverseInk} style={{ opacity: 0.8 }}>
              {balance === null ? 'The wallet isn’t enabled at this kitchen yet.' : 'Switch on “Use Sandos Wallet” at checkout to spend it.'}
            </Txt>
          </View>

          {q.data === null ? null : tx.length === 0 ? (
            <EmptyState icon={<Wallet size={28} color={c.accent} />} title="No wallet activity yet" body="Support refunds and late-order apology credits will appear here." />
          ) : (
            <Card style={{ gap: space.sm }} testID="wallet-ledger">
              <Txt variant="subheading">Activity</Txt>
              {tx.map((t, i) => (
                <View key={t.id} style={{ gap: space.sm }}>
                  {i > 0 ? <Divider /> : null}
                  <Tap
                    testID={`wallet-tx-${t.id}`}
                    haptic={false}
                    scaleTo={1}
                    disabled={!t.orderId}
                    onPress={() => t.orderId && router.push({ pathname: '/tracker/[id]', params: { id: String(t.orderId) } })}
                    style={styles.row}
                  >
                    <View style={{ flex: 1 }}>
                      <Txt variant="bodyStrong">{WALLET_LABEL[t.type] ?? t.type}</Txt>
                      <Txt variant="caption" tone="muted" numberOfLines={2}>
                        {[t.note, formatIstStamp(t.createdAtIst)].filter(Boolean).join(' · ')}
                      </Txt>
                    </View>
                    <View style={{ alignItems: 'flex-end' }}>
                      <Txt variant="bodyStrong" tone={rupeeTone(t.amountDelta)} tabular>
                        {signedRupees(t.amountDelta)}
                      </Txt>
                      <Txt variant="caption" tone="subtle" tabular>
                        {formatINR(t.balanceAfter)}
                      </Txt>
                    </View>
                  </Tap>
                </View>
              ))}
            </Card>
          )}
        </ScrollView>
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  hero: { borderRadius: radius.xl, padding: space.lg, gap: space.xs },
  row: { flexDirection: 'row', alignItems: 'center', gap: space.sm, minHeight: 48 },
});
