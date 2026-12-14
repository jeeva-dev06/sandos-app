/** @type {import('jest').Config} */
module.exports = {
  preset: 'jest-expo',
  resolver: 'react-native-reanimated/jest/resolver',
  setupFiles: ['<rootDir>/jest/setup.js'],
  setupFilesAfterEnv: ['<rootDir>/jest/setupAfterEnv.js'],
  moduleNameMapper: {
    '^@/(.*)$': '<rootDir>/src/$1',
    '^lucide-react-native$': '<rootDir>/node_modules/lucide-react-native/dist/cjs/lucide-react-native.js',
  },
  testPathIgnorePatterns: ['/node_modules/', '<rootDir>/android-native/'],
  modulePathIgnorePatterns: ['<rootDir>/android-native/'],
  watchPathIgnorePatterns: ['<rootDir>/android-native/'],
  testMatch: ['<rootDir>/__tests__/**/*.test.ts?(x)'],
  transformIgnorePatterns: [
    'node_modules/(?!((jest-)?react-native|@react-native(-community)?|react-native-.*|expo(nent)?|@expo(nent)?/.*|@expo-google-fonts/.*|expo-.*|lucide-react-native|@tanstack/.*|zustand))',
  ],
  clearMocks: true,
};
