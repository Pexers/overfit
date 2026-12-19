#!/usr/bin/env node
/**
 * Overfit Exercise Image Engine — thin CLI orchestrator.
 *
 * Reads declarative JSON definitions from <definitionsDir>, dispatches each frame
 * to its registered scene module (full-body or close-up), rasterizes SVG -> PNG -> WebP
 * in parallel with bounded concurrency, and writes catalog.json.
 *
 * Usage: node generate.mjs [definitionsDir] [outDir]
 */

import { mkdirSync, readdirSync, readFileSync, rmSync, statSync, writeFileSync } from 'node:fs';
import { execFile } from 'node:child_process';
import { availableParallelism } from 'node:os';
import { join, resolve } from 'node:path';
import { promisify } from 'node:util';
import { BG, ID_RE, SIZE, VALID_CATEGORIES } from './lib/theme.mjs';
import { renderArrow } from './lib/arrows.mjs';
import { resolveScene } from './scenes/index.mjs';

const execFileAsync = promisify(execFile);

function renderFrameSvg(frame) {
  const scene = resolveScene(frame);
  const layers = [
    `<rect width="${SIZE}" height="${SIZE}" fill="${BG}"/>`,
    ...scene.render(frame),
    ...(frame.arrows ?? []).map(renderArrow),
  ];
  return [
    `<svg xmlns="http://www.w3.org/2000/svg" width="${SIZE}" height="${SIZE}" viewBox="0 0 ${SIZE} ${SIZE}">`,
    ...layers,
    `</svg>`,
  ].join('\n');
}

function validateFramePair(frames, label) {
  if (!Array.isArray(frames) || frames.length !== 2) {
    throw new Error(`${label}: must have exactly 2 frames to show movement (found ${frames?.length ?? 0})`);
  }

  const a0 = frames[0]?.arrows?.length ?? 0;
  const a1 = frames[1]?.arrows?.length ?? 0;
  if (a0 !== a1) {
    throw new Error(`${label}: frame arrow counts must match symmetrically (frame[0] has ${a0}, frame[1] has ${a1})`);
  }

  const scene0 = resolveScene(frames[0], `${label}[0]`);
  const scene1 = resolveScene(frames[1], `${label}[1]`);
  if (scene0.id !== scene1.id) {
    throw new Error(`${label}: both frames must use the same scene ('${scene0.id}' vs '${scene1.id}')`);
  }

  scene0.validate?.(frames[0], `${label}[0]`);
  scene1.validate?.(frames[1], `${label}[1]`);
  scene0.validatePair?.(frames[0], frames[1], label);
}

function validateEquipment(equipment, label) {
  const eq = (equipment || '').trim();
  if (/^bodyweight$/i.test(eq)) {
    throw new Error(`${label}: equipment must not be 'Bodyweight' (leave empty for no equipment)`);
  }
  if (/(?:^|&\s*)bench$/i.test(eq)) {
    throw new Error(`${label}: bench equipment must specify angle (e.g. 'Flat Bench', 'Decline Bench'), found '${eq}'`);
  }
}

function validateDefinition(doc, filename) {
  if (!doc || typeof doc !== 'object') throw new Error(`${filename}: expected JSON object`);
  if (!ID_RE.test(doc.id ?? '')) throw new Error(`${filename}: invalid id '${doc.id}'`);
  if (`${doc.id}.json` !== filename) throw new Error(`${filename}: filename must match id '${doc.id}.json'`);
  if (!doc.name?.trim()) throw new Error(`${filename}: missing name`);
  if (!VALID_CATEGORIES.has(doc.category)) throw new Error(`${filename}: invalid category '${doc.category}'`);
  if (doc.group != null && doc.group !== '') {
    if (typeof doc.group !== 'string' || !ID_RE.test(doc.group)) {
      throw new Error(`${filename}: invalid group '${doc.group}'`);
    }
  }
  if (doc.groupOrder != null) {
    if (!Number.isInteger(doc.groupOrder) || doc.groupOrder < 0) {
      throw new Error(`${filename}: groupOrder must be a non-negative integer (found ${doc.groupOrder})`);
    }
  }
  validateEquipment(doc.equipment, filename);
  validateFramePair(doc.frames, filename);

  return doc;
}

