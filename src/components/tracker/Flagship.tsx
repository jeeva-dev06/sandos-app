import { useEffect, useMemo, useState } from 'react';
import { Share, StyleSheet, View } from 'react-native';
import { useMutation, useQueryClient } from '@tanstack/react-query';
import {
  Bike,
  Camera,
  Car,
  CheckCircle2,
  Clock,
  FileDown,
  HeartHandshake,
  LifeBuoy,
  MapPin,
  MessageCircle,
  Plus,
  Send,
  Share2,
  ShieldCheck,
} from 'lucide-react-native';
import { ApiError } from '@/api/client';
import { postOrderAddon, sendArrivalSignal, uploadCustomerPhoto } from '@/api/endpoints';
import { MESSAGE_MAX_LEN, WHOLE_ORDER, type ArrivalSignal, type CustomerOrder, type SupportIssue } from '@/api/types';
import {
  CHAT_PRESETS,
  SUPPORT_ISSUES,
  addonCandidates,
  addonLines,
  chatOpen,
  cleanChat,
  graceLabel,
  graceSecondsLeft,
  shareTrackMessage,
  shareTrackUrl,
  supportTargets,
  ticketLine,
} from '@/domain/orderExtras';
import { formatIstTime } from '@/domain/time';
import { upsertOrderCache } from '@/hooks/useAccount';
import { useMenu } from '@/hooks/useCatalog';
import { ticketsForOrder, useMySupportTickets, useOpenTicket, useOrderMessages, useSendOrderMessage } from '@/hooks/useFlagship';
import { useIstHour } from '@/hooks/useIstHour';
import { useNow } from '@/hooks/useNow';
import { useT, type StringKey } from '@/i18n';
import { haptics } from '@/lib/haptics';
import { formatINR } from '@/lib/format';
import { shareInvoicePdf } from '@/lib/invoice';
import { pickPhoto } from '@/lib/photos';
import { useServerConfig } from '@/config/serverUrl';
import { useRiderFixes } from '@/store/live';
import { toast } from '@/store/toast';
import { useColors } from '@/theme/ThemeProvider';
import { radius, space } from '@/theme/tokens';
import { Button, Card, Chip, DishImage, Sheet, Tap, TextField, Txt } from '@/components/ui';
import { tEn, type Tr } from '@/i18n/translate';

const errText = (e: unknown, fallback: string) => (e instanceof ApiError ? e.detail : fallback);

/** Fallback chat presets and "Whole order" are shown translated; the English text is what the server receives. */
const PRESET_KEYS: Record<string, StringKey> = {
  'Please add extra napkins': 'chat.p.napkins',
  'Running 5 minutes late': 'chat.p.late',
  'Ring the bell, please': 'chat.p.bell',
};
const presetText = (p: string, tr: Tr): string => (PRESET_KEYS[p] ? tr(PRESET_KEYS[p]) : p);
const targetText = (name: string, tr: Tr): string => (name === WHOLE_ORDER ? tr('support.wholeOrder') : name);

/* ── #14 Grace add-on (first 180 s while NEW / PREPARING) ────────────────── */

