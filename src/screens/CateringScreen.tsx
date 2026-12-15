import { useMemo, useState } from 'react';
import { KeyboardAvoidingView, Platform, ScrollView, StyleSheet, View } from 'react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { PartyPopper } from 'lucide-react-native';
import { ApiError } from '@/api/client';
import {
  CATERING_MAX_HEADCOUNT,
  CATERING_MIN_HEADCOUNT,
  CATERING_SLOTS,
  fetchCateringRequests,
  quoteCatering,
  requestCatering,
  type CateringQuote,
  type CateringSlot,
} from '@/api/v33';
import { Button, Card, Chip, ScreenHeader, Stepper, TextField, Txt } from '@/components/ui';
import { SignInPrompt } from '@/components/SignInPrompt';
import { useIsAuthed } from '@/hooks/useAccount';
import { useMenu } from '@/hooks/useCatalog';
import { useLocalised, useT } from '@/i18n';
import { formatINR } from '@/lib/format';
import { haptics } from '@/lib/haptics';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { space } from '@/theme/tokens';

/** YYYY-MM-DD, `days` from today in IST. */
export function cateringDateIn(days: number, now: Date = new Date()): string {
  return new Date(now.getTime() + 5.5 * 3_600_000 + days * 86_400_000).toISOString().slice(0, 10);
}

export const isCateringDate = (v: string): boolean => /^\d{4}-\d{2}-\d{2}$/.test(v) && !Number.isNaN(Date.parse(v));

/** sandos-backend CateringRequestIn: the event date runs from tomorrow up to 90 days ahead (IST); else a 422. */
export function cateringDateOk(v: string, now: Date = new Date()): boolean {
  return isCateringDate(v) && v >= cateringDateIn(1, now) && v <= cateringDateIn(90, now);
}

/** Up to 20 dishes per request (CateringQuoteIn.items max_length). */
export const CATERING_MAX_DISHES = 20;

/** The first thing wrong with a catering request, as a string key, or null when it can be sent. */
export function cateringProblem(people: number, dishCount: number): 'catering.minHeadcount' | 'catering.maxHeadcount' | 'catering.pickDish' | 'catering.maxDishes' | null {
  if (!Number.isInteger(people) || people < CATERING_MIN_HEADCOUNT) return 'catering.minHeadcount';
  if (people > CATERING_MAX_HEADCOUNT) return 'catering.maxHeadcount';
  if (dishCount === 0) return 'catering.pickDish';
  if (dishCount > CATERING_MAX_DISHES) return 'catering.maxDishes';
  return null;
}

