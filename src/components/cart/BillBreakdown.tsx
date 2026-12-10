import { useState } from 'react';
import { StyleSheet, View, TouchableOpacity } from 'react-native';
import { ChevronDown, ChevronUp } from 'lucide-react-native';
import type { BillRow } from '@/domain/quote';
import type { TaxSlab } from '@/api/types';
import { formatINR } from '@/lib/format';
import { useColors } from '@/theme/ThemeProvider';
import { space } from '@/theme/tokens';
import { Card, Divider, Txt } from '@/components/ui';

export function BillBreakdown({
  rows,
  taxBreakdown,
  title = 'Bill details',
  stale,
}: {
  rows: BillRow[];
  taxBreakdown?: TaxSlab[];
  title?: string;
  stale?: boolean;
}) {
  const c = useColors();
  const [showTaxBreakdown, setShowTaxBreakdown] = useState(false);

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

        const isTax = r.kind === 'tax';

        return (
          <View key={r.key} style={{ gap: 2 }}>
            <View style={styles.row} testID={`bill-${r.key}`}>
              <Txt variant="body" tone={isTax ? 'muted' : 'ink'}>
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
                  color={r.kind === 'discount' || r.kind === 'free' ? c.veg : isTax ? c.inkMuted : c.ink}
                  tabular
                >
                  {r.kind === 'free' ? 'FREE' : r.kind === 'discount' ? `−${formatINR(r.amount)}` : formatINR(r.amount)}
                </Txt>
              </View>
            </View>

            {/* If this is a tax row and we have a multi-rate taxBreakdown available, show an inline expander right below it */}
            {isTax && r.key === 'sgst' && taxBreakdown && taxBreakdown.length > 0 ? (
              <View style={{ marginTop: 2, marginBottom: 4 }}>
                <TouchableOpacity
                  activeOpacity={0.7}
                  onPress={() => setShowTaxBreakdown((prev) => !prev)}
                  style={{ flexDirection: 'row', alignItems: 'center', gap: 4, paddingVertical: 2 }}
                >
                  <Txt variant="caption" tone="accent">
                    {showTaxBreakdown ? 'Hide Tax & SAC Breakdown' : 'Tax & SAC Breakdown'}
                  </Txt>
                  {showTaxBreakdown ? <ChevronUp size={14} color={c.accent} /> : <ChevronDown size={14} color={c.accent} />}
                </TouchableOpacity>

                {showTaxBreakdown ? (
                  <View style={{ backgroundColor: c.cardSunken, padding: 8, borderRadius: 8, marginTop: 4, gap: 6 }}>
                    {taxBreakdown.map((slab, i) => (
                      <View key={`${slab.sacCode}-${i}`} style={{ flexDirection: 'row', justifyContent: 'space-between' }}>
                        <Txt variant="caption" tone="muted">
                          SAC {slab.sacCode} ({slab.gstRatePercent}% GST on {formatINR(slab.taxableAmount)})
                        </Txt>
                        <Txt variant="caption" tabular color={c.inkMuted}>
                          {formatINR(slab.cgst + slab.sgst)}
                        </Txt>
                      </View>
                    ))}
                  </View>
                ) : null}
              </View>
            ) : null}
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
