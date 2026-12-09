/**
 * Dish photo URLs from the backend come in three forms:
 *  - server-relative uploads ("/uploads/dishes/burger.jpg", or "uploads/…")
 *  - absolute URLs (a CDN, "https://…")
 *  - "" / null when the merchant has not added a photo yet
 *
 * `resolveMediaUrl` turns all of them into something `expo-image` can load,
 * or `null` so the UI shows the warm placeholder frame instead.
 */

const ABSOLUTE = /^https?:\/\//i;
/** Inline data the app may legitimately render (never fetched over the network). */
const INLINE = /^data:image\/(png|jpe?g|webp|gif);base64,/i;

export function resolveMediaUrl(
  imageUrl: string | null | undefined,
  serverBaseUrl: string | null | undefined,
): string | null {
  const raw = (imageUrl ?? '').trim();
  if (!raw) return null;
  if (ABSOLUTE.test(raw)) return collapseSlashes(raw);
  if (INLINE.test(raw)) return raw;
  // Anything else with a scheme (javascript:, file:, content:…) is refused.
  if (/^[a-z][a-z0-9+.-]*:/i.test(raw) || raw.startsWith('//')) return null;

  const base = (serverBaseUrl ?? '').trim().replace(/\/+$/, '');
  if (!ABSOLUTE.test(base)) return null;
  const path = raw.replace(/^\/+/, '');
  return collapseSlashes(`${base}/${path}`);
}

/** "https://h//uploads///a.jpg" → "https://h/uploads/a.jpg" (the scheme's "//" is kept). */
function collapseSlashes(url: string): string {
  const m = /^(https?:\/\/)(.*)$/i.exec(url);
  if (!m) return url;
  const [, scheme, rest] = m as unknown as [string, string, string];
  const q = rest.search(/[?#]/);
  const pathPart = q === -1 ? rest : rest.slice(0, q);
  const tail = q === -1 ? '' : rest.slice(q);
  return `${scheme}${pathPart.replace(/\/{2,}/g, '/')}${tail}`;
}
