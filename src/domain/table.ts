import { TABLE_NUMBER_REGEX } from '@/api/types';
import { tEn, type Tr } from '@/i18n/translate';

export type TableScan = { ok: true; table: string; storeCode: string | null } | { ok: false; reason: string };

/** Typed table numbers: "12", "t12", "A4" → "12" / "T12" / "A4". */
export function normaliseTable(input: string): string | null {
  const t = input.replace(/^\s*(table|tbl)\s*#?\s*/i, '').replace(/\s+/g, '').toUpperCase();
  return TABLE_NUMBER_REGEX.test(t) ? t : null;
}

/**
 * Reads a table QR. Accepted: "https://<host>/t/ANN/12", "sandos://table?store=ANN&table=12",
 * or a bare table number. A QR for another branch is refused.
 */
export function parseTableQr(data: string, activeStoreCode: string | null, tr: Tr = tEn): TableScan {
  const raw = (data ?? '').trim();
  if (!raw) return { ok: false, reason: tr('table.qrEmpty') };
  let store: string | null = null;
  let table: string | null = null;

  const path = /\/t\/([A-Za-z0-9_-]{1,40})\/([A-Za-z]?\d{1,3})\/?(?:[?#].*)?$/.exec(raw);
  if (path) {
    store = path[1] ?? null;
    table = path[2] ?? null;
  } else if (/^sandos:\/\/table\b/i.test(raw)) {
    const q = raw.split('?')[1] ?? '';
    for (const part of q.split('&')) {
      const [k, v = ''] = part.split('=');
      const val = decodeURIComponent(v);
      if (k === 'store') store = val;
      if (k === 'table') table = val;
    }
  } else {
    table = raw;
  }

  const t = table ? normaliseTable(table) : null;
  if (!t) return { ok: false, reason: tr('table.qrNotSandos') };
  const s = store ? store.toUpperCase() : null;
  if (s && activeStoreCode && s !== activeStoreCode.toUpperCase()) {
    return { ok: false, reason: tr('table.qrOtherKitchen') };
  }
  return { ok: true, table: t, storeCode: s };
}
