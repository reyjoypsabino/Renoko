/// <reference types="node" />
// Node-only test file (reads downloaded labels from disk); never bundled into the app.
import { describe, expect, it } from '@jest/globals';
import fs from 'fs';
import path from 'path';

import { parsePrescription } from './prescription-parser';

// Measures the parser on a public synthetic dataset (see scripts/download-scan-eval.js).
// Runs only when the labels were downloaded: `npm run eval:scan`.
//
// The labels are the text written on each prescription image, so this measures the parser, not the
// phone's OCR. Each label is turned into lines the way OCR returns them ("key: value" per line).

const dir = path.join(__dirname, '..', '..', '..', 'scan-eval-data', 'test');
const files = fs.existsSync(dir) ? fs.readdirSync(dir).filter((f) => f.endsWith('.json')) : [];

type Expected = { name: string; strength: string; food: 'with' | 'without' | 'any'; times?: string[]; asNeeded: boolean };

/** What each instruction in this dataset means for the schedule (undefined: not a schedule). */
const TIMES: [RegExp, string[]][] = [
  [/every 8 hours/i, ['08:00', '14:00', '20:00']],
  [/every 12 hours|twice daily/i, ['08:00', '20:00']],
  [/once daily/i, ['08:00']],
  [/at bedtime/i, ['21:00']],
];

function toCase(groundTruth: string) {
  const text = groundTruth.replace(/<\/?s(_ocr)?>/g, '').trim();
  const meds = /medications:\s*(.*?)\s*signature:/.exec(text)?.[1] ?? '';
  const items = meds
    .split(/\s+-\s+|^-\s+/)
    .map((s) => s.trim())
    .filter(Boolean);
  const expected: Expected[] = [];
  for (let i = 0; i < items.length; i += 2) {
    const m = /^(.*?)\s+(\d+(?:\.\d+)?)\s*(mg|mcg|g|ml)$/i.exec(items[i]);
    if (!m) continue;
    const how = items[i + 1] ?? '';
    expected.push({
      name: m[1],
      strength: `${m[2]} ${m[3].toLowerCase()}`,
      food: /after|with food/i.test(how) ? 'with' : /before/i.test(how) ? 'without' : 'any',
      times: TIMES.find(([re]) => re.test(how))?.[1],
      asNeeded: /as needed/i.test(how),
    });
  }
  // OCR-style lines: each field on its own line, then each medicine item on its own line.
  const header = text.replace(/medications:.*$/, '');
  const lines = [
    ...header.split(/\s(?=[a-z_]+:\s)/).map((s) => s.replace(/^[a-z_]+:\s*/, (k) => `${k.replace('_', ' ')}`)),
    'Rx',
    ...items,
    /signature:\s*(.*)$/.exec(text)?.[1] ?? '',
  ];
  return { lines, expected };
}

(files.length ? describe : describe.skip)(`parser on synthetic dataset (${files.length} prescriptions)`, () => {
  it('finds the medicines with the right name, strength and food rule', () => {
    let expectedCount = 0;
    let found = 0;
    let exact = 0;
    let foodRight = 0;
    let scheduled = 0;
    let timesRight = 0;
    let asNeededRight = 0;
    let asNeededCount = 0;
    let extra = 0;
    for (const f of files) {
      const { ground_truth } = JSON.parse(fs.readFileSync(path.join(dir, f), 'utf8')) as { ground_truth: string };
      const { lines, expected } = toCase(ground_truth);
      const got = parsePrescription(lines).medicines;
      expectedCount += expected.length;
      extra += Math.max(0, got.length - expected.length);
      for (const e of expected) {
        const match = got.find((g) => g.name.toLowerCase() === e.name.toLowerCase());
        if (!match) continue;
        found++;
        if (match.strength === e.strength) exact++;
        if (match.food === e.food) foodRight++;
        if (e.times) {
          scheduled++;
          if (match.times.join() === e.times.join()) timesRight++;
        }
        if (e.asNeeded) {
          asNeededCount++;
          if (match.asNeeded && match.times.length === 0) asNeededRight++;
        }
      }
    }
    const pct = (n: number) => Math.round((100 * n) / Math.max(expectedCount, 1));
    console.log(
      `Scan parser eval: ${files.length} prescriptions, ${expectedCount} medicines. ` +
        `Found ${pct(found)}%, name+strength right ${pct(exact)}%, food rule right ${pct(foodRight)}%, ` +
        `times right ${Math.round((100 * timesRight) / scheduled)}% of ${scheduled} with a schedule, ` +
        `"as needed" kept without times ${asNeededRight}/${asNeededCount}, extra (wrong) medicines: ${extra}.`,
    );
    // Bars for this synthetic set; raise them as the parser improves.
    expect(found / expectedCount).toBeGreaterThanOrEqual(0.95);
    expect(exact / expectedCount).toBeGreaterThanOrEqual(0.95);
    expect(foodRight / expectedCount).toBeGreaterThanOrEqual(0.95);
    expect(timesRight / scheduled).toBeGreaterThanOrEqual(0.95);
    expect(asNeededRight).toBe(asNeededCount);
    expect(extra).toBe(0);
  });
});
