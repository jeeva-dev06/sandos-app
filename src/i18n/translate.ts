/**
 * Pure lookup with no store or React imports, so domain modules can build localised labels:
 * they take a `Tr` and default to English, which keeps their output stable for callers that pass none.
 */
import { en, ta, type StringKey } from './strings';

export type { StringKey };
export type Locale = 'en' | 'ta';
export type Vars = Record<string, string | number>;
export type Tr = (key: StringKey, vars?: Vars) => string;

const DICTS: Record<Locale, Partial<Record<StringKey, string>>> = { en, ta };

/** Fills `{name}` placeholders; unknown placeholders stay visible so mistakes are obvious in review. */
export function format(template: string, vars?: Vars): string {
  if (!vars) return template;
  return template.replace(/\{(\w+)\}/g, (m, k: string) => (k in vars ? String(vars[k]) : m));
}

/** The locale's line, else English, else the key itself. */
export function translate(locale: Locale, key: StringKey, vars?: Vars): string {
  return format(DICTS[locale][key] ?? en[key] ?? key, vars);
}

/** English, for domain helpers called without a translator. */
export const tEn: Tr = (key, vars) => translate('en', key, vars);
