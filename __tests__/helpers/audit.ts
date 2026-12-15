/**
 * Dead-click and crash audit for a rendered screen: every button, tab, radio, chip and switch must have a
 * real handler, pressing each must not throw (the suite also fails on any console.error), and nothing on
 * screen may be a raw i18n key, "undefined", "NaN" or "[object Object]".
 */
import { Switch, TouchableHighlight, TouchableOpacity, Pressable } from 'react-native';
import { act, fireEvent, screen } from '@testing-library/react-native';
import { Tap } from '@/components/ui/Tap';

type ReactTestInstance = NonNullable<typeof screen.root>;
type Fiber = { type: unknown; memoizedProps: Record<string, unknown> | null; return: Fiber | null };

const PRESS_ROLES = new Set(['button', 'radio', 'tab', 'checkbox', 'link', 'menuitem', 'togglebutton', 'imagebutton']);

const flush = () => new Promise<void>((r) => setTimeout(r, 0));

const isDisabled = (n: ReactTestInstance): boolean =>
  n.props.disabled === true || n.props.accessibilityState?.disabled === true || n.props['aria-disabled'] === true;

function label(n: ReactTestInstance): string {
  if (n.props.testID) return `#${n.props.testID}`;
  if (n.props.accessibilityLabel) return `"${n.props.accessibilityLabel}"`;
  const texts = textsUnder(n).join(' ').trim();
  return texts ? `"${texts.slice(0, 40)}"` : `<${String(n.type)}>`;
}

function textsUnder(n: ReactTestInstance): string[] {
  const out: string[] = [];
  const walk = (x: ReactTestInstance | string) => {
    if (typeof x === 'string') out.push(x);
    else x.children.forEach((c) => walk(c as ReactTestInstance | string));
  };
  walk(n);
  return out;
}

/** Host elements a thumb can press: anything announced as a button, tab, radio, checkbox or link. */
export function pressables(): ReactTestInstance[] {
  return screen.container.queryAll((n) => PRESS_ROLES.has(n.props.accessibilityRole) || PRESS_ROLES.has(n.props.role));
}

/** Controls rendered with no handler at all: they look tappable and do nothing. */
const PRESS_COMPONENTS: unknown[] = [Tap, Pressable, TouchableOpacity, TouchableHighlight];

/** The nearest pressable component (Tap, Pressable, Touchable*) above a host element, read from React's tree. */
function pressComponent(host: ReactTestInstance, types: unknown[]): Fiber | null {
  let f = host.unstable_fiber as Fiber | null;
  for (let hops = 0; f && hops < 12; hops += 1, f = f.return) {
    if (types.includes(f.type)) return f;
  }
  return null;
}

/**
 * Controls rendered with no handler at all: they are announced as buttons and do nothing. Tap always hands
 * Pressable a wrapper, so the check reads what the screen gave Tap itself.
 */
export function deadControls(): string[] {
  const dead: string[] = [];
  for (const n of pressables()) {
    if (isDisabled(n)) continue;
    const owner = pressComponent(n, [Tap]) ?? pressComponent(n, PRESS_COMPONENTS);
    const props = owner?.memoizedProps ?? n.props;
    if (typeof props.onPress !== 'function' && typeof props.onLongPress !== 'function' && typeof n.props.onClick !== 'function') {
      dead.push(label(n));
    }
  }
  for (const n of screen.container.queryAll((x) => x.type === 'RCTSwitch')) {
    const owner = pressComponent(n, [Switch]);
    if (!isDisabled(n) && typeof owner?.memoizedProps?.onValueChange !== 'function') dead.push(`switch ${label(n)}`);
  }
  return dead;
}

const RAW_KEY = /^[a-z][a-zA-Z0-9]*(\.[a-zA-Z0-9_]+)+$/;

/** Visible text that leaked a missing translation or a broken value. */
export function brokenText(): string[] {
  const bad: string[] = [];
  for (const n of screen.container.queryAll((x) => x.type === 'Text')) {
    const text = textsUnder(n).join('');
    if (RAW_KEY.test(text.trim()) && !/^[a-z0-9.-]+\.(com|in|app)$/.test(text.trim())) bad.push(`raw key "${text}"`);
    if (/\bundefined\b|\bNaN\b|\[object Object\]/.test(text)) bad.push(`"${text.slice(0, 60)}"`);
  }
  return bad;
}

