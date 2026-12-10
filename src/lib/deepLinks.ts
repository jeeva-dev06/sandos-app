import { router } from 'expo-router';
import { useSession } from '@/store/session';

export const GROUP_CODE_REGEX = /^(SND-[A-Z0-9]{4,8}|[A-Z0-9-]{4,12})$/i;
export const REFERRAL_CODE_REGEX = /^[A-Z0-9-]{4,20}$/i;
export const TRACKER_ID_REGEX = /^[1-9]\d*$/;

let pendingReferralCode: string | null = null;

export function getPendingReferralCode(): string | null {
  return pendingReferralCode;
}

export function clearPendingReferralCode(): void {
  pendingReferralCode = null;
}

export function handleDeepLinkUrl(url: string): boolean {
  if (!url) return false;

  try {
    // Parse protocol and path
    const parsed = new URL(url);
    const host = parsed.host;
    const pathname = parsed.pathname;

    let routeType = '';
    let param = '';

    if (parsed.protocol === 'sandos:') {
      routeType = host;
      param = pathname.replace(/^\//, '');
    } else if (parsed.protocol === 'https:' || parsed.protocol === 'http:') {
      const parts = pathname.split('/').filter(Boolean);
      routeType = parts[0] || '';
      param = parts[1] || '';
    }

    if (!routeType || !param) return false;

    // Route: Group
    if (routeType === 'group') {
      const code = param.toUpperCase();
      if (GROUP_CODE_REGEX.test(code)) {
        router.push(`/group/${encodeURIComponent(code)}`);
        return true;
      }
    }

    // Route: Refer / Referral
    if (routeType === 'refer' || routeType === 'referral') {
      const code = param.toUpperCase();
      if (REFERRAL_CODE_REGEX.test(code)) {
        pendingReferralCode = code;
        router.push('/rewards');
        return true;
      }
    }

    // Route: Tracker
    if (routeType === 'tracker' || routeType === 'track') {
      if (TRACKER_ID_REGEX.test(param)) {
        router.push(`/tracker/${param}`);
        return true;
      }
    }
  } catch {
    // Malformed URL, reject gracefully
    return false;
  }

  return false;
}
