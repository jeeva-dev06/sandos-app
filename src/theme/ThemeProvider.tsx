import { createContext, useContext, useMemo, type ReactNode } from 'react';
import { usePrefs } from '@/store/prefs';
import { darkColors, lightColors, type ColorScheme } from './tokens';

export interface Theme {
  scheme: 'light' | 'dark';
  colors: ColorScheme;
}

const ThemeContext = createContext<Theme>({ scheme: 'light', colors: lightColors });

export function ThemeProvider({ children }: { children: ReactNode }) {
  const pref = usePrefs((s) => s.theme);
  const value = useMemo<Theme>(
    () => ({ scheme: pref, colors: pref === 'dark' ? darkColors : lightColors }),
    [pref],
  );
  return <ThemeContext.Provider value={value}>{children}</ThemeContext.Provider>;
}

export const useTheme = (): Theme => useContext(ThemeContext);
export const useColors = (): ColorScheme => useContext(ThemeContext).colors;
