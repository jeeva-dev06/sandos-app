/* eslint-disable no-undef */
// Deterministic mocks for native modules so the suite never depends on device APIs.

jest.mock('@react-native-async-storage/async-storage', () =>
  require('@react-native-async-storage/async-storage/jest/async-storage-mock'),
);

jest.mock('expo-secure-store', () => {
  const store = new Map();
  return {
    __store: store,
    WHEN_UNLOCKED_THIS_DEVICE_ONLY: 'WHEN_UNLOCKED_THIS_DEVICE_ONLY',
    getItemAsync: jest.fn(async (key) => (store.has(key) ? store.get(key) : null)),
    setItemAsync: jest.fn(async (key, value) => {
      store.set(key, value);
    }),
    deleteItemAsync: jest.fn(async (key) => {
      store.delete(key);
    }),
    isAvailableAsync: jest.fn(async () => true),
  };
});

jest.mock('expo-haptics', () => ({
  impactAsync: jest.fn(async () => undefined),
  notificationAsync: jest.fn(async () => undefined),
  selectionAsync: jest.fn(async () => undefined),
  ImpactFeedbackStyle: { Light: 'light', Medium: 'medium', Heavy: 'heavy', Soft: 'soft', Rigid: 'rigid' },
  NotificationFeedbackType: { Success: 'success', Warning: 'warning', Error: 'error' },
}));

// Push: permission + token are steerable per test through the exported jest.fn()s.
jest.mock('expo-notifications', () => {
  const listeners = { received: [], response: [] };
  const sub = (list, fn) => {
    list.push(fn);
    return { remove: () => list.splice(list.indexOf(fn), 1) };
  };
  return {
    __listeners: listeners,
    AndroidImportance: { HIGH: 4, DEFAULT: 3 },
    setNotificationHandler: jest.fn(),
    setNotificationChannelAsync: jest.fn(async () => null),
    getPermissionsAsync: jest.fn(async () => ({ granted: false, status: 'undetermined', canAskAgain: true })),
    requestPermissionsAsync: jest.fn(async () => ({ granted: true, status: 'granted', canAskAgain: true })),
    getExpoPushTokenAsync: jest.fn(async () => ({ type: 'expo', data: 'ExponentPushToken[test-device]' })),
    getLastNotificationResponseAsync: jest.fn(async () => null),
    addNotificationReceivedListener: jest.fn((fn) => sub(listeners.received, fn)),
    addNotificationResponseReceivedListener: jest.fn((fn) => sub(listeners.response, fn)),
    scheduleNotificationAsync: jest.fn(async () => 'id'),
    dismissNotificationAsync: jest.fn(async () => undefined),
    cancelScheduledNotificationAsync: jest.fn(async () => undefined),
  };
});

// v2.0 native capabilities — deterministic, steerable through the exported jest.fn()s.
jest.mock('expo-location', () => ({
  Accuracy: { High: 4, Balanced: 3 },
  requestForegroundPermissionsAsync: jest.fn(async () => ({ status: 'granted', granted: true })),
  hasServicesEnabledAsync: jest.fn(async () => true),
  getCurrentPositionAsync: jest.fn(async () => ({ coords: { latitude: 13.0826812, longitude: 80.2707184, accuracy: 12 } })),
  reverseGeocodeAsync: jest.fn(async () => [
    { name: '12 Gandhi Street', street: 'Gandhi Street', city: 'Chennai', postalCode: '600040', subregion: null, district: null },
  ]),
}));

jest.mock('expo-image-picker', () => ({
  requestCameraPermissionsAsync: jest.fn(async () => ({ granted: true })),
  requestMediaLibraryPermissionsAsync: jest.fn(async () => ({ granted: true })),
  launchCameraAsync: jest.fn(async () => ({ canceled: false, assets: [{ uri: 'file:///cache/gate.jpg', mimeType: 'image/jpeg', fileName: 'gate.jpg' }] })),
  launchImageLibraryAsync: jest.fn(async () => ({ canceled: false, assets: [{ uri: 'file:///cache/dish.jpg', mimeType: 'image/jpeg', fileName: 'dish.jpg' }] })),
}));

