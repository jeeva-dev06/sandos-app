import { useCallback } from 'react';
import { usePrefs, type Locale } from '@/store/prefs';
import { type StringKey } from './strings';
import { translate, type Tr, type Vars } from './translate';

export type { Locale, StringKey, Tr, Vars };
export { format, tEn, translate } from './translate';

export function useLocale(): Locale {
  return usePrefs((s) => s.locale);
}

export function useT(): Tr {
  const locale = useLocale();
  return useCallback((key: StringKey, vars?: Vars) => translate(locale, key, vars), [locale]);
}

/** The active language read once, for stores, toasts and callbacks outside render. */
export const tNow: Tr = (key, vars) => translate(usePrefs.getState().locale, key, vars);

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
