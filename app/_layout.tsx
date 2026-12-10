import { useEffect, useState } from 'react';
import { View } from 'react-native';
import * as Linking from 'expo-linking';
import { GestureHandlerRootView } from 'react-native-gesture-handler';
import { SafeAreaProvider } from 'react-native-safe-area-context';
import { QueryClientProvider } from '@tanstack/react-query';
import { DarkTheme, DefaultTheme, Stack, ThemeProvider as NavThemeProvider } from 'expo-router';
import * as SplashScreen from 'expo-splash-screen';
import { StatusBar } from 'expo-status-bar';
import { useFonts } from 'expo-font';
// Per-weight imports keep unused italic faces out of the bundle.
import { PlusJakartaSans_400Regular } from '@expo-google-fonts/plus-jakarta-sans/400Regular';
import { PlusJakartaSans_500Medium } from '@expo-google-fonts/plus-jakarta-sans/500Medium';
import { PlusJakartaSans_600SemiBold } from '@expo-google-fonts/plus-jakarta-sans/600SemiBold';
import { PlusJakartaSans_700Bold } from '@expo-google-fonts/plus-jakarta-sans/700Bold';
import { PlusJakartaSans_800ExtraBold } from '@expo-google-fonts/plus-jakarta-sans/800ExtraBold';
import { queryClient } from '@/api/queryClient';
import { sessionEnded } from '@/auth/events';
import { useServerConfig } from '@/config/serverUrl';
import { hydrateCatalogCache } from '@/hooks/catalogCache';
import { useLiveOrders } from '@/hooks/useLiveOrders';
import { waitForHydration } from '@/lib/hydration';
import { useBanner } from '@/store/banner';
import { useCart } from '@/store/cart';
import { useCheckoutExtras } from '@/store/checkoutExtras';
import { useGroupSeat } from '@/store/group';
import { usePrefs } from '@/store/prefs';
import { useSession } from '@/store/session';
import { ThemeProvider, useTheme } from '@/theme/ThemeProvider';
import { ToastHost } from '@/components/ui/ToastHost';
import { InAppBanner } from '@/components/notifications/InAppBanner';
import { PushBridge } from '@/components/notifications/PushBridge';
import { AppGate } from '@/components/AppGate';
import { handleDeepLinkUrl } from '@/lib/deepLinks';

void SplashScreen.preventAutoHideAsync().catch(() => undefined);

const PRIVATE_QUERIES = [
  ['orders'],
  ['order'],
  ['favorites'],
  ['addresses'],
  ['me'],
  ['notifications'],
  ['rewards'],
  ['savedCreations'],
  ['wallet'],
  ['plans'],
  ['chat'],
  ['support'],
  ['groupCart'],
];

async function boot(): Promise<void> {
  await Promise.all([useServerConfig.getState().hydrate(), waitForHydration(usePrefs), waitForHydration(useCart)]);
  // Instant cold start: last catalog is in memory before the first frame.
  await hydrateCatalogCache(usePrefs.getState().storeCode);
  await useSession.getState().bootstrap();
}

function LiveOrdersBridge() {
  useLiveOrders();
  return null;
}

function Navigator() {
  const { colors, scheme } = useTheme();
  const base = scheme === 'dark' ? DarkTheme : DefaultTheme;
  const navTheme = {
    ...base,
    colors: { ...base.colors, background: colors.canvas, card: colors.card, text: colors.ink, border: colors.hairline, primary: colors.accent },
  };
  return (
    <NavThemeProvider value={navTheme}>
      <StatusBar style={scheme === 'dark' ? 'light' : 'dark'} />
      <View style={{ flex: 1, backgroundColor: colors.canvas }}>
        <Stack screenOptions={{ headerShown: false, contentStyle: { backgroundColor: colors.canvas } }}>
          <Stack.Screen name="(tabs)" />
          <Stack.Screen name="search" options={{ animation: 'fade_from_bottom' }} />
          <Stack.Screen name="checkout" />
          <Stack.Screen name="tracker/[id]" />
          <Stack.Screen name="addresses" />
          <Stack.Screen name="notifications" />
          <Stack.Screen name="rewards" />
          <Stack.Screen name="group/[code]" />
          <Stack.Screen name="wallet" />
          <Stack.Screen name="pass" />
          <Stack.Screen name="passport" />
          <Stack.Screen name="auth" options={{ presentation: 'modal', animation: 'slide_from_bottom' }} />
        </Stack>
        <ToastHost />
        <InAppBanner />
        <LiveOrdersBridge />
        <PushBridge />
      </View>
    </NavThemeProvider>
  );
}

export default function RootLayout() {
  const [fontsLoaded, fontError] = useFonts({
    PlusJakartaSans_400Regular,
    PlusJakartaSans_500Medium,
    PlusJakartaSans_600SemiBold,
    PlusJakartaSans_700Bold,
    PlusJakartaSans_800ExtraBold,
  });
  const [booted, setBooted] = useState(false);

  useEffect(() => {
    boot().finally(() => setBooted(true));

    // Handle initial deep link
    void Linking.getInitialURL().then((url) => {
      if (url) handleDeepLinkUrl(url);
    });

    // Handle background / foreground deep links
    const subscription = Linking.addEventListener('url', (event) => {
      if (event.url) handleDeepLinkUrl(event.url);
    });

    return () => {
      subscription.remove();
      for (const key of PRIVATE_QUERIES) queryClient.removeQueries({ queryKey: key });
      useCart.getState().setRedeemPoints(false);
      useBanner.getState().hide();
      useGroupSeat.getState().leave();
      useCheckoutExtras.getState().reset();
    };
  }, []);

  const ready = booted && (fontsLoaded || !!fontError);
  useEffect(() => {
    if (ready) void SplashScreen.hideAsync().catch(() => undefined);
  }, [ready]);

  if (!ready) return null;

  return (
    <GestureHandlerRootView style={{ flex: 1 }}>
      <SafeAreaProvider>
        <QueryClientProvider client={queryClient}>
          <ThemeProvider>
            <AppGate>
              <Navigator />
            </AppGate>
          </ThemeProvider>
        </QueryClientProvider>
      </SafeAreaProvider>
    </GestureHandlerRootView>
  );
}
