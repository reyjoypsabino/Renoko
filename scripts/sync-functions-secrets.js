#!/usr/bin/env node
// Copies server-only secrets from the root `.env` into `functions/.secret.local`, the file the
// Firebase Functions emulator reads for `defineSecret(...)` values. Runs before `npm run emulators`.
//
// - Only names without the EXPO_PUBLIC_ prefix are copied (those never go into the app).
// - Stops with an error if a value that looks like a secret has the EXPO_PUBLIC_ prefix, because
//   Expo would build it into the app where anyone can read it.
// - Model settings that are not secrets (CONFIG_NAMES) go to `functions/.env.local` instead, which the
//   emulator loads as plain environment variables.
// - Never prints values. All three files are gitignored.
// Production secrets are set with `firebase functions:secrets:set NAME`, not from this file.

const fs = require('fs');
const path = require('path');

const root = path.join(__dirname, '..');
const envPath = path.join(root, '.env');
const outPath = path.join(root, 'functions', '.secret.local');
const configPath = path.join(root, 'functions', '.env.local');

/** Plain settings read with process.env in the functions, not defineSecret. */
const CONFIG_NAMES = ['FIRESTORE_DATABASE_ID', 'GEMINI_MODEL', 'GEMINI_THINKING'];

/** Minimal .env parser: KEY=value lines, # comments, optional surrounding quotes. */
function parseEnv(text) {
  const out = {};
  for (const raw of text.split(/\r?\n/)) {
    const line = raw.trim();
    if (!line || line.startsWith('#')) continue;
    const eq = line.indexOf('=');
    if (eq < 1) continue;
    const key = line.slice(0, eq).trim();
    let value = line.slice(eq + 1).trim();
    if ((value.startsWith('"') && value.endsWith('"')) || (value.startsWith("'") && value.endsWith("'"))) {
      value = value.slice(1, -1);
    }
    out[key] = value;
  }
  return out;
}

const SECRET_NAME = /(SECRET|API_KEY|PRIVATE|PASSWORD|TOKEN)/i;
const SECRET_VALUE = /^(sk-|sk_|AIza.{30,}|-----BEGIN)/;

if (!fs.existsSync(envPath)) {
  console.log('sync-functions-secrets: no .env file (copy .env.example to .env). Skipping.');
  process.exit(0);
}

const env = parseEnv(fs.readFileSync(envPath, 'utf8'));

const leaked = Object.entries(env).filter(
  ([k, v]) => k.startsWith('EXPO_PUBLIC_') && v && (SECRET_NAME.test(k) || SECRET_VALUE.test(v)),
);
if (leaked.length) {
  console.error(
    `sync-functions-secrets: ${leaked.map(([k]) => k).join(', ')} looks like a secret but starts with EXPO_PUBLIC_, ` +
      'which builds it into the app. Remove the prefix and move it to the server secrets section of .env.',
  );
  process.exit(1);
}

const config = Object.entries(env).filter(([k, v]) => CONFIG_NAMES.includes(k) && v);
if (config.length) {
  fs.writeFileSync(
    configPath,
    '# Generated from the root .env by scripts/sync-functions-secrets.js. Do not edit; do not commit.\n' +
      config.map(([k, v]) => `${k}=${v}`).join('\n') +
      '\n',
  );
  console.log(`sync-functions-secrets: wrote ${config.map(([k]) => k).join(', ')} to functions/.env.local`);
} else if (fs.existsSync(configPath)) {
  fs.unlinkSync(configPath);
}

const secrets = Object.entries(env).filter(([k, v]) => !k.startsWith('EXPO_PUBLIC_') && !CONFIG_NAMES.includes(k) && v);
if (secrets.length === 0) {
  console.log('sync-functions-secrets: no server secrets set in .env. The assistant will answer "cannot answer right now".');
  process.exit(0);
}

const body =
  '# Generated from the root .env by scripts/sync-functions-secrets.js. Do not edit; do not commit.\n' +
  secrets.map(([k, v]) => `${k}=${v}`).join('\n') +
  '\n';
fs.writeFileSync(outPath, body, { mode: 0o600 });
console.log(`sync-functions-secrets: wrote ${secrets.map(([k]) => k).join(', ')} to functions/.secret.local`);
