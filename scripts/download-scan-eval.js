#!/usr/bin/env node
// Downloads the labels (not the images) of a public, synthetic prescription dataset from Hugging Face
// to scan-eval-data/ (gitignored), for `npm run eval:scan`, which measures the prescription parser.
//
// Dataset: chinmays18/medical-prescription-dataset ("synthetic handwritten medical prescriptions",
// 1,000 images with text labels). The dataset card states no license, so the files are only kept
// locally for testing and are never committed or shipped in the app.
// The labels contain made-up names (synthetic); nothing is sent anywhere.

const fs = require('fs');
const path = require('path');

const DATASET = 'chinmays18/medical-prescription-dataset';
const SPLIT = process.argv[2] || 'test';
const out = path.join(__dirname, '..', 'scan-eval-data', SPLIT);

async function main() {
  fs.mkdirSync(out, { recursive: true });
  const list = await fetch(`https://huggingface.co/api/datasets/${DATASET}/tree/main/${SPLIT}/annotations`);
  if (!list.ok) throw new Error(`listing failed: ${list.status}`);
  const files = (await list.json()).filter((f) => f.path.endsWith('.json'));
  let saved = 0;
  for (const f of files) {
    const target = path.join(out, path.basename(f.path));
    if (fs.existsSync(target)) continue;
    const res = await fetch(`https://huggingface.co/datasets/${DATASET}/resolve/main/${f.path}`);
    if (!res.ok) throw new Error(`download failed: ${res.status}`);
    fs.writeFileSync(target, await res.text());
    saved++;
  }
  console.log(`download-scan-eval: ${files.length} ${SPLIT} labels in scan-eval-data/${SPLIT} (${saved} new).`);
}

main().catch((e) => {
  console.error(`download-scan-eval: ${e.message}`);
  process.exit(1);
});