/** Bulk catering for 10+ people: live quote (10% off 10–24, 15% from 25, GST invoice), then a request. */
export function CateringScreen() {
  const c = useColors();
  const t = useT();
  const L = useLocalised();
  const insets = useSafeAreaInsets();
  const qc = useQueryClient();
  const authed = useIsAuthed();
  const menu = useMenu();

  const [headcount, setHeadcount] = useState('25');
  const [qty, setQty] = useState<Record<number, number>>({});
  const [date, setDate] = useState(cateringDateIn(3));
  const [slot, setSlot] = useState<CateringSlot>('LUNCH');
  const [company, setCompany] = useState('');
  const [gstin, setGstin] = useState('');
  const [note, setNote] = useState('');
  const [quote, setQuote] = useState<CateringQuote | null>(null);

  const mine = useQuery({ queryKey: ['catering'], queryFn: fetchCateringRequests, enabled: authed });
  const dishes = useMemo(() => menu.items.filter((i) => i.isAvailable).slice(0, 40), [menu.items]);
  const people = Number(headcount);
  const lines = Object.entries(qty)
    .filter(([, n]) => n > 0)
    .map(([id, n]) => ({ menu_item_id: Number(id), quantity: n }));
  const problemKey = cateringProblem(people, lines.length);
  const problem = problemKey ? t(problemKey) : null;
  const dateOk = cateringDateOk(date);
  const storeCode = menu.store?.code ?? '';

  const getQuote = useMutation({
    mutationFn: () => quoteCatering({ store_code: storeCode, headcount: people, items: lines }),
    onSuccess: (q) => setQuote(q),
    onError: (e) => toast(e instanceof ApiError ? e.detail : 'Could not price this request', 'error'),
  });

  const submit = useMutation({
    mutationFn: () =>
      requestCatering({
        store_code: storeCode,
        headcount: people,
        items: lines,
        event_date: date,
        event_slot: slot,
        company_name: company.trim(),
        gstin: gstin.trim() || null,
        note: note.trim(),
      }),
    onSuccess: (r) => {
      haptics.success();
      toast(t('catering.submitted', { id: r.id, status: t(`catering.status.${r.status}`) }), 'success');
      setQty({});
      setQuote(null);
      void qc.invalidateQueries({ queryKey: ['catering'] });
    },
    onError: (e) => {
      haptics.error();
      toast(e instanceof ApiError ? e.detail : 'Could not send the request', 'error');
    },
  });

  if (!authed) {
    return (
      <View style={{ flex: 1, backgroundColor: c.canvas }}>
        <ScreenHeader title={t('catering.title')} />
        <SignInPrompt icon={<PartyPopper size={28} color={c.accent} />} title={t('catering.title')} body={t('catering.sub')} reason="profile" />
      </View>
    );
  }

  const setDish = (id: number, n: number) => {
    setQuote(null);
    setQty((q) => ({ ...q, [id]: Math.max(0, Math.min(500, n)) }));
  };

  return (
    <KeyboardAvoidingView behavior={Platform.OS === 'ios' ? 'padding' : undefined} style={{ flex: 1, backgroundColor: c.canvas }}>
      <View style={{ flex: 1 }} testID="catering-screen">
        <ScreenHeader title={t('catering.title')} subtitle={t('catering.sub')} />
        <ScrollView contentContainerStyle={[styles.body, { paddingBottom: insets.bottom + space.xxl }]} keyboardShouldPersistTaps="handled">
          <TextField
            testID="catering-headcount"
            label={t('catering.headcount')}
            keyboardType="number-pad"
            value={headcount}
            onChangeText={(v) => {
              setQuote(null);
              setHeadcount(v.replace(/\D/g, '').slice(0, 4));
            }}
          />
          <Card style={{ gap: space.sm }}>
            <Txt variant="subheading">{t('catering.items')}</Txt>
            {dishes.map((d) => (
              <View key={d.id} style={styles.dish}>
                <View style={{ flex: 1 }}>
                  <Txt variant="bodyStrong" numberOfLines={1}>
                    {L.name(d)}
                  </Txt>
                  <Txt variant="caption" tone="muted" tabular>
                    {formatINR(d.price)}
                  </Txt>
                </View>
                <Stepper
                  name={`catering-${d.id}`}
                  quantity={qty[d.id] ?? 0}
                  canIncrement={(qty[d.id] ?? 0) < 500}
                  onAdd={() => setDish(d.id, Math.max(CATERING_MIN_HEADCOUNT, people || 0))}
                  onIncrement={() => setDish(d.id, (qty[d.id] ?? 0) + 5)}
                  onDecrement={() => setDish(d.id, (qty[d.id] ?? 0) - 5)}
                />
              </View>
            ))}
          </Card>

          {problem ? (
            <Txt variant="caption" tone="amber" testID="catering-problem">
              {problem}
            </Txt>
          ) : null}
          <Button testID="catering-quote" label={t('catering.getQuote')} variant="secondary" disabled={!!problem} loading={getQuote.isPending} onPress={() => getQuote.mutate()} />

          {quote ? (
            <Card testID="catering-quote-card" style={{ gap: space.xs }}>
              <Txt variant="bodyStrong" tone="veg">
                {t('catering.discount', { percent: quote.discount_percent, amount: formatINR(quote.discount_amount) })}
              </Txt>
              <Row label={t('catering.subtotal')} value={formatINR(quote.subtotal)} />
              <Row label={t('catering.gst')} value={formatINR(quote.gst_amount)} />
              <Row label={t('catering.total')} value={formatINR(quote.estimated_total)} strong />
            </Card>
          ) : null}

          <TextField testID="catering-date" label={t('catering.eventDate')} value={date} onChangeText={setDate} placeholder="YYYY-MM-DD" autoCapitalize="none" />
          {!dateOk ? (
            <Txt variant="caption" tone="amber" testID="catering-date-problem">
              {t('catering.dateRange')}
            </Txt>
          ) : null}
          <View style={styles.chips}>
            {CATERING_SLOTS.map((s) => (
              <Chip key={s} testID={`catering-slot-${s}`} label={t(`catering.slot.${s}`)} selected={slot === s} onPress={() => setSlot(s)} />
            ))}
          </View>
          <TextField testID="catering-company" label={t('catering.company')} value={company} onChangeText={(v) => setCompany(v.slice(0, 160))} />
          <TextField testID="catering-gstin" label={t('catering.gstin')} value={gstin} onChangeText={(v) => setGstin(v.toUpperCase().slice(0, 15))} autoCapitalize="characters" />
          <TextField testID="catering-note" label={t('catering.note')} value={note} onChangeText={(v) => setNote(v.slice(0, 300))} multiline />
          <Button
            testID="catering-submit"
            label={t('catering.submit')}
            disabled={!!problem || !dateOk}
            loading={submit.isPending}
            onPress={() => submit.mutate()}
          />

          {mine.data?.length ? (
            <Card style={{ gap: space.xs }} testID="catering-mine">
              <Txt variant="subheading">{t('catering.myRequests')}</Txt>
              {mine.data.map((r) => (
                <View key={r.id} style={styles.dish}>
                  <PartyPopper size={16} color={c.accent} />
                  <Txt variant="body" style={{ flex: 1 }}>
                    #{r.id} · {r.event_date} · {r.headcount}
                  </Txt>
                  <Txt variant="caption" tone="accent">
                    {t(`catering.status.${r.status}`)}
                  </Txt>
                </View>
              ))}
            </Card>
          ) : null}
        </ScrollView>
      </View>
    </KeyboardAvoidingView>
  );
}

function Row({ label, value, strong }: { label: string; value: string; strong?: boolean }) {
  return (
    <View style={{ flexDirection: 'row', justifyContent: 'space-between' }}>
      <Txt variant={strong ? 'bodyStrong' : 'body'} tone={strong ? undefined : 'muted'}>
        {label}
      </Txt>
      <Txt variant={strong ? 'bodyStrong' : 'body'} tabular>
        {value}
      </Txt>
    </View>
  );
}

const styles = StyleSheet.create({
  body: { padding: space.md, gap: space.md },
  dish: { flexDirection: 'row', alignItems: 'center', gap: space.sm, minHeight: 48 },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: space.xs },
});
