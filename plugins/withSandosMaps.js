/**
 * Links react-native-maps, with the Google Maps SDK only when a key was supplied at build time.
 *
 * The key is read from `ios.config.googleMapsApiKey` / `android.config.googleMaps.apiKey`, which app.config.ts
 * fills from the GOOGLE_MAPS_API_KEY environment variable (EAS secret) and which Expo strips from the public
 * manifest. Passing it as plugin props instead would publish the whole key in the app's manifest.
 */
const maps = require('react-native-maps/app.plugin.js');

const withMaps = maps.default || maps;

module.exports = function withSandosMaps(config) {
  const ios = (config.ios && config.ios.config && config.ios.config.googleMapsApiKey) || '';
  const android =
    (config.android && config.android.config && config.android.config.googleMaps && config.android.config.googleMaps.apiKey) || '';
  const props = {};
  if (ios) props.iosGoogleMapsApiKey = ios;
  if (android) props.androidGoogleMapsApiKey = android;
  return withMaps(config, props);
};