export function GraceAddon({ order }: { order: CustomerOrder }) {
  const c = useColors();
  const t = useT();
  const qc = useQueryClient();
  const now = useNow(1000, order.status === 'NEW' || order.status === 'PREPARING');
  const left = graceSecondsLeft(order, now);
  const [open, setOpen] = useState(false);
  const [picks, setPicks] = useState<Record<number, number>>({});
  const menu = useMenu();
  const hour = useIstHour();
  const options = useMemo(() => addonCandidates(menu.items, menu.categoriesById, hour), [menu.items, menu.categoriesById, hour]);
  const lines = addonLines(picks);
  const total = lines.reduce((n, l) => n + (menu.itemsById.get(l.menuItemId)?.price ?? 0) * l.quantity, 0);

  const add = useMutation({
    mutationFn: () => postOrderAddon(order.id, lines),
    onSuccess: (res) => {
      haptics.success();
      // The server recomputes the bill (no extra delivery / packaging fee) and answers {order}.
      const added = Math.max(0, Math.round((res.order.grandTotal - order.grandTotal) * 100) / 100);
      upsertOrderCache(qc, res.order);
      setOpen(false);
      setPicks({});
      toast(t('grace.added', { amount: formatINR(added) }), 'success');
    },
    onError: (e) => {
      haptics.error();
      toast(e instanceof ApiError && e.status === 404 ? t('grace.unavailable') : errText(e, t('grace.closed')), 'error');
    },
  });

  useEffect(() => {
    if (left === 0 && open) setOpen(false);
  }, [left, open]);

  if (left <= 0) return null;
  return (
    <>
      <Tap testID="grace-addon" onPress={() => setOpen(true)} style={[styles.pill, { backgroundColor: c.accentTint, borderColor: c.accent }]}>
        <Plus size={16} color={c.accent} />
        <View style={{ flex: 1 }}>
          <Txt variant="bodyStrong" tone="accent" tabular testID="grace-label">
            {t('tracker.forgot', { time: graceLabel(left) })}
          </Txt>
          <Txt variant="caption" tone="muted">
            {t('tracker.forgotHint')}
          </Txt>
        </View>
      </Tap>
      <Sheet
        visible={open}
        onClose={() => setOpen(false)}
        title={t('grace.title')}
        subtitle={t('grace.sub', { time: graceLabel(left) })}
        testID="addon-sheet"
        footer={
          <Button
            testID="addon-confirm"
            label={lines.length ? t('grace.addTotal', { amount: formatINR(total) }) : t('grace.pick')}
            disabled={!lines.length}
            loading={add.isPending}
            onPress={() => add.mutate()}
          />
        }
      >
        {options.map((i) => {
          const q = picks[i.id] ?? 0;
          return (
            <View key={i.id} style={styles.row} testID={`addon-item-${i.id}`}>
              <DishImage uri={i.imageUrl} size={48} radius={radius.md} />
              <View style={{ flex: 1 }}>
                <Txt variant="bodyStrong" numberOfLines={1}>
                  {i.name}
                </Txt>
                <Txt variant="caption" tone="muted" tabular>
                  {formatINR(i.price)}
                </Txt>
              </View>
              {q > 0 ? (
                <Tap testID={`addon-minus-${i.id}`} onPress={() => setPicks((p) => ({ ...p, [i.id]: q - 1 }))} style={styles.square}>
                  <Txt variant="heading" tone="accent">
                    −
                  </Txt>
                </Tap>
              ) : null}
              {q > 0 ? (
                <Txt variant="bodyStrong" tabular testID={`addon-qty-${i.id}`}>
                  {q}
                </Txt>
              ) : null}
              <Tap
                testID={`addon-plus-${i.id}`}
                accessibilityLabel={t('common.addName', { name: i.name })}
                onPress={() => setPicks((p) => ({ ...p, [i.id]: Math.min(10, q + 1) }))}
                style={[styles.square, { borderColor: c.accent, borderWidth: 1, borderRadius: radius.md }]}
              >
                <Plus size={16} color={c.accent} />
              </Tap>
            </View>
          );
        })}
      </Sheet>
    </>
  );
}

/* ── #16 Pickup arrival ──────────────────────────────────────────────────── */

