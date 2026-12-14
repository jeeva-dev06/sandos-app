/**
 * v3.3 contracts: the backend's Google Maps proxy (`app/routers/maps.py`), Razorpay UPI checkout
 * (`app/routers/razorpay.py`), rider tips, bulk catering and the live store strip — field names exactly as
 * the server sends them (snake_case). No request carries an amount: the server reads it from the order.
 */
import { api } from './client';

const MAPS = '/api/v1/maps';
const PAYMENTS = '/api/v1/payments';
const APP = '/api/v1/app';

export const V33Endpoints = {
  mapsConfig: `${MAPS}/config`,
  mapsRoute: `${MAPS}/route`,
  mapsGeocode: `${MAPS}/geocode`,
  mapsReverseGeocode: `${MAPS}/reverse-geocode`,
  mapsAutocomplete: `${MAPS}/places/autocomplete`,
  mapsPlace: (placeId: string) => `${MAPS}/places/${encodeURIComponent(placeId)}`,
  paymentsConfig: `${PAYMENTS}/config`,
  razorpayCreateOrder: `${PAYMENTS}/razorpay/create-order`,
  razorpayVerify: `${PAYMENTS}/razorpay/verify`,
  razorpayStatus: (orderId: number) => `${PAYMENTS}/razorpay/status/${orderId}`,
  tip: (orderId: number) => `${APP}/orders/${orderId}/tip`,
  cateringQuote: `${APP}/bulk-catering/quote`,
  catering: `${APP}/bulk-catering`,
  storeLive: `${APP}/store-live`,
} as const;

/* ── Maps ─────────────────────────────────────────────────────────────────── */

export interface MapsConfig {
  provider: string;
  places_enabled: boolean;
  traffic_mode: string;
  daily_cap_reached: boolean;
}

export interface MapsPoint {
  lat: number;
  lng: number;
}

export interface RouteBody {
  origin: MapsPoint;
  destination: MapsPoint;
}

/** Always answers: Google, then OSRM, then a straight line (`haversine`). */
export interface MapsRoute {
  encoded_polyline: string;
  distance_meters: number;
  duration_seconds: number;
  eta_minutes: number;
  provider: 'google' | 'osrm' | 'haversine' | string;
  cached?: boolean;
}

export interface MapsAddressComponent {
  long_name?: string | null;
  short_name?: string | null;
  types?: string[] | null;
}

export interface MapsPlace {
  place_id: string;
  formatted_address: string;
  lat: number;
  lng: number;
  address_components: MapsAddressComponent[];
  provider?: string;
  cached?: boolean;
}

export interface PlaceSuggestion {
  place_id: string;
  text: string;
  main_text: string;
  secondary_text: string;
}

export interface AutocompleteResponse {
  suggestions: PlaceSuggestion[];
}

export const fetchMapsConfig = () => api<MapsConfig>(V33Endpoints.mapsConfig);

export const fetchRoute = (body: RouteBody, signal?: AbortSignal) =>
  api<MapsRoute>(V33Endpoints.mapsRoute, { method: 'POST', body, signal });

export const geocode = (address: string) =>
  api<MapsPlace>(V33Endpoints.mapsGeocode, { query: { address } });

export const reverseGeocode = (lat: number, lng: number) =>
  api<MapsPlace>(V33Endpoints.mapsReverseGeocode, { query: { lat, lng } });

export const autocompletePlaces = (input: string, sessionToken: string | null, signal?: AbortSignal) =>
  api<AutocompleteResponse>(V33Endpoints.mapsAutocomplete, {
    method: 'POST',
    body: { input, ...(sessionToken ? { session_token: sessionToken } : {}) },
    signal,
  });

export const fetchPlace = (placeId: string, sessionToken: string | null) =>
  api<MapsPlace>(V33Endpoints.mapsPlace(placeId), {
    query: sessionToken ? { session_token: sessionToken } : undefined,
  });

/* ── Payments ─────────────────────────────────────────────────────────────── */

export interface PaymentsConfig {
  razorpay_enabled: boolean;
  key_id?: string | null;
  /** `test` or `live`. */
  mode: string;
}

export interface RazorpayPrefill {
  name?: string | null;
  contact?: string | null;
}

/** A second tap on the same order gets the same open attempt back. */
export interface RazorpayOrder {
  razorpay_order_id: string;
  amount_paise: number;
  currency: string;
  key_id: string;
  order_id: number;
  mode: string;
  prefill?: RazorpayPrefill;
}

export interface VerifyPaymentBody {
  order_id: number;
  razorpay_order_id: string;
  razorpay_payment_id: string;
  razorpay_signature: string;
}

