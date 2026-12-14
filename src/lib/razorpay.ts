/**
 * Razorpay Checkout launcher. EAS dev/preview/production builds link `react-native-razorpay` and open the
 * native sheet (UPI apps through `LSApplicationQueriesSchemes`). Expo Go has no such native module, so the
 * same options open Razorpay's web Checkout inside a WebView instead (`RazorpayWebCheckout`).
 *
 * The SDK module is required lazily: importing it where it is not linked would throw at start-up.
 */
import { NativeModules, Platform, TurboModuleRegistry } from 'react-native';
import { gatewayErrorResult, type GatewayResult } from '@/domain/payment';

export type RazorpayOptions = Record<string, unknown>;

export function nativeRazorpayAvailable(): boolean {
  try {
    return !!(TurboModuleRegistry.get('RNRazorpayCheckout') ?? NativeModules.RNRazorpayCheckout);
  } catch {
    return false;
  }
}

interface RazorpaySuccess {
  razorpay_payment_id?: string;
  razorpay_order_id?: string;
  razorpay_signature?: string;
}

/** Normalises the success payload of either the native SDK or web Checkout's handler. */
export function successResult(data: RazorpaySuccess | null | undefined): GatewayResult {
  if (!data?.razorpay_payment_id) return { kind: 'failed', code: -1, description: null };
  return {
    kind: 'success',
    paymentId: data.razorpay_payment_id,
    razorpayOrderId: data.razorpay_order_id ?? null,
    signature: data.razorpay_signature ?? null,
  };
}

/** Opens the native sheet and resolves with what the customer did; never throws. */
export async function openNativeCheckout(options: RazorpayOptions): Promise<GatewayResult> {
  try {
    // eslint-disable-next-line @typescript-eslint/no-require-imports
    const mod = require('react-native-razorpay') as { default?: { open: (o: RazorpayOptions) => Promise<RazorpaySuccess> } };
    const checkout = mod.default ?? (mod as unknown as { open: (o: RazorpayOptions) => Promise<RazorpaySuccess> });
    return successResult(await checkout.open(options));
  } catch (e) {
    const err = (e ?? {}) as { code?: number; description?: string };
    return gatewayErrorResult(typeof err.code === 'number' ? err.code : -1, err.description ?? null, Platform.OS);
  }
}

/**
 * The page the WebView fallback loads: Razorpay's own checkout.js with the server-issued options, posting
 * the outcome back to the app. Options are JSON-encoded and `<` is escaped so nothing can break out of the script.
 */
export function webCheckoutHtml(options: RazorpayOptions): string {
  const json = JSON.stringify(options).replace(/</g, '\\u003c');
  return `<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<style>html,body{margin:0;height:100%;background:#121110}</style>
<script src="https://checkout.razorpay.com/v1/checkout.js"></script></head><body><script>
(function(){
  var send=function(m){window.ReactNativeWebView.postMessage(JSON.stringify(m));};
  if(!window.Razorpay){send({type:'error',code:2,description:'Could not load Razorpay Checkout'});return;}
  var o=${json};
  o.handler=function(r){send({type:'success',data:r});};
  o.modal={ondismiss:function(){send({type:'dismiss'});},confirm_close:true};
  var rzp=new window.Razorpay(o);
  rzp.on('payment.failed',function(r){send({type:'error',code:1,description:JSON.stringify({error:r&&r.error})});});
  rzp.open();
})();
</script></body></html>`;
}

/** A message posted by `webCheckoutHtml`, as a result; null for anything that is not one of ours. */
export function webMessageResult(raw: string): GatewayResult | null {
  let msg: { type?: string; data?: RazorpaySuccess; code?: number; description?: string };
  try {
    msg = JSON.parse(raw);
  } catch {
    return null;
  }
  switch (msg.type) {
    case 'success':
      return successResult(msg.data);
    case 'dismiss':
      return { kind: 'cancelled' };
    case 'error':
      // Web Checkout keeps the sheet open after a failure so the customer can retry inside it;
      // the app only treats it as final once the sheet is dismissed (above) or the script failed to load.
      return msg.code === 2 ? { kind: 'failed', code: 2, description: msg.description ?? null } : null;
    default:
      return null;
  }
}
