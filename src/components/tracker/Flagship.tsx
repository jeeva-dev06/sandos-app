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
import { MESSAGE_MAX_LEN, type ArrivalSignal, type CustomerOrder, type SupportIssue } from '@/api/types';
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
import { useT } from '@/i18n';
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

const errText = (e: unknown, fallback: string) => (e instanceof ApiError ? e.detail : fallback);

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
      toast(`Added ${formatINR(added)} to your order · ₹0 extra delivery`, 'success');
    },
    onError: (e) => {
      haptics.error();
      toast(e instanceof ApiError && e.status === 404 ? 'Add-ons aren’t available at this kitchen yet' : errText(e, 'The kitchen has closed this order for add-ons'), 'error');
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
        title="Add to your order"
        subtitle={`Same rider, ₹0 extra delivery · ${graceLabel(left)} left`}
        testID="addon-sheet"
        footer={
          <Button
            testID="addon-confirm"
            label={lines.length ? `Add to order · ${formatINR(total)}` : 'Pick something to add'}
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
                accessibilityLabel={`Add ${i.name}`}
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
      toast(res.order.pickupArrivalSignal === 'ARRIVED' ? 'The counter knows you’re here' : 'The kitchen will time your order', 'success');
    },
    onError: (e) => {
      haptics.error();
      toast(e instanceof ApiError && e.status === 404 ? 'Arrival alerts aren’t available at this kitchen yet' : errText(e, 'Could not reach the kitchen'), 'error');
    },
  });
  return (
    <View style={{ flexDirection: 'row', gap: space.sm }} testID="arrival-buttons">
      <Button
        testID="arrival-five"
        label={sent === 'FIVE_MINS_AWAY' ? 'Kitchen notified' : t('tracker.fiveAway')}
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
        label={sent === 'ARRIVED' ? 'Counter notified' : t('tracker.here')}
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

export function riderLine(distanceKm: number | null | undefined, etaMins: number | null | undefined): string {
  const hasKm = typeof distanceKm === 'number' && Number.isFinite(distanceKm);
  const eta = typeof etaMins === 'number' && Number.isFinite(etaMins) ? `~${Math.max(1, Math.round(etaMins))} min` : null;
  if (hasKm) return [`${distanceKm.toFixed(1)} km away`, eta].filter(Boolean).join(' · ');
  return eta ? `Your rider is ${eta} away` : 'Your rider is on the way';
}

/**
 * Live rider fix: the newest `RIDER_LOCATION` frame, else the order's own
 * `riderLocation`. The server sends no distance; the ETA is the order's `etaMins`.
 */
export function RiderTelemetry({ order }: { order: Pick<CustomerOrder, 'id' | 'riderLocation' | 'etaMins'> }) {
  const c = useColors();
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
          {riderLine(null, order.etaMins)}
        </Txt>
        <Txt variant="caption" tone="muted">
          Live from your rider{at ? ` · updated ${formatIstTime(at)}` : ''}
        </Txt>
      </View>
    </Card>
  );
}

export function DoorstepPhoto({ url }: { url: string }) {
  return (
    <Card testID="doorstep-photo" style={{ gap: space.xs }}>
      <Txt variant="subheading">Delivered to your door</Txt>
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
        {amount > 0 ? t('tracker.apology', { amount: formatINR(amount) }) : 'Sorry for the wait — the kitchen is rushing your order.'}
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
        loadingLabel="Preparing PDF…"
        icon={<FileDown size={16} color={c.accent} />}
        onPress={() => void download(false)}
      />
      {order.isGift ? (
        <Button
          testID="gift-receipt-pdf"
          label="Gift receipt (no prices)"
          variant="ghost"
          size="md"
          loading={busy === 'gift'}
          loadingLabel="Preparing PDF…"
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
        toast(e instanceof ApiError && e.status === 404 ? 'Chat isn’t available at this kitchen yet' : errText(e, 'Message not sent'), 'error');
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
        subtitle="Messages go to the kitchen and your rider"
        testID="chat-sheet"
        footer={
          <View style={styles.row}>
            <View style={{ flex: 1 }}>
              <TextField
                testID="chat-input"
                placeholder="Type a short message"
                value={draft}
                onChangeText={(v) => setDraft(v.slice(0, MESSAGE_MAX_LEN))}
                maxLength={MESSAGE_MAX_LEN}
                onSubmitEditing={() => submit(draft)}
                returnKeyType="send"
              />
            </View>
            <Tap
              testID="chat-send"
              accessibilityLabel="Send message"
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
            <Chip key={p} testID={`chat-preset-${i}`} label={p} onPress={() => submit(p)} />
          ))}
        </View>
        {messages.length === 0 ? (
          <Txt variant="caption" tone="muted" center>
            {chat.isLoading ? 'Loading…' : 'No messages yet — tap a quick reply above.'}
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
                    {(m.senderLabel?.trim() || (m.senderRole === 'RIDER' ? 'Rider' : 'Kitchen')).toUpperCase()}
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
      else toast('Photo upload isn’t available at this kitchen yet', 'error');
    } catch {
      toast('Could not upload the photo', 'error');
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
          toast('Got it — the kitchen is on it', 'success');
        },
        onError: (e) => {
          haptics.error();
          toast(e instanceof ApiError && e.status === 404 ? 'Self-service help isn’t available at this kitchen yet' : errText(e, 'Could not send your request'), 'error');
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
            {SUPPORT_ISSUES.find((s) => s.issue === tk.issueType)?.label} · {tk.affectedItemName} · {ticketLine(tk)}
          </Txt>
        </View>
      ))}
      <Sheet
        visible={open}
        onClose={() => {
          setOpen(false);
          reset();
        }}
        title={line ?? 'Which item?'}
        subtitle={line ? 'What went wrong?' : 'Step 1 of 2 — pick the item'}
        testID="support-sheet"
        footer={
          line ? (
            <Button testID="support-submit" label="Send to the kitchen" disabled={!issue} loading={openTicket.isPending} onPress={submit} />
          ) : undefined
        }
      >
        {!line ? (
          targets.map((name, i) => (
            <Tap key={name} testID={`support-item-${i}`} onPress={() => setLine(name)} style={[styles.choice, { borderColor: c.hairline, backgroundColor: c.card }]}>
              <Txt variant="bodyStrong" style={{ flex: 1 }}>
                {name}
              </Txt>
            </Tap>
          ))
        ) : (
          <>
            <View style={styles.chips}>
              {SUPPORT_ISSUES.map((s) => (
                <Chip key={s.issue} testID={`support-issue-${s.issue}`} label={s.label} selected={issue === s.issue} onPress={() => setIssue(s.issue)} />
              ))}
            </View>
            <TextField testID="support-note" placeholder="Anything else? (optional)" value={note} onChangeText={(v) => setNote(v.slice(0, 400))} maxLength={400} multiline />
            {photoUrl ? (
              <View style={styles.row}>
                <DishImage uri={photoUrl} size={56} />
                <Txt variant="caption" tone="veg" style={{ flex: 1 }}>
                  Photo attached
                </Txt>
              </View>
            ) : (
              <Button
                testID="support-photo"
                label="Add a photo (optional)"
                variant="ghost"
                size="md"
                loading={uploading}
                icon={<Camera size={16} color={c.accent} />}
                onPress={() => void attach()}
              />
            )}
            <Button testID="support-back" label="Pick a different item" variant="ghost" size="md" onPress={() => setLine(null)} />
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