/** Reply of verify and of status. */
export interface PaymentStatusReply {
  order_id: number;
  payment_status: string;
  is_paid: boolean;
  /** ONLINE_UPI / ONLINE_CARD once paid online; the order's own method before that. */
  payment_method: string;
  amount_due_paise: number;
  cod_amount_due?: number;
  razorpay_payment_id?: string | null;
  refund_due?: boolean;
}

export const fetchPaymentsConfig = () => api<PaymentsConfig>(V33Endpoints.paymentsConfig);

/*
 * v3.3.1: every Razorpay call carries the customer's Bearer token (`auth: 'required'`, which also refreshes an
 * expired one once). The server ties an APP order to the customer's own token; a call without one is treated
 * as an anonymous kiosk request and refused with 401 "Not authenticated" — the bug Android shipped in v3.3.0.
 */
export const razorpayCreateOrder = (orderId: number) =>
  api<RazorpayOrder>(V33Endpoints.razorpayCreateOrder, { method: 'POST', body: { order_id: orderId }, auth: 'required' });

export const razorpayVerify = (body: VerifyPaymentBody) =>
  api<PaymentStatusReply>(V33Endpoints.razorpayVerify, { method: 'POST', body, auth: 'required' });

export const razorpayStatus = (orderId: number) =>
  api<PaymentStatusReply>(V33Endpoints.razorpayStatus(orderId), { auth: 'required' });

/* ── Rider tips ───────────────────────────────────────────────────────────── */

export const TIP_PRESETS = [20, 30, 50] as const;
export const TIP_MIN = 10;
export const TIP_MAX = 500;

export interface TipReply {
  tipped: boolean;
  order_id: number;
  amount: number;
  rider_name: string;
  wallet_balance: number;
}

/** Whole rupees, ₹10–₹500, paid from the Sandos wallet (UPI tips are refused until the gateway confirms them). */
export const isValidTip = (amount: number): boolean =>
  Number.isInteger(amount) && amount >= TIP_MIN && amount <= TIP_MAX;

export const tipRider = (orderId: number, amount: number) =>
  api<TipReply>(V33Endpoints.tip(orderId), {
    method: 'POST',
    body: { amount, payment_mode: 'WALLET' },
    auth: 'required',
  });

/* ── Bulk catering ────────────────────────────────────────────────────────── */

export type CateringSlot = 'BREAKFAST' | 'LUNCH' | 'HIGH_TEA' | 'DINNER';
export const CATERING_SLOTS: CateringSlot[] = ['BREAKFAST', 'LUNCH', 'HIGH_TEA', 'DINNER'];
export const CATERING_MIN_HEADCOUNT = 10;
export const CATERING_MAX_HEADCOUNT = 1000;

export interface CateringLineIn {
  menu_item_id: number;
  quantity: number;
}

export interface CateringQuoteBody {
  store_code: string;
  headcount: number;
  items: CateringLineIn[];
}

export interface CateringRequestBody extends CateringQuoteBody {
  /** YYYY-MM-DD. */
  event_date: string;
  event_slot: CateringSlot;
  company_name?: string;
  gstin?: string | null;
  note?: string;
}

export interface CateringLineOut {
  menu_item_id: number;
  name: string;
  quantity: number;
  unit_price: number;
  line_total: number;
}

export interface CateringQuote {
  headcount: number;
  /** 10 for 10–24 people, 15 from 25. */
  discount_percent: number;
  items: CateringLineOut[];
  subtotal: number;
  discount_amount: number;
  gst_amount: number;
  estimated_total: number;
}

export interface CateringRequest extends CateringQuote {
  id: number;
  status: 'NEW' | 'CONFIRMED' | 'COMPLETED' | 'CANCELLED';
  event_date: string;
  event_slot: string;
  company_name: string | null;
  gstin: string | null;
  note: string;
  staff_note: string;
  created_at: string;
}

export const quoteCatering = (body: CateringQuoteBody) =>
  api<CateringQuote>(V33Endpoints.cateringQuote, { method: 'POST', body, auth: 'required' });

export const requestCatering = (body: CateringRequestBody) =>
  api<CateringRequest>(V33Endpoints.catering, { method: 'POST', body, auth: 'required' });

export const fetchCateringRequests = () => api<CateringRequest[]>(V33Endpoints.catering, { auth: 'required' });

/* ── Live store strip (Happy Hour) ────────────────────────────────────────── */

export interface HappyHourInfo {
  enabled: boolean;
  live_now: boolean;
  start_hour?: number | null;
  end_hour?: number | null;
  discount_percent: number;
  max_discount?: number | null;
  offer_code: string;
}

export interface StoreLive {
  store_code: string;
  happy_hour?: HappyHourInfo;
}

export const fetchStoreLive = (storeCode?: string) =>
  api<StoreLive>(V33Endpoints.storeLive, { query: storeCode ? { store_code: storeCode } : undefined });
