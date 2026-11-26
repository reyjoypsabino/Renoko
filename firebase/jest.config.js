// Security-rules tests. They run in Node against the Firestore emulator (npm run test:rules),
// separately from the app's jest-expo unit tests.
module.exports = {
  rootDir: '..',
  roots: ['<rootDir>/firebase/tests'],
  testEnvironment: 'node',
  transform: { '^.+\.ts$': ['babel-jest', { presets: ['babel-preset-expo'] }] },
  testTimeout: 20000,
};
