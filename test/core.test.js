import { existsSync, readdirSync, readFileSync, statSync } from 'node:fs';
import { test } from 'node:test';
import assert from 'node:assert/strict';
import * as core from '../web/core/overfit.mjs';
import * as store from '../web/lib/store.js';
import { SCENES, resolveScene } from '../exercises/engine/scenes/index.mjs';

const fixture = (name) => readFileSync(new URL(`../fixtures/${name}`, import.meta.url), 'utf8');
const web = new URL('../web/', import.meta.url);

test('web app: every core import exists, offline shell files exist, and all 2-frame WebP exercise images exist', () => {
  const scripts = readdirSync(web, { recursive: true }).filter((f) => /\.js$/.test(f) && !f.startsWith('core'));
  for (const file of scripts) {
    const src = readFileSync(new URL(file, web), 'utf8');
    for (const [, names] of src.matchAll(/import\s*\{([^}]+)\}\s*from\s*['"][./]*core\/overfit\.mjs['"]/g)) {
      for (const name of names.split(',').map((n) => n.trim()).filter(Boolean)) {
        const exported = name.split(/\s+as\s+/)[0];
        assert.equal(typeof core[exported], 'function', `${file} imports missing core export ${exported}`);
      }
    }
  }

  const shell = JSON.parse(readFileSync(new URL('sw.js', web), 'utf8').match(/SHELL = (\[.*\]);/)[1].replaceAll("'", '"'));
  for (const file of shell) {
    assert.ok(existsSync(new URL(file, web)), `sw.js caches missing ${file}`);
  }

  const html = readFileSync(new URL('index.html', web), 'utf8');
  assert.match(html, /<button id="drive-btn" class="btn sync" type="button">/);
  assert.doesNotMatch(html, /id="drive-btn"[^>]*\bhidden\b/);
  assert.doesNotMatch(html, /id="s-drive-section"[^>]*\bhidden\b/);
  assert.match(html, /id="drive-sync-label"/);
  assert.match(html, /id="drive-sync-value"/);

  const catalog = core.exercises();
  assert.equal(catalog.length, 27);
  assert.equal(core.imagesPerExercise(), 2);
  const rdl = core.exercise('romanian-deadlift');
  assert.equal(rdl.name, 'Romanian Deadlift');
  assert.equal(rdl.category, 'legs');
  assert.equal(rdl.equipment, 'Barbell');
  assert.equal(rdl.weighted, true);
  const bodyweightIds = catalog.filter((ex) => !ex.weighted).map((ex) => ex.id).sort();
  assert.deepEqual(bodyweightIds, ['close-grip-push-up', 'decline-crunches', 'pistol-squats', 'side-hip-raise']);
  assert.equal(core.exercise('hand-grip').weighted, true);
  assert.equal(core.exercise('neck-cervical-retraction').equipment, 'Elastic Band');
  assert.equal(core.exercise('close-grip-push-up').equipment, '');
  assert.equal(core.exercise('pistol-squats').equipment, '');
  assert.equal(core.exercise('side-hip-raise').equipment, '');

  // Dumbbell Bench Press angles are 4 standalone exercises grouped via group/groupOrder (no numeric degree values).
  const dbGroups = core.findExerciseGroups('', 'all');
  assert.equal(dbGroups.length, 24);
  const dbGroup = dbGroups.find((g) => g.id === 'dumbbell-bench-press');
  assert.ok(dbGroup, 'dumbbell-bench-press picker group must exist');
  assert.deepEqual(dbGroup.exercises.map((e) => e.id), [
    'flat-dumbbell-bench-press',
    'low-incline-dumbbell-bench-press',
    'incline-dumbbell-bench-press',
    'high-incline-dumbbell-bench-press',
  ]);
  assert.deepEqual(dbGroup.exercises.map((e) => e.equipment), [
    'Dumbbells & Flat Bench',
    'Dumbbells & Low Incline Bench',
    'Dumbbells & Incline Bench',
    'Dumbbells & High Incline Bench',
  ]);
  for (const ex of dbGroup.exercises) {
    assert.doesNotMatch(ex.name, /\d|°/, `${ex.id} name must not contain numeric degree values`);
  }

  // Search matches exercise names, group names, and category labels (never equipment) while preserving grouping.
  const inclineGroups = core.findExerciseGroups('incline', 'chest');
  assert.equal(inclineGroups.length, 1);
  assert.equal(inclineGroups[0].exercises.length, 3);
  const highInclineGroups = core.findExerciseGroups('high incline', 'all');
  assert.equal(highInclineGroups.length, 1);
  assert.deepEqual(highInclineGroups[0].exercises.map((e) => e.id), ['high-incline-dumbbell-bench-press']);
  assert.ok(!core.findExercises('plates', 'all').length);
  assert.equal(core.findExercises('cable', 'all').length, 0);
  assert.equal(core.findExerciseGroups('nonexistent-xyz', 'all').length, 0);

  let totalFrames = 0;
  for (const ex of catalog) {
    assert.notEqual(ex.equipment.toLowerCase(), 'bodyweight', `${ex.id}: Bodyweight is not equipment`);
    assert.doesNotMatch(ex.equipment, /(?:^|&\s*)bench$/i, `${ex.id}: must specify exact bench angle, not generic Bench (${ex.equipment})`);
    assert.equal(ex.frames.length, 2, `${ex.id} must have exactly 2 movement frames`);
    for (const frame of ex.frames) {
      totalFrames++;
      const imgUrl = new URL(`exercises/${frame.file}`, web);
      assert.ok(existsSync(imgUrl), `missing generated image ${frame.file}`);
      assert.ok(statSync(imgUrl).size > 500, `generated image ${frame.file} looks empty`);
    }
  }
  assert.equal(totalFrames, 54);
});

test('compiled core v3: per-set weights, reusable workouts, bodyweight Reps PRs, multi-workout days, color presets, tombstones, and JSON backup', () => {
  const plan = JSON.parse(fixture('plan.json'));
  const quarter = JSON.parse(fixture('quarter-2026-Q4.json'));

  assert.deepEqual(core.cleanPlan(plan), plan);
  const migratedV2 = core.cleanPlan({
    version: 2,
    workouts: [{ id: 'wk_v2', name: 'Push', exercises: [{ id: 'e1', exerciseId: 'bench-press', sets: 3, reps: 8, weightKg: 70 }] }],
    schedule: { mon: ['wk_v2'] },
  });
  assert.equal(migratedV2.version, core.planVersion());
  assert.deepEqual(migratedV2.workouts[0].exercises[0].sets, [[70, 8], [70, 8], [70, 8]]);
  assert.deepEqual(migratedV2.schedule.mon, ['wk_v2']);
  assert.throws(() => core.cleanPlan({ version: 0, workouts: [] }));
  assert.throws(() => core.cleanPlan({ version: 99, workouts: [] }), /newer version/);
  assert.deepEqual(core.cleanQuarter(quarter), quarter);
  assert.equal(core.plannedSetsSummary([[20, 12], [22.5, 10], [25, 8]]), '3×8–12');
  assert.equal(core.plannedSetsSummary([[15, 10], [15, 10], [15, 10]]), '3×10');

  // Plan sort options & sorting by name/schedule/createdAt.
  assert.deepEqual(core.planSortOptions().map((o) => o.id), ['newest', 'oldest', 'name', 'schedule']);
  const withNewest = {
    ...plan,
    workouts: [
      { id: 'wk_new', name: 'Aardvark Mobility', exercises: [], createdAt: '2026-12-20T10:00:00.000Z' },
      ...plan.workouts,
    ],
  };
  assert.equal(core.sortedPlanWorkouts(withNewest, 'newest')[0].id, 'wk_new');
  assert.equal(core.sortedPlanWorkouts(withNewest, 'oldest').at(-1).id, 'wk_new');
  assert.equal(core.sortedPlanWorkouts(withNewest, 'name')[0].id, 'wk_new');
  assert.equal(core.sortedPlanWorkouts(withNewest, 'schedule').at(-1).id, 'wk_new');

  // PowerBlock color-coded weight presets (5-90 lbs) and exact KG conversion.
  const bands = core.weightBands();
  assert.equal(bands.length, 9);
  const redPreset = core.weightPresetFor(core.convertToKg(75, 'lbs'));
  assert.equal(redPreset.colorName, 'Red');
  assert.equal(redPreset.colorHex, '#D94B43');
  assert.equal(core.weightPresetFor(core.convertToKg(135, 'lbs')), null); // custom outside 5-90 lbs
  assert.equal(core.weightText(core.convertToKg(135, 'lbs'), 'lbs'), '135 lbs');

  // Completing a workout with same workoutId on same date overwrites that workout while preserving other workouts on that day.
  const active = core.beginWorkout(plan, 'wk_triceps_core', 'fri', '2026-12-18', [quarter]);
  assert.deepEqual(active.exercises[0].sets.map((s) => s.weightKg), [75, 80, 85, 87.5]);
  assert.deepEqual(active.exercises[0].sets.map((s) => s.reps), [10, 8, 8, 6]);
  assert.equal(active.exercises[0].sets.every((s) => !s.extra), true);
  for (const ex of active.exercises) {
    ex.done = true;
    if (ex.exerciseId === 'bench-press') {
      for (const s of ex.sets) s.weightKg = 92.5;
    } else if (ex.exerciseId === 'decline-crunches') {
      for (const s of ex.sets) s.reps = 22;
    }
  }
  active.exercises[0].sets[0].skipped = true;
  active.exercises[0].sets.push({ weightKg: 250, reps: 10, skipped: true, extra: true });
  const cleanedActive = core.cleanActiveWorkout(active);
  assert.equal(cleanedActive.exercises[0].sets[0].extra, false);
  assert.equal(cleanedActive.exercises[0].sets.at(-1).extra, true);

  const completed = core.completeWorkout(cleanedActive, quarter, [quarter]);
  // Skipped sets stay recorded with 3rd flag = 1 so UI renders them crossed out, while stats/PRs exclude them.
  assert.equal(completed.log.e[0].s.length, active.exercises[0].sets.length);
  assert.equal(completed.log.e[0].s[0][2], 1);
  assert.equal(completed.log.e[0].s[1].length, 2);
  assert.equal(completed.log.e[0].s.at(-1)[2], 1);
  const completedStats = core.statsSummary([completed.quarter], '1y', '2026-12-18');
  assert.equal(completedStats.prs.find((p) => p.exerciseId === 'bench-press').maxWeightKg, 92.5);
  assert.equal(Object.keys(completed.quarter.entries).length, 13); // 2026-12-18#wk_triceps_core overwritten; 2026-12-18#wk_grip_finisher kept!
  assert.ok(completed.quarter.entries['2026-12-18#wk_grip_finisher']);
  assert.ok(completed.prExerciseIds.includes('bench-press'));
  assert.ok(completed.prExerciseIds.includes('decline-crunches'));

  // Deleting a specific workout entry propagates via tombstone on merge.
  const afterDel = core.deleteWorkoutEntry(completed.quarter, '2026-12-18#wk_grip_finisher');
  assert.equal(afterDel.entries['2026-12-18#wk_grip_finisher'], undefined);
  const merged = core.mergeQuarter(afterDel, quarter);
  assert.equal(merged.push, true);
  assert.equal(merged.history.entries['2026-12-18#wk_grip_finisher'], undefined);

  // Statistics & PR calculation across 4 weeks + multi-workout days (activeDays vs totalWorkouts).
  const stats = core.statsSummary([quarter], '1y', '2026-12-18');
  assert.equal(stats.totalWorkouts, 13);
  assert.equal(stats.activeDays, 12);
  assert.equal(stats.currentStreakWeeks, 4);
  assert.ok(stats.totalVolumeKg > 25000);
  assert.equal(stats.logs.length, 13);
  const benchPr = stats.prs.find((p) => p.exerciseId === 'bench-press');
  assert.equal(benchPr.maxWeightKg, 87.5);
  const pushupPr = stats.prs.find((p) => p.exerciseId === 'close-grip-push-up');
  assert.equal(pushupPr.maxWeightKg, 0);
  assert.equal(pushupPr.maxReps, 55);

  // 10-year / 40-quarter retention.
  assert.equal(core.quarterInRetention('2017-Q1', '2026-Q4'), true);
  assert.equal(core.quarterInRetention('2016-Q4', '2026-Q4'), false);

  // Legacy combined dumbbell-bench-press + variant migrates cleanly to standalone angle exercise IDs.
  const migratedPlan = core.cleanPlan({
    ...plan,
    workouts: [{
      id: 'wk_legacy',
      name: 'Legacy',
      exercises: [
        { id: 'e_leg1', exerciseId: 'dumbbell-bench-press', variant: 'incline', sets: [[20, 10], [22.5, 10]] },
        { id: 'e_leg2', exerciseId: 'dumbbell-bench-press', sets: [[25, 8], [27.5, 8]] },
      ],
    }],
  });
  assert.equal(migratedPlan.workouts[0].exercises[0].exerciseId, 'incline-dumbbell-bench-press');
  assert.equal(migratedPlan.workouts[0].exercises[1].exerciseId, 'flat-dumbbell-bench-press');

  // Backup JSON export & import round-trip.
  const backupText = core.createBackupJson(plan, [quarter], true);
  const restored = core.importBackupJson(backupText, '2026-Q4');
  assert.equal(restored.isShared, false);
  assert.deepEqual(restored.plan.workouts, plan.workouts);
  assert.deepEqual(restored.plan.schedule, plan.schedule);
  assert.equal(Object.keys(restored.quarters['2026-Q4'].entries).length, 13);

  // Share single workout & full plan (without history/statistics) + additive merge on import.
  const singleShare = core.createShareJson(plan, 'wk_push_forearms');
  assert.equal(singleShare.includes('2026-Q4'), false);
  const parsedShare = core.importBackupJson(singleShare, '2026-Q4');
  assert.equal(parsedShare.isShared, true);
  assert.deepEqual(parsedShare.plan.workouts.map((w) => w.id), ['wk_push_forearms']);
  assert.deepEqual(parsedShare.plan.schedule.mon, ['wk_push_forearms']);
  assert.deepEqual(parsedShare.quarters, {});
  const mergedWithShare = core.addSharedWorkouts(plan, parsedShare.plan);
  assert.equal(mergedWithShare.workouts.length, plan.workouts.length + 1);
  assert.notEqual(mergedWithShare.workouts[0].id, 'wk_push_forearms');

  const fullShare = core.createShareJson(plan, null);
  assert.equal(fullShare.includes('2026-Q4'), false);
  const parsedFullShare = core.importBackupJson(fullShare, '2026-Q4');
  assert.equal(parsedFullShare.isShared, true);
  assert.equal(parsedFullShare.plan.workouts.length, plan.workouts.length);

  // Duplicate workout clones exercises unscheduled with a unique (copy) name.
  const duplicated = core.duplicatePlanWorkout(plan, 'wk_push_forearms');
  assert.equal(duplicated.workouts.length, plan.workouts.length + 1);
  assert.notEqual(duplicated.workouts[0].id, 'wk_push_forearms');
  assert.match(duplicated.workouts[0].name, /\(copy\)$/);
  assert.equal(Object.values(duplicated.schedule).flat().includes(duplicated.workouts[0].id), false);
});

test('web store caches quarters in memory and refreshes on storage invalidation', () => {
  const backing = new Map();
  let reads = 0;
  globalThis.localStorage = {
    get length() { return backing.size; },
    key: (i) => [...backing.keys()][i] ?? null,
    getItem: (k) => { reads++; return backing.get(k) ?? null; },
    setItem: (k, v) => backing.set(k, String(v)),
    removeItem: (k) => backing.delete(k),
  };
  store.invalidateCache();
  const q = JSON.parse(fixture('quarter-2026-Q4.json'));
  store.saveQuarter(q);
  reads = 0;
  assert.equal(store.loadQuarter('2026-Q4').quarter, '2026-Q4');
  assert.equal(reads, 0, 'cached quarter read should hit memory');

  store.invalidateCache('overfit:history:2026-Q4');
  assert.equal(store.loadQuarter('2026-Q4').quarter, '2026-Q4');
  assert.equal(reads, 1);

  store.removeQuarter('2026-Q4');
  assert.equal(store.loadQuarter('2026-Q4'), null);

  assert.equal(store.getTheme(), null);
  store.setTheme('dark');
  assert.equal(store.getTheme(), 'dark');
  store.setTheme('light');
  assert.equal(store.getTheme(), 'light');
  store.setTheme(null);
  assert.equal(store.getTheme(), null);
  assert.equal(backing.has('overfit:theme'), false);
  store.setTheme('system');
  assert.equal(store.getTheme(), null);
  store.setTheme('invalid-value');
  assert.equal(store.getTheme(), null);
});

test('exercise engine scene registry validates full-body and close-up definitions and rejects invalid scenes/params', () => {
  assert.deepEqual(Object.keys(SCENES).sort(), ['arm-wrestling', 'full-body', 'hand-gripper']);
  assert.equal(resolveScene({}).id, 'full-body');
  assert.throws(() => resolveScene({ scene: 'nonexistent' }, 'test[0]'), /unknown scene 'nonexistent'/);

  // Close-up parameter & cross-frame validation
  assert.throws(
    () => SCENES['hand-gripper'].validate({ scene: 'hand-gripper', params: { coil: [256, 114], handleA: [0, 0], handleB: [1, 1], openness: 2 } }, 'hg[0]'),
    /openness/,
  );
  assert.throws(
    () => SCENES['arm-wrestling'].validate({ scene: 'arm-wrestling', params: { mode: 'rising', wristDeg: 10, plateR: 20 } }, 'aw[0]'),
    /canonical 38/,
  );
  assert.throws(
    () => SCENES['arm-wrestling'].validatePair(
      { scene: 'arm-wrestling', params: { mode: 'rising', wristDeg: 20 } },
      { scene: 'arm-wrestling', params: { mode: 'pronation', pronated: true } },
      'aw.json',
    ),
    /mode must match/,
  );

  // Full-body Guardrail 6 catches torso-vs-bench cushion overlap.
  const highInclineDef = JSON.parse(readFileSync(new URL('../exercises/definitions/high-incline-dumbbell-bench-press.json', import.meta.url), 'utf8'));
  const badFrame = structuredClone(highInclineDef.frames[1]);
  badFrame.equipment.find((e) => e.type === 'inclineBench').backrest = [[210, 310], [210, 140]];
  assert.throws(() => SCENES['full-body'].validate(badFrame, 'bad-bench[1]'), /penetrates .* cushion/);

  // Every exercise definition in exercises/definitions/ resolves cleanly to a registered scene and passes validation.
  const defsDir = new URL('../exercises/definitions/', import.meta.url);
  for (const file of readdirSync(defsDir).filter((f) => f.endsWith('.json')).sort()) {
    const doc = JSON.parse(readFileSync(new URL(file, defsDir), 'utf8'));
    const s0 = resolveScene(doc.frames[0], `${file}[0]`);
    const s1 = resolveScene(doc.frames[1], `${file}[1]`);
    assert.equal(s0.id, s1.id, `${file}: mismatched scenes across frames`);
    s0.validate?.(doc.frames[0], `${file}[0]`);
    s1.validate?.(doc.frames[1], `${file}[1]`);
    s0.validatePair?.(doc.frames[0], doc.frames[1], file);
  }
});
