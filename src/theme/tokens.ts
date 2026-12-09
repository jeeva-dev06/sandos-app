/**
 * Sandos design tokens — warm editorial light by default, polished espresso dark.
 * Every colour, space, radius and type style in the app resolves from here.
 */

export const palette = {
  ember: '#E8501A',
  emberPressed: '#C94112',
  peach: '#FFF2EC',
  veg: '#168A4B',
  nonVeg: '#C92A2A',
  amber: '#D97706',
  ink: '#141413',
  stone: '#6B6862',
  alabaster: '#FAF8F5',
  white: '#FFFFFF',
  hairline: '#ECE8E1',
  espresso: '#121110',
  espressoCard: '#1C1A18',
  espressoHairline: '#2C2926',
  offWhite: '#F7F4EF',
} as const;

export interface ColorScheme {
  canvas: string;
  card: string;
  cardSunken: string;
  hairline: string;
  ink: string;
  inkMuted: string;
  inkSubtle: string;
  inverseInk: string;
  accent: string;
  accentPressed: string;
  accentTint: string;
  onAccent: string;
  veg: string;
  vegTint: string;
  nonVeg: string;
  nonVegTint: string;
  amber: string;
  amberTint: string;
  success: string;
  successTint: string;
  danger: string;
  dangerTint: string;
  scrim: string;
  shimmerBase: string;
  shimmerHighlight: string;
  shadow: string;
}

export const lightColors: ColorScheme = {
  canvas: palette.alabaster,
  card: palette.white,
  cardSunken: '#F3F0EA',
  hairline: palette.hairline,
  ink: palette.ink,
  inkMuted: palette.stone,
  inkSubtle: '#9A968E',
  inverseInk: palette.offWhite,
  accent: palette.ember,
  accentPressed: palette.emberPressed,
  accentTint: palette.peach,
  onAccent: palette.white,
  veg: palette.veg,
  vegTint: '#E9F5EE',
  nonVeg: palette.nonVeg,
  nonVegTint: '#FBECEC',
  amber: palette.amber,
  amberTint: '#FDF3E3',
  success: palette.veg,
  successTint: '#E9F5EE',
  danger: palette.nonVeg,
  dangerTint: '#FBECEC',
  scrim: 'rgba(20,20,19,0.42)',
  shimmerBase: '#F0ECE5',
  shimmerHighlight: '#F9F7F3',
  shadow: '#5A3A22',
};

export const darkColors: ColorScheme = {
  canvas: palette.espresso,
  card: palette.espressoCard,
  cardSunken: '#171513',
  hairline: palette.espressoHairline,
  ink: palette.offWhite,
  inkMuted: '#ADA79E',
  inkSubtle: '#7D776F',
  inverseInk: palette.ink,
  accent: '#F0612C',
  accentPressed: palette.ember,
  accentTint: '#2E1C14',
  onAccent: palette.white,
  veg: '#34B26A',
  vegTint: '#14261B',
  nonVeg: '#E05252',
  nonVegTint: '#2B1616',
  amber: '#F59E0B',
  amberTint: '#2B2113',
  success: '#34B26A',
  successTint: '#14261B',
  danger: '#E05252',
  dangerTint: '#2B1616',
  scrim: 'rgba(0,0,0,0.6)',
  shimmerBase: '#221F1C',
  shimmerHighlight: '#2C2926',
  shadow: '#000000',
};

/** Strict 8pt grid (with 4/12/20 half-steps). */
export const space = {
  xxs: 4,
  xs: 8,
  sm: 12,
  md: 16,
  lg: 20,
  xl: 24,
  xxl: 32,
} as const;

export const radius = {
  sm: 8,
  md: 12,
  lg: 16,
  xl: 20,
  pill: 999,
} as const;

export const MIN_TAP = 48;

export const fonts = {
  regular: 'PlusJakartaSans_400Regular',
  medium: 'PlusJakartaSans_500Medium',
  semibold: 'PlusJakartaSans_600SemiBold',
  bold: 'PlusJakartaSans_700Bold',
  extrabold: 'PlusJakartaSans_800ExtraBold',
} as const;

export const type = {
  display: { fontFamily: fonts.extrabold, fontSize: 28, lineHeight: 34, letterSpacing: -0.6 },
  title: { fontFamily: fonts.bold, fontSize: 22, lineHeight: 28, letterSpacing: -0.4 },
  heading: { fontFamily: fonts.bold, fontSize: 17, lineHeight: 22, letterSpacing: -0.2 },
  subheading: { fontFamily: fonts.semibold, fontSize: 15, lineHeight: 20, letterSpacing: -0.1 },
  body: { fontFamily: fonts.regular, fontSize: 14, lineHeight: 20, letterSpacing: 0 },
  bodyStrong: { fontFamily: fonts.semibold, fontSize: 14, lineHeight: 20, letterSpacing: 0 },
  caption: { fontFamily: fonts.medium, fontSize: 12, lineHeight: 16, letterSpacing: 0.1 },
  micro: { fontFamily: fonts.bold, fontSize: 10, lineHeight: 12, letterSpacing: 0.8 },
  label: { fontFamily: fonts.bold, fontSize: 14, lineHeight: 18, letterSpacing: 0.2 },
} as const;

export type TypeVariant = keyof typeof type;

export const motion = {
  spring: { damping: 18, stiffness: 220, mass: 0.9 },
  springSoft: { damping: 22, stiffness: 160, mass: 1 },
  fast: 160,
  base: 240,
} as const;

/** Soft, warm ambient elevation — never a muddy drop shadow. */
export function elevation(colors: ColorScheme, level: 1 | 2 | 3 = 1) {
  const map = {
    1: { opacity: 0.06, radius: 12, y: 4, android: 2 },
    2: { opacity: 0.09, radius: 20, y: 8, android: 4 },
    3: { opacity: 0.14, radius: 28, y: 12, android: 8 },
  }[level];
  return {
    shadowColor: colors.shadow,
    shadowOpacity: map.opacity,
    shadowRadius: map.radius,
    shadowOffset: { width: 0, height: map.y },
    elevation: map.android,
  };
}

/** Applied to every price, counter and timer so digits never jitter. */
export const tabular = { fontVariant: ['tabular-nums'] as ('tabular-nums')[] };
