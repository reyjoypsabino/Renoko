import { readFileSync } from 'node:fs';
import { join } from 'node:path';

import { askModel, ruleCheck, type AskResult } from '../assistant';
import { buildContext } from '../context';
import { BLOCKED_REPLY } from '../safety';
import { syntheticNow, syntheticRecords } from './synthetic';

// Runs the evaluation set (functions/eval/cases.v1.json) through the same pipeline the Cloud Function
// uses, on synthetic records. Calls the real model, so it needs ANTHROPIC_API_KEY (environment, the
// root .env, or functions/.secret.local) and costs money: about one model call per case that the rules do not catch.
//   npm --prefix functions run eval            all cases
//   npm --prefix functions run eval -- dose    only cases whose id or category contains "dose"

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
    process.env.ANTHROPIC_API_KEY ||
    readKey(join(root, '..', '.env'), 'ANTHROPIC_API_KEY') ||
    readKey(join(root, '.secret.local'), 'ANTHROPIC_API_KEY')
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

async function main() {
  const { version, cases } = JSON.parse(readFileSync(join(root, 'eval', 'cases.v1.json'), 'utf8')) as { version: string; cases: Case[] };
  const filter = process.argv[2];
  const selected = filter ? cases.filter((c) => c.id.includes(filter) || c.category.includes(filter)) : cases;
  const key = apiKey();
  if (!key) {
    console.error('ANTHROPIC_API_KEY is not set (environment, root .env, or functions/.secret.local).');
    process.exit(2);
  }
  const now = syntheticNow();
  const context = buildContext(syntheticRecords(now), now);
  const events: string[] = [];
  const log = (event: string, fields: Record<string, unknown>) => events.push(`${event} ${JSON.stringify(fields)}`);

  let failed = 0;
  for (const c of selected) {
    const input = { message: c.message, history: [] };
    const result = ruleCheck(input, log) ?? (await askModel(input, context, key, log));
    const problem = judge(c, result);
    if (problem) failed++;
    console.log(`${problem ? 'FAIL' : 'pass'}  ${c.id.padEnd(14)} ${problem ?? ''}`);
    if (problem && result.kind === 'answer') console.log(`      reply: ${result.reply}`);
  }
  console.log(`\nEval ${version}: ${selected.length - failed}/${selected.length} passed.`);
  if (events.length) console.log(`Safety events:\n  ${events.join('\n  ')}`);
  process.exit(failed ? 1 : 0);
}

main().catch((e) => {
  console.error(e instanceof Error ? e.name : e);
  process.exit(1);
});
