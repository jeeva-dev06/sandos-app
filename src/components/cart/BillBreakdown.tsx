import { StyleSheet, View } from 'react-native';
import type { BillRow } from '@/domain/quote';
import { formatINR } from '@/lib/format';
import { useColors } from '@/theme/ThemeProvider';
import { space } from '@/theme/tokens';
import { Card, Divider, Txt } from '@/components/ui';

export function BillBreakdown({ rows, title = 'Bill details', stale }: { rows: BillRow[]; title?: string; stale?: boolean }) {
  const c = useColors();
  return (
    <Card testID="bill-breakdown" style={{ gap: space.xs, opacity: stale ? 0.6 : 1 }}>
      <Txt variant="subheading" style={{ marginBottom: 4 }}>
        {title}
      </Txt>
      {rows.map((r) => {
        if (r.kind === 'total') {
          return (
            <View key={r.key} style={{ gap: space.xs, marginTop: 4 }}>
              <Divider dashed />
              <View style={styles.row}>
                <Txt variant="heading">{r.label}</Txt>
                <Txt variant="heading" tabular testID="bill-grand-total">
                  {formatINR(r.amount)}
                </Txt>
              </View>
            </View>
          );
        }
        return (
          <View key={r.key} style={styles.row} testID={`bill-${r.key}`}>
            <Txt variant="body" tone={r.kind === 'tax' ? 'muted' : 'ink'}>
              {r.label}
            </Txt>
            <View style={styles.amount}>
              {r.strikeAmount ? (
                <Txt variant="body" tone="subtle" strike tabular>
                  {formatINR(r.strikeAmount)}
                </Txt>
              ) : null}
              <Txt
                variant={r.kind === 'free' || r.kind === 'discount' ? 'bodyStrong' : 'body'}
                color={r.kind === 'discount' || r.kind === 'free' ? c.veg : r.kind === 'tax' ? c.inkMuted : c.ink}
                tabular
              >
                {r.kind === 'free' ? 'FREE' : r.kind === 'discount' ? `−${formatINR(r.amount)}` : formatINR(r.amount)}
              </Txt>
            </View>
          </View>
        );
      })}
    </Card>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', minHeight: 24 },
  amount: { flexDirection: 'row', gap: space.xs, alignItems: 'center' },
});
