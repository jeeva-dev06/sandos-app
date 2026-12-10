/**
 * GST invoice PDF: downloaded with the customer's bearer token into the app's
 * cache (never a public folder), then handed to the native share sheet. If
 * file sharing is unavailable (web, a build without the modules) the caller
 * is told so it can fall back to the in-app receipt.
 */
import type * as FileSystemNS from 'expo-file-system';
import type * as SharingNS from 'expo-sharing';
import { absoluteUrl, refreshAccessToken } from '@/api/client';
import { Endpoints } from '@/api/types';
import { getAccessToken } from '@/auth/tokenStorage';
import { lazyModule } from './native';

type FsModule = typeof FileSystemNS;
type SharingModule = typeof SharingNS;

// eslint-disable-next-line @typescript-eslint/no-require-imports
const fs = () => lazyModule<FsModule>('expo-file-system', () => require('expo-file-system') as FsModule);
// eslint-disable-next-line @typescript-eslint/no-require-imports
const sharing = () => lazyModule<SharingModule>('expo-sharing', () => require('expo-sharing') as SharingModule);

export type InvoiceResult = { ok: true } | { ok: false; reason: 'unavailable' | 'auth' | 'missing' | 'failed'; message: string };

/** "INV-2026-000123" → "Sandos-INV-2026-000123.pdf" (filesystem-safe). */
export const invoiceFileName = (invoiceNumber: string): string =>
  `Sandos-${(invoiceNumber || 'invoice').replace(/[^A-Za-z0-9_-]+/g, '-').replace(/^-+|-+$/g, '') || 'invoice'}.pdf`;

/**
 * `GET /orders/{id}/invoice.pdf` (Bearer). `giftReceipt` asks for the
 * amount-free gift receipt (`?gift_receipt=true`) of a gift order.
 */
export const invoicePdfPath = (orderId: number, giftReceipt = false): string =>
  `${Endpoints.invoicePdf(orderId)}${giftReceipt ? '?gift_receipt=true' : ''}`;

export async function shareInvoicePdf(
  orderId: number,
  invoiceNumber: string,
  opts: { giftReceipt?: boolean } = {},
): Promise<InvoiceResult> {
  const giftReceipt = opts.giftReceipt === true;
  const F = fs();
  const S = sharing();
  if (!F || !S || !(await S.isAvailableAsync().catch(() => false))) {
    return { ok: false, reason: 'unavailable', message: 'Sharing files isn’t available here — open the receipt instead.' };
  }
  const url = absoluteUrl(invoicePdfPath(orderId, giftReceipt));
  const target = new F.File(F.Paths.cache, invoiceFileName(giftReceipt ? `${invoiceNumber}-gift` : invoiceNumber));
  const attempt = async (token: string | null) =>
    F.File.downloadFileAsync(url, target, {
      headers: { Accept: 'application/pdf', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
      idempotent: true,
    });
  try {
    let file: FileSystemNS.File;
    try {
      file = await attempt(await getAccessToken());
    } catch (e) {
      if (!/401/.test(String(e))) throw e;
      const fresh = await refreshAccessToken();
      if (!fresh) return { ok: false, reason: 'auth', message: 'Please sign in again to download the invoice.' };
      file = await attempt(fresh);
    }
    await S.shareAsync(file.uri, { mimeType: 'application/pdf', UTI: 'com.adobe.pdf', dialogTitle: giftReceipt ? 'Gift receipt' : 'GST invoice' });
    return { ok: true };
  } catch (e) {
    if (/40[45]|501/.test(String(e))) {
      return { ok: false, reason: 'missing', message: 'The GST PDF isn’t ready for this order yet — use the receipt for now.' };
    }
    return { ok: false, reason: 'failed', message: 'Couldn’t download the invoice. Check your connection and try again.' };
  }
}
