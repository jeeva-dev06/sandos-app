import { useCallback } from 'react';
import { usePrefs, type Locale } from '@/store/prefs';
import { en, ta, type StringKey } from './strings';

export type { Locale, StringKey };
export type Vars = Record<string, string | number>;

const DICTS: Record<Locale, Partial<Record<StringKey, string>>> = { en, ta };

/** Fills `{name}` placeholders; unknown placeholders stay visible so mistakes are obvious in review. */
export function format(template: string, vars?: Vars): string {
  if (!vars) return template;
  return template.replace(/\{(\w+)\}/g, (m, k: string) => (k in vars ? String(vars[k]) : m));
}

/** Pure lookup: the locale's line, else English, else the key itself. */
export function translate(locale: Locale, key: StringKey, vars?: Vars): string {
  return format(DICTS[locale][key] ?? en[key] ?? key, vars);
}

export function useLocale(): Locale {
  return usePrefs((s) => s.locale);
}

export function useT(): (key: StringKey, vars?: Vars) => string {
  const locale = useLocale();
  return useCallback((key: StringKey, vars?: Vars) => translate(locale, key, vars), [locale]);
}

const present = (v: string | null | undefined): v is string => typeof v === 'string' && v.trim().length > 0;

/** Dish / category name in the active language — Tamil when the merchant wrote one, else English. */
export function localName(entity: { name: string; nameTa?: string | null }, locale: Locale): string {
  return locale === 'ta' && present(entity.nameTa) ? entity.nameTa.trim() : entity.name;
}

export function localDescription(entity: { description?: string | null; descriptionTa?: string | null }, locale: Locale): string {
  if (locale === 'ta' && present(entity.descriptionTa)) return entity.descriptionTa.trim();
  return entity.description ?? '';
}

/** Hook form of `localName` / `localDescription` for render code. */
export function useLocalised() {
  const locale = useLocale();
  return {
    locale,
    name: (e: { name: string; nameTa?: string | null }) => localName(e, locale),
    description: (e: { description?: string | null; descriptionTa?: string | null }) => localDescription(e, locale),
  };
}