export function ArrivalButtons({ order }: { order: CustomerOrder }) {
  const c = useColors();
  const t = useT();
  const qc = useQueryClient();
  const sent: ArrivalSignal | null = order.pickupArrivalSignal ?? null;
  const signal = useMutation({
    mutationFn: (s: ArrivalSignal) => sendArrivalSignal(order.id, s),
    onSuccess: (res) => {
      haptics.success();
      upsertOrderCache(qc, res.order);
      toast(res.order.pickupArrivalSignal === 'ARRIVED' ? t('arrive.counterKnows') : t('arrive.timed'), 'success');
    },
    onError: (e) => {
      haptics.error();
      toast(e instanceof ApiError && e.status === 404 ? t('arrive.unavailable') : errText(e, t('arrive.unreachable')), 'error');
    },
  });
  return (
    <View style={{ flexDirection: 'row', gap: space.sm }} testID="arrival-buttons">
      <Button
        testID="arrival-five"
        label={sent === 'FIVE_MINS_AWAY' ? t('arrive.kitchenNotified') : t('tracker.fiveAway')}
        variant="secondary"
        size="md"
        style={{ flex: 1 }}
        disabled={sent === 'FIVE_MINS_AWAY' || sent === 'ARRIVED'}
        loading={signal.isPending && signal.variables === 'FIVE_MINS_AWAY'}
        icon={<Car size={16} color={c.accent} />}
        onPress={() => signal.mutate('FIVE_MINS_AWAY')}
      />
      <Button
        testID="arrival-here"
        label={sent === 'ARRIVED' ? t('arrive.counterNotified') : t('tracker.here')}
        size="md"
        style={{ flex: 1 }}
        disabled={sent === 'ARRIVED'}
        loading={signal.isPending && signal.variables === 'ARRIVED'}
        icon={<MapPin size={16} color={c.onAccent} />}
        onPress={() => signal.mutate('ARRIVED')}
      />
    </View>
  );
}

/* ── #15 Share link, seal, rider telemetry, doorstep photo, apology ──────── */

export function ShareTracking({ order }: { order: CustomerOrder }) {
  const c = useColors();
  const t = useT();
  const base = useServerConfig((s) => s.baseUrl);
  const url = shareTrackUrl(base, order.shareTrackToken);
  if (!url) return null;
  return (
    <Button
      testID="share-tracking"
      label={t('tracker.share')}
      variant="ghost"
      size="md"
      icon={<Share2 size={16} color={c.accent} />}
      onPress={() => {
        haptics.tap();
        void Share.share({ message: shareTrackMessage(order, url), url }).catch(() => undefined);
      }}
    />
  );
}

export function SealBadge() {
  const c = useColors();
  const t = useT();
  return (
    <View testID="seal-badge" style={[styles.badge, { backgroundColor: c.vegTint, borderColor: c.veg }]}>
      <ShieldCheck size={16} color={c.veg} />
      <Txt variant="caption" color={c.veg} style={{ flex: 1, fontWeight: '700' }}>
        {t('tracker.sealed')}
      </Txt>
    </View>
  );
}

export function riderLine(distanceKm: number | null | undefined, etaMins: number | null | undefined, tr: Tr = tEn): string {
  const hasKm = typeof distanceKm === 'number' && Number.isFinite(distanceKm);
  const eta = typeof etaMins === 'number' && Number.isFinite(etaMins) ? tr('rider.eta', { n: Math.max(1, Math.round(etaMins)) }) : null;
  if (hasKm) return [tr('rider.kmAway', { km: distanceKm.toFixed(1) }), eta].filter(Boolean).join(' · ');
  return eta ? tr('rider.etaAway', { eta }) : tr('step.hint.riderOnWay');
}

/**
 * Live rider fix: the newest `RIDER_LOCATION` frame, else the order's own
 * `riderLocation`. The server sends no distance; the ETA is the order's `etaMins`.
 */
export function RiderTelemetry({ order }: { order: Pick<CustomerOrder, 'id' | 'riderLocation' | 'etaMins'> }) {
  const c = useColors();
  const t = useT();
  const live = useRiderFixes((s) => s.byOrder[order.id]);
  const stamp = live?.at ?? order.riderLocation?.updatedAtIst ?? null;
  if (!live && !order.riderLocation) return null;
  const parsed = stamp ? new Date(stamp) : null;
  const at = parsed && Number.isFinite(parsed.getTime()) ? parsed : null;
  return (
    <Card testID="rider-telemetry" style={styles.rowCard}>
      <Bike size={20} color={c.accent} />
      <View style={{ flex: 1 }}>
        <Txt variant="bodyStrong" tabular>
          {riderLine(null, order.etaMins, t)}
        </Txt>
        <Txt variant="caption" tone="muted">
          {at ? t('rider.liveAt', { time: formatIstTime(at) }) : t('rider.live')}
        </Txt>
      </View>
    </Card>
  );
}

