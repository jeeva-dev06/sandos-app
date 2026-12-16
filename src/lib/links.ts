import { Linking } from 'react-native';
import { tNow } from '@/i18n';
import { toast } from '@/store/toast';

/** Opens a tel:, mailto: or web link; a phone that cannot open it says so instead of doing nothing. */
export async function openExternalLink(url: string): Promise<boolean> {
  try {
    await Linking.openURL(url);
    return true;
  } catch {
    toast(tNow('legal.openFailed'), 'error');
    return false;
  }
}

/** `tel:` link for a support number as stores type it ("1800 123 4567", "+91-98400 12345"). */
export const telUrl = (phone: string) => `tel:${phone.replace(/[^\d+]/g, '')}`;
