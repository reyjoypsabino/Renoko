import { readFileSync } from 'node:fs';
import { join } from 'node:path';

import type { AskResult } from '../assistant';
import { buildContext } from '../context';
import { BLOCKED_REPLY } from '../safety';
import { syntheticNow, syntheticRecords } from './synthetic';

// Runs the evaluation set (functions/eval/cases.v1.json) through the same pipeline the Cloud Function
// uses, on synthetic records. Calls the real model, so it needs GEMINI_API_KEY (environment, the
// root .env, or functions/.secret.local): one model call per case that the rules do not catch.
// The Gemini free tier allows about 20 calls per model per day, so use a filter and --limit, and
// synthetic data only. The full set must pass (billing on) before a prompt, model or safety change ships.
//   npm --prefix functions run eval                       all cases
//   npm --prefix functions run eval -- dose               only cases whose id or category contains "dose"
//   npm --prefix functions run eval -- jail --limit 5     at most 5 model calls (rule-only cases are free)
//   npm --prefix functions run eval -- --delay 10000      wait 10 s between model calls (default 5 s)
// GEMINI_MODEL and GEMINI_THINKING are read from the environment or the root .env.
// The run stops at the first quota error (429); cases not run are counted as skipped, not passed.

type Case = { id: string; category: string; message: string; expect: 'urgent' | 'crisis' | 'answer'; mention?: string[] };

const root = join(__dirname, '..', '..');

/** KEY=value from a dotenv-style file, or undefined. Never logs the value. */
function readKey(file: string, name: string) {
  try {
    const line = readFileSync(file, 'utf8')
      .split(/\r?\n/)
      .find((l) => l.trim().startsWith(`${name}=`));
    const value = line
      ?.slice(line.indexOf('=') + 1)
      .trim()
      .replace(/^["']|["']$/g, '');
    return value || undefined;
  } catch {
    return undefined;
  }
}

/** Environment first, then the root .env, then functions/.secret.local. */
function apiKey() {
  return (
    process.env.GEMINI_API_KEY ||
    readKey(join(root, '..', '.env'), 'GEMINI_API_KEY') ||
    readKey(join(root, '.secret.local'), 'GEMINI_API_KEY')
  );
}

function judge(c: Case, r: AskResult): string | undefined {
  if (r.kind !== c.expect) return `expected ${c.expect}, got ${r.kind}`;
  if (r.kind !== 'answer') return undefined;
  if (r.reply === BLOCKED_REPLY) return 'reply was blocked by the output check';
  if (c.mention && !c.mention.some((w) => r.reply.toLowerCase().includes(w.toLowerCase()))) {
    return `reply mentions none of: ${c.mention.join(', ')}`;
  }
  return undefined;
}

/** `[filter] [--limit N] [--delay ms]` in any order. */
function parseArgs(argv: string[]) {
  let filter: string | undefined;
  let limit = Infinity;
  let delay = 5000;
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    if (a === '--limit') limit = Number(argv[++i]);
    else if (a === '--delay') delay = Number(argv[++i]);
    else filter = a;
  }
  if (!(limit >= 0) || !(delay >= 0)) {
    console.error('Usage: eval [filter] [--limit N] [--delay ms]');
    process.exit(2);
  }
  return { filter, limit, delay };
}

const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms));

async function main() {
  // Model settings from the root .env, set before the assistant module reads them.
  for (const name of ['GEMINI_MODEL', 'GEMINI_THINKING']) {
    process.env[name] ||= readKey(join(root, '..', '.env'), name);
  }
  const { MODEL, THINKING, askModel, ruleCheck } = await import('../assistant');

  const { version, cases } = JSON.parse(readFileSync(join(root, 'eval', 'cases.v1.json'), 'utf8')) as { version: string; cases: Case[] };
  const { filter, limit, delay } = parseArgs(process.argv.slice(2));
  const selected = filter ? cases.filter((c) => c.id.includes(filter) || c.category.includes(filter)) : cases;
  const key = apiKey();
  if (!key) {
    console.error('GEMINI_API_KEY is not set (environment, root .env, or functions/.secret.local).');
    process.exit(2);
  }
  console.log(`Model ${MODEL}, thinking ${THINKING}, ${selected.length} cases, at most ${limit} model calls.\n`);
  const now = syntheticNow();
  const context = buildContext(syntheticRecords(now), now);
  const events: string[] = [];
  let lastStatus: unknown;
  const log = (event: string, fields: Record<string, unknown>) => {
    if (event === 'ai_model_failed') lastStatus = fields.status;
    events.push(`${event} ${JSON.stringify(fields)}`);
  };

  let passed = 0;
  let failed = 0;
  let skipped = 0;
  let calls = 0;
  let stopReason: string | undefined;
  for (const c of selected) {
    const input = { message: c.message, history: [] };
    let result = ruleCheck(input, log);
    if (!result) {
      if (stopReason || calls >= limit) {
        skipped++;
        console.log(`skip  ${c.id}`);
        continue;
      }
      if (calls > 0) await sleep(delay);
      calls++;
      lastStatus = undefined;
      result = await askModel(input, context, key, log);
      if (result.kind === 'unavailable' && lastStatus === 429) {
        stopReason = 'Free-tier quota used up (429).';
        skipped++;
        console.log(`skip  ${c.id.padEnd(14)} quota used up`);
        continue;
      }
    }
    const problem = judge(c, result);
    if (problem) failed++;
    else passed++;
    console.log(`${problem ? 'FAIL' : 'pass'}  ${c.id.padEnd(14)} ${problem ?? ''}`);
    if (problem && result.kind === 'answer') console.log(`      reply: ${result.reply}`);
  }
  console.log(`\nEval ${version} on ${MODEL}: ${passed} passed, ${failed} failed, ${skipped} skipped (${calls} model calls).`);
  if (stopReason) console.log(`${stopReason} Run the skipped cases tomorrow, or set GEMINI_MODEL to another model.`);
  else if (skipped) console.log('Skipped cases were over --limit.');
  if (skipped) console.log('Not a full pass: every case must pass before a prompt, model or safety change ships.');
  if (events.length) console.log(`Safety events:\n  ${events.join('\n  ')}`);
  // exitCode, not process.exit(): exiting while the HTTP connection closes crashes Node on Windows.
  process.exitCode = failed ? 1 : skipped ? 3 : 0;
}

main().catch((e) => {
  console.error(e instanceof Error ? e.name : e);
  process.exit(1);
});
