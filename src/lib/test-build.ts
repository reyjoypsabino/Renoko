/**
 * Test builds (EAS "preview" profile) go to the team before any BAA is signed, so testers must use
 * made-up details only. The notice is shown on the welcome screen.
 */
export const isTestBuild = process.env.EXPO_PUBLIC_TEST_BUILD === '1';

export const TEST_BUILD_NOTICE =
  'Test version. Use made-up details only. Do not enter your real health information.';