async function runPool(items, concurrency, worker) {
  let cursor = 0;
  const workers = Array.from({ length: Math.min(concurrency, items.length) }, async () => {
    while (cursor < items.length) {
      const idx = cursor++;
      await worker(items[idx]);
    }
  });
  await Promise.all(workers);
}

async function main() {
  const args = process.argv.slice(2);
  const defsDir = resolve(args[0] || '/work/exercises/definitions');
  const outDir = resolve(args[1] || '/work/exercises/generated');
  const imgDir = join(outDir, 'exercises');
  const tmpDir = join(outDir, '.tmp');

  rmSync(tmpDir, { recursive: true, force: true });
  mkdirSync(imgDir, { recursive: true });
  mkdirSync(tmpDir, { recursive: true });

  const files = readdirSync(defsDir).filter((f) => f.endsWith('.json')).sort();
  if (!files.length) throw new Error(`No exercise definitions found in ${defsDir}`);

  const started = Date.now();
  const catalog = [];
  const jobs = [];
  const written = new Set();

  const enqueueFrames = (prefix, frames) => {
    const meta = [];
    for (let i = 0; i < frames.length; i++) {
      const frame = frames[i];
      const base = `${prefix}_${i + 1}`;
      const webpFile = `${base}.webp`;
      const svgPath = join(tmpDir, `${base}.svg`);
      const pngPath = join(tmpDir, `${base}.png`);
      const webpPath = join(imgDir, webpFile);

      writeFileSync(svgPath, renderFrameSvg(frame), 'utf8');
      jobs.push({ svgPath, pngPath, webpPath });
      written.add(webpFile);
      meta.push({ label: frame.label || `Step ${i + 1}`, file: webpFile });
    }
    return meta;
  };

  const groupCategories = new Map();
  for (const file of files) {
    const doc = validateDefinition(JSON.parse(readFileSync(join(defsDir, file), 'utf8')), file);
    const group = (doc.group || '').trim();
    if (group) {
      const prevCat = groupCategories.get(group);
      if (prevCat && prevCat !== doc.category) {
        throw new Error(`${file}: group '${group}' mixes categories '${prevCat}' and '${doc.category}'`);
      }
      groupCategories.set(group, doc.category);
    }
    const entry = {
      id: doc.id,
      name: doc.name.trim(),
      category: doc.category,
      equipment: (doc.equipment || '').trim(),
      weighted: doc.weighted !== false,
      frames: enqueueFrames(doc.id, doc.frames),
    };
    if (group) {
      entry.group = group;
      entry.groupOrder = doc.groupOrder ?? 0;
    }
    catalog.push(entry);
  }

  const concurrency = Math.max(1, Math.min(availableParallelism(), 8));
  let totalBytes = 0;
  await runPool(jobs, concurrency, async ({ svgPath, pngPath, webpPath }) => {
    await execFileAsync('rsvg-convert', ['-w', String(SIZE), '-h', String(SIZE), svgPath, '-o', pngPath]);
    await execFileAsync('cwebp', ['-quiet', '-q', '85', '-m', '6', '-sharp_yuv', pngPath, '-o', webpPath]);
    totalBytes += statSync(webpPath).size;
  });

  // Keep imgDir intact so Docker bind mounts never detach from its inode; prune only stale files.
  for (const entry of readdirSync(imgDir)) {
    if (!written.has(entry)) rmSync(join(imgDir, entry), { recursive: true, force: true });
  }
  rmSync(tmpDir, { recursive: true, force: true });
  writeFileSync(join(outDir, 'catalog.json'), JSON.stringify(catalog, null, 2) + '\n', 'utf8');

  const ms = Date.now() - started;
  console.log(`Generated ${catalog.length} exercises (${jobs.length} images, ${SIZE}x${SIZE} WebP, ${(totalBytes / 1024).toFixed(1)} KB total) in ${ms}ms.`);
}

main().catch((err) => {
  console.error(err?.stack || err?.message || String(err));
  process.exit(1);
});
