import fs from 'node:fs';
import path from 'node:path';

import type { ConfigContext, ExpoConfig } from 'expo/config';

// Picks the Firebase project per build. app.json holds the shared config and the placeholder
// project "demo-renoko" (emulators only). A test or release build sets GOOGLE_SERVICES_JSON to the
// real project's google-services.json (an EAS "file" environment variable, or a local path), and the
// email sign-in link domain follows that project. These files are app config, not secrets.
const DEFAULT_GOOGLE_SERVICES = './firebase/config/google-services.json';
const DEFAULT_FIRESTORE_DATABASE_ID = 'ai-studio-android-renoko-c31c69b6-58ab-47b1-b032-aa2231b94811';

type GoogleServicesJson = {
  project_info?: { project_id?: string };
  client?: {
    oauth_client?: { client_id?: string; client_type?: number }[];
  }[];
};

function readGoogleServices(file: string): { projectId: string; webClientId?: string } {
  const json = JSON.parse(fs.readFileSync(path.resolve(file), 'utf8')) as GoogleServicesJson;
  const projectId = json.project_info?.project_id;
  if (!projectId) throw new Error(`No project_info.project_id in ${file}`);
  const webClientId = json.client
    ?.flatMap((c) => c.oauth_client ?? [])
    .find((o) => o.client_type === 3 && o.client_id)?.client_id;
  return { projectId, webClientId };
}

export default ({ config }: ConfigContext): ExpoConfig => {
  const googleServicesFile = process.env.GOOGLE_SERVICES_JSON || DEFAULT_GOOGLE_SERVICES;
  const { projectId, webClientId } = readGoogleServices(googleServicesFile);
  const authDomain = `${projectId}.firebaseapp.com`;

  if (process.env.EXPO_PUBLIC_TEST_BUILD === '1' && projectId.startsWith('demo-')) {
    throw new Error('Test build needs the real dev project: set GOOGLE_SERVICES_JSON (see docs/test-release.md).');
  }

  const android = config.android ?? {};
  const existingExtra = (config.extra ?? {}) as Record<string, unknown>;
  const existingFirebase = (existingExtra.firebase ?? {}) as Record<string, unknown>;
  const firestoreDatabaseId =
    process.env.EXPO_PUBLIC_FIRESTORE_DATABASE_ID ||
    (typeof existingFirebase.firestoreDatabaseId === 'string' ? existingFirebase.firestoreDatabaseId : undefined) ||
    DEFAULT_FIRESTORE_DATABASE_ID;
  const googleWebClientId = process.env.EXPO_PUBLIC_GOOGLE_WEB_CLIENT_ID || webClientId;

  return {
    ...(config as ExpoConfig),
    ios: {
      ...config.ios,
      associatedDomains: [`applinks:${authDomain}`],
    },
    android: {
      ...android,
      googleServicesFile,
      intentFilters: (android.intentFilters ?? []).map((filter) => ({
        ...filter,
        data: (Array.isArray(filter.data) ? filter.data : filter.data ? [filter.data] : []).map((d) =>
          d.host?.endsWith('.firebaseapp.com') ? { ...d, host: authDomain } : d,
        ),
      })),
    },
    extra: {
      ...existingExtra,
      firebase: {
        ...existingFirebase,
        firestoreDatabaseId,
        ...(googleWebClientId ? { googleWebClientId } : {}),
      },
    },
  };
};