export function DoorstepPhoto({ url }: { url: string }) {
  const t = useT();
  return (
    <Card testID="doorstep-photo" style={{ gap: space.xs }}>
      <Txt variant="subheading">{t('trk.doorstep')}</Txt>
      <DishImage uri={url} size={280} radius={radius.md} style={{ width: '100%' }} />
    </Card>
  );
}

/** The delay monitor's apology; `amount` is its APOLOGY_CREDIT wallet row (0 = apology without credit). */
export function DelayApology({ amount }: { amount: number }) {
  const c = useColors();
  const t = useT();
  return (
    <View testID="delay-apology" style={[styles.badge, { backgroundColor: c.amberTint, borderColor: c.amber }]}>
      <HeartHandshake size={16} color={c.amber} />
      <Txt variant="caption" color={c.ink} style={{ flex: 1 }}>
        {amount > 0 ? t('tracker.apology', { amount: formatINR(amount) }) : t('trk.apologyNoCredit')}
      </Txt>
    </View>
  );
}

/* ── #20 GST PDF ─────────────────────────────────────────────────────────── */

/** GST tax invoice PDF, plus the amount-free gift receipt (`?gift_receipt=true`) for gift orders. */
export function GstPdfButton({ order }: { order: Pick<CustomerOrder, 'id' | 'invoiceNumber' | 'isGift'> }) {
  const c = useColors();
  const t = useT();
  const [busy, setBusy] = useState<'invoice' | 'gift' | null>(null);
  const download = async (giftReceipt: boolean) => {
    setBusy(giftReceipt ? 'gift' : 'invoice');
    const res = await shareInvoicePdf(order.id, order.invoiceNumber, { giftReceipt });
    setBusy(null);
    if (!res.ok) toast(res.message, 'error');
  };
  return (
    <>
      <Button
        testID="gst-pdf"
        label={t('tracker.gstPdf')}
        variant="ghost"
        size="md"
        loading={busy === 'invoice'}
        loadingLabel={t('pdf.preparing')}
        icon={<FileDown size={16} color={c.accent} />}
        onPress={() => void download(false)}
      />
      {order.isGift ? (
        <Button
          testID="gift-receipt-pdf"
          label={t('trk.giftReceipt')}
          variant="ghost"
          size="md"
          loading={busy === 'gift'}
          loadingLabel={t('pdf.preparing')}
          icon={<FileDown size={16} color={c.accent} />}
          onPress={() => void download(true)}
        />
      ) : null}
    </>
  );
}

/* ── #17 Quick chat ──────────────────────────────────────────────────────── */

