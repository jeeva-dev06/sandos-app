/**
 * The one place for the brand's built-in defaults. Live store data from the server (branch name, coordinates,
 * support phone/email, FSSAI licence, policy links) always wins; these values only fill in when the server has
 * not sent them yet or the phone is offline. To white-label the app for another client, change the values here
 * (see docs/CLIENT_ASSET_SWAP.md for the full checklist of files to swap).
 */

export type BrandPoint = { lat: number; lng: number };

const BRAND_NAME = 'Sandos';
const FALLBACK_BRANCH_POINT: BrandPoint = { lat: 12.9416, lng: 80.2362 };

export const BrandConfig = {
  /** Shown where no store name is known; also the Razorpay merchant name and notification title. */
  brandName: BRAND_NAME,

  /** Matches the backend's default branch (`BRANCH_FALLBACK_LAT/LNG`); riders and ETAs start from here. */
  fallbackBranch: {
    code: 'THORAIPAKKAM',
    name: 'Thoraipakkam',
    area: 'Chennai',
    point: FALLBACK_BRANCH_POINT,
  },

  /** Known branch pins (code fragment → point) for stores the server sends without coordinates. */
  branchAnchors: [
    ['THORAIPAKKAM', FALLBACK_BRANCH_POINT],
    ['ANNA', { lat: 13.085, lng: 80.2101 }],
    ['ADYAR', { lat: 13.0012, lng: 80.2565 }],
    ['VELACHERY', { lat: 12.9792, lng: 80.2206 }],
    ['TNAGAR', { lat: 13.0418, lng: 80.2341 }],
    ['OMR', { lat: 12.9165, lng: 80.2275 }],
    ['NUNGAM', { lat: 13.0569, lng: 80.2425 }],
  ] as ReadonlyArray<readonly [string, BrandPoint]>,

  /** Support contact used when the active store does not carry its own. */
  support: {
    phone: '18001234567',
    email: 'support@sandos.com',
    /** WhatsApp deep link base; the message is appended as `?text=`. */
    whatsappShareBase: 'whatsapp://send',
  },

  /** Policy links used when the server's app config has none. */
  legalUrls: {
    terms: 'https://sandos.com/terms',
    privacy: 'https://sandos.com/privacy',
    refund: 'https://sandos.com/refund',
  },

  /** Default production backend (overridden by `extra.productionApiUrl` in app.config.ts). */
  productionApiUrl: 'https://sandos-backend.onrender.com',

  riderName: `${BRAND_NAME} Delivery Partner`,
  comboName: `${BRAND_NAME} Combo`,
} as const;

/** The support phone/email for a store, falling back to the brand defaults. */
export function supportContact(store?: { supportPhone?: string | null; supportEmail?: string | null } | null) {
  return {
    phone: store?.supportPhone?.trim() || BrandConfig.support.phone,
    email: store?.supportEmail?.trim() || BrandConfig.support.email,
  };
}
