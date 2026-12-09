/* eslint-disable no-undef */
// Fail any test that emits console warnings or errors, keeping the suite noise-free.
const originalError = console.error;
const originalWarn = console.warn;

beforeEach(() => {
  console.error = (...args) => {
    originalError(...args);
    throw new Error(`console.error called: ${String(args[0])}`);
  };
  console.warn = (...args) => {
    originalWarn(...args);
    throw new Error(`console.warn called: ${String(args[0])}`);
  };
});

afterEach(() => {
  console.error = originalError;
  console.warn = originalWarn;
});

// React Query batches observer notifications on a timer; run them inline so
// every cache update lands inside RNTL's act() scope.
const { notifyManager } = require('@tanstack/react-query');
notifyManager.setScheduler((cb) => cb());