/**
 * Presses every pressable (and flips every switch) that was on screen when the audit began, re-reading the
 * tree before each press because a press can open a sheet or change the list. Returns what failed.
 */
export async function pressEverything(max = 80, afterEach?: () => void): Promise<{ pressed: number; failures: string[] }> {
  const failures: string[] = [];
  const total = Math.min(pressables().length, max);
  let pressed = 0;
  for (let i = 0; i < total; i += 1) {
    const now = pressables();
    const el = now[i];
    if (!el || isDisabled(el)) continue;
    const name = label(el);
    try {
      await act(async () => {
        await fireEvent.press(el);
        await flush();
      });
      pressed += 1;
      afterEach?.();
    } catch (e) {
      failures.push(`${name}: ${(e as Error).message.split('\n')[0]}`);
    }
  }
  for (const sw of screen.container.queryAll((x) => x.type === 'RCTSwitch')) {
    if (isDisabled(sw)) continue;
    try {
      await act(async () => {
        await fireEvent(sw, 'valueChange', !sw.props.value);
        await flush();
      });
      pressed += 1;
    } catch (e) {
      failures.push(`switch ${label(sw)}: ${(e as Error).message.split('\n')[0]}`);
    }
  }
  return { pressed, failures };
}

/**
 * Words that stay in Latin script in the Tamil UI: brand, payment rails, tax and unit abbreviations.
 * Anything else made of three or more Latin letters on a Tamil screen is English that was never translated.
 */
const LATIN_OK = [
  'Sandos', 'Sando', 'UPI', 'GSTIN', 'CGST', 'SGST', 'GST', 'FSSAI', 'OTP', 'KOT', 'PIN', 'App Store', 'Play Store',
  'Razorpay', 'WhatsApp', 'Google', 'Apple', 'INR', 'COD', 'SND', 'ANN', 'HAPPY', 'APPFIRST', 'FLAT', 'Wi-Fi', 'GPS',
  'GPay', 'PhonePe', 'Paytm', 'PDF', 'BBQ', 'QR', 'SAC', 'PAN', 'SANDOS', 'kcal',
  // The word a customer types to confirm account deletion; the server checks it verbatim.
  'DELETE',
];

/** Dates and times stay in English format on both platforms ("Thu 17 Dec, 12:30 PM"), like Android's Locale.ENGLISH. */
const DATE_TOKENS = /\b(?:Mon|Tue|Wed|Thu|Fri|Sat|Sun|Jan|Feb|Mar|Apr|May|Jun|Jul|Aug|Sep|Oct|Nov|Dec)\b|\d{1,2}:\d{2}\s?(?:AM|PM)|\b(?:AM|PM)\b/g;

/** Every visible text (and input placeholder) on screen, once each. */
export function visibleTexts(): string[] {
  const out = new Set<string>();
  for (const n of screen.container.queryAll((x) => x.type === 'Text')) {
    const text = textsUnder(n).join('').trim();
    if (text) out.add(text);
  }
  for (const n of screen.container.queryAll((x) => x.type === 'TextInput')) {
    const p = n.props.placeholder;
    if (typeof p === 'string' && p.trim()) out.add(p.trim());
  }
  return [...out];
}

/** Whether `text` still holds English once data, Latin brand words, dates and codes are set aside. */
export function isEnglish(text: string, data: readonly string[] = []): boolean {
  const keep = [...data, ...LATIN_OK].filter(Boolean).sort((a, b) => b.length - a.length);
  let rest = text;
  for (const k of keep) rest = rest.split(k).join(' ');
  rest = rest.replace(DATE_TOKENS, ' ');
  // Codes and ids (S-001, #P-0042, ABCD12, APPFIRST, rzp_...) and URLs are not prose.
  rest = rest.replace(/https?:\/\/\S+|[\w.-]+@[\w.-]+|\b[A-Z0-9]+(?:[-_/][A-Z0-9]+)+\b|\b[A-Z]{2,}\d+\b/g, ' ');
  return /[A-Za-z]{3,}/.test(rest);
}

/** Text still in English on a Tamil screen, ignoring `data` (dish names, people, addresses, codes from the server). */
export function englishLeaks(data: readonly string[] = []): string[] {
  return visibleTexts().filter((text) => isEnglish(text, data));
}
