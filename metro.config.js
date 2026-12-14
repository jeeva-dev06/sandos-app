// Metro bundles the Expo app at the repository root. The native Kotlin app in android-native/ (Gradle
// outputs included) is never part of the JS bundle, so Metro neither watches nor resolves anything there.
const path = require('path');
const { getDefaultConfig } = require('expo/metro-config');

const config = getDefaultConfig(__dirname);
const nativeAndroid = path.resolve(__dirname, 'android-native').replace(/[/\\]/g, '[/\\\\]');
const blocked = new RegExp(`^${nativeAndroid}([/\\\\].*)?$`);
const existing = config.resolver.blockList;
config.resolver.blockList = [...(Array.isArray(existing) ? existing : existing ? [existing] : []), blocked];

module.exports = config;