export function QuickChat({ order }: { order: CustomerOrder }) {
  const c = useColors();
  const t = useT();
  const [open, setOpen] = useState(false);
  const [draft, setDraft] = useState('');
  const active = chatOpen(order);
  const chat = useOrderMessages(order.id, open && active);
  const send = useSendOrderMessage(order.id);
  if (!active) return null;
  const messages = chat.data?.messages ?? [];
  const presets = chat.data?.presets?.length ? chat.data.presets.slice(0, 6) : [...CHAT_PRESETS];
  const submit = (text: string) => {
    const clean = cleanChat(text, MESSAGE_MAX_LEN);
    if (!clean || send.isPending) return;
    send.mutate(clean, {
      onSuccess: () => {
        haptics.success();
        setDraft('');
      },
      onError: (e) => {
        haptics.error();
        toast(e instanceof ApiError && e.status === 404 ? t('chat.unavailable') : errText(e, t('chat.notSent')), 'error');
      },
    });
  };
  return (
    <>
      <Button
        testID="chat-open"
        label={t('tracker.chat')}
        variant="secondary"
        size="md"
        icon={<MessageCircle size={16} color={c.accent} />}
        onPress={() => setOpen(true)}
      />
      <Sheet
        visible={open}
        onClose={() => setOpen(false)}
        title={t('tracker.chat')}
        subtitle={t('chat.sub')}
        testID="chat-sheet"
        footer={
          <View style={styles.row}>
            <View style={{ flex: 1 }}>
              <TextField
                testID="chat-input"
                placeholder={t('chat.placeholder')}
                value={draft}
                onChangeText={(v) => setDraft(v.slice(0, MESSAGE_MAX_LEN))}
                maxLength={MESSAGE_MAX_LEN}
                onSubmitEditing={() => submit(draft)}
                returnKeyType="send"
              />
            </View>
            <Tap
              testID="chat-send"
              accessibilityLabel={t('chat.send')}
              disabled={!cleanChat(draft)}
              onPress={() => submit(draft)}
              style={[styles.send, { backgroundColor: cleanChat(draft) ? c.accent : c.hairline }]}
            >
              <Send size={18} color={c.onAccent} />
            </Tap>
          </View>
        }
      >
        <View style={styles.chips}>
          {presets.map((p, i) => (
            <Chip key={p} testID={`chat-preset-${i}`} label={presetText(p, t)} onPress={() => submit(p)} />
          ))}
        </View>
        {messages.length === 0 ? (
          <Txt variant="caption" tone="muted" center>
            {chat.isLoading ? t('common.loading') : t('chat.empty')}
          </Txt>
        ) : (
          messages.map((m) => {
            const mine = m.senderRole === 'CUSTOMER';
            return (
              <View
                key={m.id}
                testID={`chat-msg-${m.id}`}
                style={[styles.bubble, mine ? { alignSelf: 'flex-end', backgroundColor: c.accent } : { alignSelf: 'flex-start', backgroundColor: c.cardSunken }]}
              >
                {!mine ? (
                  <Txt variant="micro" tone="muted">
                    {(m.senderLabel?.trim() || (m.senderRole === 'RIDER' ? t('chat.rider') : t('chat.kitchen'))).toUpperCase()}
                  </Txt>
                ) : null}
                <Txt variant="body" color={mine ? c.onAccent : c.ink}>
                  {m.body}
                </Txt>
              </View>
            );
          })
        )}
      </Sheet>
    </>
  );
}

/* ── #18 Self-service support (2 h after completion) ─────────────────────── */

