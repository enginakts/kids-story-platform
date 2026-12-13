/* Test ortamında yerel (native) modüllerin taklitleri. */
/* eslint-env jest */

jest.mock('react-native-keychain', () => {
  let stored = false;
  return {
    getGenericPassword: jest.fn(async () => stored),
    setGenericPassword: jest.fn(async (username, password) => {
      stored = { username, password };
      return true;
    }),
    resetGenericPassword: jest.fn(async () => {
      stored = false;
      return true;
    }),
  };
});

jest.mock('react-native-safe-area-context', () => require('react-native-safe-area-context/jest/mock').default);