jest.mock('expo-camera', () => {
  const { View } = require('react-native');
  return {
    CameraView: (props) => require('react').createElement(View, { testID: 'camera-view', ...props }),
    requestCameraPermissionsAsync: jest.fn(async () => ({ granted: true })),
    useCameraPermissions: jest.fn(() => [{ granted: true }, jest.fn(async () => ({ granted: true }))]),
  };
});

jest.mock('expo-file-system', () => {
  class File {
    constructor(dir, name) {
      this.uri = `file:///cache/${name}`;
    }
  }
  File.downloadFileAsync = jest.fn(async (_url, target) => target);
  return { File, Paths: { cache: { uri: 'file:///cache/' } } };
});

jest.mock('expo-sharing', () => ({
  isAvailableAsync: jest.fn(async () => true),
  shareAsync: jest.fn(async () => undefined),
}));

jest.mock('expo-device', () => ({ isDevice: true }));

jest.mock('expo-clipboard', () => ({ setStringAsync: jest.fn(async () => true) }));

jest.mock('expo-crypto', () => {
  let n = 0;
  return {
    randomUUID: jest.fn(() => {
      n += 1;
      const hex = n.toString(16).padStart(12, '0');
      return `00000000-0000-4000-8000-${hex}`;
    }),
  };
});

jest.mock('expo-image', () => {
  const { View } = require('react-native');
  return { Image: View };
});

jest.mock('react-native-reanimated', () => require('react-native-reanimated/mock'));

jest.mock('react-native-safe-area-context', () => require('react-native-safe-area-context/jest/mock').default);

jest.mock('expo-router', () => {
  const router = {
    push: jest.fn(),
    replace: jest.fn(),
    navigate: jest.fn(),
    back: jest.fn(),
    canGoBack: jest.fn(() => true),
    dismissAll: jest.fn(),
  };
  return {
    router,
    useRouter: () => router,
    useLocalSearchParams: jest.fn(() => ({})),
    Link: ({ children }) => children,
    Stack: { Screen: () => null },
  };
});

// v3.3.1 maps, WebView checkout and Razorpay: render as plain views so screens mount in tests.
jest.mock('react-native-maps', () => {
  const React = require('react');
  const { View } = require('react-native');
  const MapView = React.forwardRef((props, ref) => {
    React.useImperativeHandle(ref, () => ({ animateToRegion: jest.fn(), fitToCoordinates: jest.fn() }));
    const { children, onPanDrag, onRegionChangeComplete, initialRegion } = props;
    return React.createElement(
      View,
      { testID: props.testID ?? 'map-view', accessibilityLabel: `provider:${props.provider ?? 'default'}`, onPanDrag, onRegionChangeComplete, initialRegion },
      children,
    );
  });
  // Leaves keep the props a test may read (where a marker is, how it is turned, which line is drawn).
  const leaf = (name) => (props) =>
    React.createElement(
      View,
      { testID: props.testID ?? name, coordinate: props.coordinate, coordinates: props.coordinates, rotation: props.rotation, flat: props.flat, strokeColor: props.strokeColor },
      props.children,
    );
  return {
    __esModule: true,
    default: MapView,
    Marker: leaf('map-marker'),
    Polyline: leaf('map-polyline'),
    Circle: leaf('map-circle'),
    PROVIDER_GOOGLE: 'google',
    PROVIDER_DEFAULT: undefined,
  };
});

jest.mock('react-native-webview', () => {
  const React = require('react');
  const { View } = require('react-native');
  const WebView = (props) => React.createElement(View, { testID: props.testID ?? 'webview' });
  return { __esModule: true, default: WebView, WebView };
});

jest.mock('react-native-razorpay', () => ({ __esModule: true, default: { open: jest.fn() } }), { virtual: false });
