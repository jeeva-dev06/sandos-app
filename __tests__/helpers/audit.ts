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
export async function pressEverything(max = 80): Promise<{ pressed: number; failures: string[] }> {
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