export function SupportFlow({ order }: { order: CustomerOrder }) {
  const c = useColors();
  const t = useT();
  const [open, setOpen] = useState(false);
  /** A dish name from this order, or "Whole order" (`affectedItemName`). */
  const [line, setLine] = useState<string | null>(null);
  const [issue, setIssue] = useState<SupportIssue | null>(null);
  const [note, setNote] = useState('');
  const [photoUrl, setPhotoUrl] = useState<string | null>(null);
  const [uploading, setUploading] = useState(false);
  const tickets = useMySupportTickets(true);
  const openTicket = useOpenTicket(order.id);
  const list = ticketsForOrder(tickets.data, order.id);
  const targets = supportTargets(order);

  const reset = () => {
    setLine(null);
    setIssue(null);
    setNote('');
    setPhotoUrl(null);
  };

  const attach = async () => {
    setUploading(true);
    try {
      const picked = await pickPhoto('camera');
      if (!picked.ok) {
        if (!picked.cancelled && picked.message) toast(picked.message, 'error');
        return;
      }
      const up = await uploadCustomerPhoto(picked.photo);
      if (up) setPhotoUrl(up.url);
      else toast(t('support.photoUnavailable'), 'error');
    } catch {
      toast(t('common.photoFailed'), 'error');
    } finally {
      setUploading(false);
    }
  };

  const submit = () => {
    if (!line || !issue) return;
    openTicket.mutate(
      {
        affectedItemName: line,
        issueType: issue,
        ...(note.trim() ? { description: note.trim().slice(0, 400) } : {}),
        ...(photoUrl ? { photoUrl } : {}),
      },
      {
        onSuccess: () => {
          haptics.success();
          reset();
          toast(t('support.sent'), 'success');
        },
        onError: (e) => {
          haptics.error();
          toast(e instanceof ApiError && e.status === 404 ? t('support.unavailable') : errText(e, t('support.failed')), 'error');
        },
      },
    );
  };

  return (
    <>
      <Button
        testID="support-open"
        label={t('tracker.help')}
        variant="secondary"
        size="md"
        icon={<LifeBuoy size={16} color={c.accent} />}
        onPress={() => setOpen(true)}
      />
      {list.map((tk) => (
        <View key={tk.id} testID={`support-ticket-${tk.id}`} style={[styles.badge, { borderColor: c.hairline, backgroundColor: c.card }]}>
          {tk.status === 'OPEN' ? <Clock size={16} color={c.amber} /> : <CheckCircle2 size={16} color={tk.status === 'REJECTED' ? c.inkMuted : c.veg} />}
          <Txt variant="caption" style={{ flex: 1 }}>
            {[t(`issue.${tk.issueType}`), targetText(tk.affectedItemName, t), ticketLine(tk, t)].join(' · ')}
          </Txt>
        </View>
      ))}
      <Sheet
        visible={open}
        onClose={() => {
          setOpen(false);
          reset();
        }}
        title={line ? targetText(line, t) : t('support.whichItem')}
        subtitle={line ? t('support.whatWrong') : t('support.step1')}
        testID="support-sheet"
        footer={
          line ? (
            <Button testID="support-submit" label={t('support.send')} disabled={!issue} loading={openTicket.isPending} onPress={submit} />
          ) : undefined
        }
      >
        {!line ? (
          targets.map((name, i) => (
            <Tap key={name} testID={`support-item-${i}`} onPress={() => setLine(name)} style={[styles.choice, { borderColor: c.hairline, backgroundColor: c.card }]}>
              <Txt variant="bodyStrong" style={{ flex: 1 }}>
                {targetText(name, t)}
              </Txt>
            </Tap>
          ))
        ) : (
          <>
            <View style={styles.chips}>
              {SUPPORT_ISSUES.map((s) => (
                <Chip key={s.issue} testID={`support-issue-${s.issue}`} label={t(`issue.${s.issue}`)} selected={issue === s.issue} onPress={() => setIssue(s.issue)} />
              ))}
            </View>
            <TextField testID="support-note" placeholder={t('common.anythingElse')} value={note} onChangeText={(v) => setNote(v.slice(0, 400))} maxLength={400} multiline />
            {photoUrl ? (
              <View style={styles.row}>
                <DishImage uri={photoUrl} size={56} />
                <Txt variant="caption" tone="veg" style={{ flex: 1 }}>
                  {t('common.photoAttached')}
                </Txt>
              </View>
            ) : (
              <Button
                testID="support-photo"
                label={t('support.addPhoto')}
                variant="ghost"
                size="md"
                loading={uploading}
                icon={<Camera size={16} color={c.accent} />}
                onPress={() => void attach()}
              />
            )}
            <Button testID="support-back" label={t('support.back')} variant="ghost" size="md" onPress={() => setLine(null)} />
          </>
        )}
      </Sheet>
    </>
  );
}


const styles = StyleSheet.create({
  pill: { flexDirection: 'row', alignItems: 'center', gap: space.sm, paddingHorizontal: space.md, paddingVertical: space.sm, borderRadius: radius.lg, borderWidth: 1, minHeight: 56 },
  row: { flexDirection: 'row', alignItems: 'center', gap: space.sm, minHeight: 48 },
  rowCard: { flexDirection: 'row', alignItems: 'center', gap: space.sm },
  square: { width: 48, height: 48, alignItems: 'center', justifyContent: 'center' },
  badge: { flexDirection: 'row', alignItems: 'center', gap: space.xs, padding: space.sm, borderRadius: radius.md, borderWidth: 1 },
  chips: { flexDirection: 'row', flexWrap: 'wrap', gap: space.xs },
  bubble: { maxWidth: '80%', paddingHorizontal: space.sm, paddingVertical: space.xs, borderRadius: radius.md, gap: 2 },
  send: { width: 48, height: 48, borderRadius: 24, alignItems: 'center', justifyContent: 'center' },
  choice: { flexDirection: 'row', alignItems: 'center', gap: space.sm, padding: space.sm, borderRadius: radius.md, borderWidth: 1, minHeight: 56 },
});
