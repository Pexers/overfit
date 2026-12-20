import {
  addSharedWorkouts,
  beginWorkout,
  categories,
  categoryName,
  cleanPlan,
  completeWorkout,
  convertToKg,
  createBackupJson,
  createShareJson,
  days,
  deleteWorkoutEntry,
  duplicatePlanWorkout,
  emptyQuarter,
  exercise,
  exercises,
  findExerciseGroups,
  generateId,
  importBackupJson,
  latestExerciseWeights,
  maxExercisesPerWorkout,
  maxSetsPerExercise,
  maxWorkouts,
  planSortOptions,
  plannedSetsSummary,
  quarterForDate,
  setPlanQuarterUpdated,
  sortedPlanWorkouts,
  statRanges,
  statsSummary,
  touchPlan,
  volumeText,
  weightBands,
  weightNumberText,
  weightPresetFor,
  weightText,
  workoutPrsForDate,
} from './core/overfit.mjs';
import * as store from './lib/store.js';
import * as drive from './lib/drive.js';
import { renderFrequencyChart, renderProgressChart } from './lib/charts.js';

const $ = (id) => document.getElementById(id);

const DAYS = days();
const CATEGORIES = categories();
const EXERCISES = exercises();
const STAT_RANGES = statRanges();
const WEIGHT_BANDS = weightBands();
const PLAN_SORT_OPTIONS = planSortOptions();
const MAX_SETS = maxSetsPerExercise();
const MAX_EXERCISES = maxExercisesPerWorkout();
const MAX_WORKOUTS = maxWorkouts();
const PLAN_SORT_KEY = 'overfit:planSort';

function loadPlanSort() {
  try {
    const stored = localStorage.getItem(PLAN_SORT_KEY);
    return PLAN_SORT_OPTIONS.some((o) => o.id === stored) ? stored : PLAN_SORT_OPTIONS[0].id;
  } catch {
    return PLAN_SORT_OPTIONS[0].id;
  }
}

function savePlanSort(nextSort) {
  planSort = nextSort;
  try { localStorage.setItem(PLAN_SORT_KEY, nextSort); } catch { /* ignore storage errors */ }
}

let clientId = '';
let plan = store.loadPlan();
let active = store.loadActiveWorkout();

// Default to Train (middle menu) and today's weekday so user can start immediately.
let currentTab = 'train'; // 'plan' | 'train' | 'stats'
let planSort = loadPlanSort();
let editingWorkoutId = null;
let editSnapshot = null; // { plan: Plan, workoutId: string, isNew: boolean, initialName?: string }
let editExerciseIndex = null; // null = workout overview; number = editing that exercise in the stage
let selectedDay = active ? active.day : todayWeekdayId();
let selectedRange = '1y';
let selectedStatExercise = null;
let selectedStatMetric = 'maxWeight';
let prOpen = false;
let prCategory = 'all';
let historyPage = 1;
const HISTORY_PAGE_SIZE = 5;

let syncState = 'idle'; // 'idle' | 'syncing' | 'error'
let syncError = '';
let syncCanOverwrite = false;
let syncTimer = null;
let syncPending = false; // a sync was requested mid-flight or during a workout edit; run it afterwards
let elapsedTimer = null;
let timerVisible = false;
let stageTransition = null; // 'next' | 'prev' | null
let bannerTimer = null;
let wakeLockSentinel = null;
let wakeLockPending = null;
let wakeLockWanted = false;

// Idempotent and race-free: concurrent renders share one pending request, and a lock that
// resolves after the workout ended is released immediately instead of being kept.
async function syncWakeLock(shouldKeepAwake) {
  if (!('wakeLock' in navigator)) return;
  wakeLockWanted = shouldKeepAwake && !document.hidden;
  if (wakeLockWanted) {
    if (wakeLockSentinel || wakeLockPending) return;
    wakeLockPending = navigator.wakeLock.request('screen');
    try {
      const sentinel = await wakeLockPending;
      if (!wakeLockWanted) { sentinel.release().catch(() => {}); return; }
      wakeLockSentinel = sentinel;
      sentinel.addEventListener('release', () => { if (wakeLockSentinel === sentinel) wakeLockSentinel = null; });
    } catch { /* ignore unsupported/denied wake lock */ }
    finally { wakeLockPending = null; }
  } else if (wakeLockSentinel) {
    const sentinel = wakeLockSentinel;
    wakeLockSentinel = null;
    try { await sentinel.release(); } catch { /* ignore */ }
  }
}

// Dialog & inline view state
let pickerState = null; // { onSelect: (exId) => void, category: string, query: string, groupIndices: Map }
let weightCallback = null;
let weightCurrentKg = 0;

// ── Date helpers ────────────────────────────────────────────────────────────────────────────

function pad2(n) { return String(n).padStart(2, '0'); }

function isoDate(d = new Date()) {
  return `${d.getFullYear()}-${pad2(d.getMonth() + 1)}-${pad2(d.getDate())}`;
}

function todayWeekdayId() {
  const jsDay = new Date().getDay(); // 0=Sun..6=Sat
  return ['sun', 'mon', 'tue', 'wed', 'thu', 'fri', 'sat'][jsDay];
}

function weekdayIndex(dayId) {
  return DAYS.findIndex((d) => d.id === dayId);
}

/** Calendar date (YYYY-MM-DD) for the given weekday inside the current Mon–Sun week. */
function dateForWeekdayInCurrentWeek(dayId) {
  const now = new Date();
  const todayIdx = weekdayIndex(todayWeekdayId());
  const targetIdx = weekdayIndex(dayId);
  const d = new Date(now.getFullYear(), now.getMonth(), now.getDate() + (targetIdx - todayIdx));
  return isoDate(d);
}

/** Compact DD/MM label for the weekday strip (e.g. "01/11"). */
function shortDayMonth(iso) {
  const [, m, d] = iso.split('-');
  return `${d}/${m}`;
}

function plural(n, word) {
  return `${n} ${word}${n === 1 ? '' : 's'}`;
}

function formatDuration(sec) {
  const s = Math.max(0, Math.floor(sec));
  const m = Math.floor(s / 60);
  const r = s % 60;
  if (m >= 60) {
    const h = Math.floor(m / 60);
    return `${h}h ${pad2(m % 60)}m`;
  }
  return `${pad2(m)}:${pad2(r)}`;
}

function prettyDate(iso) {
  const [y, m, d] = iso.split('-').map(Number);
  const dt = new Date(y, m - 1, d);
  return dt.toLocaleDateString(undefined, { weekday: 'long', month: 'short', day: 'numeric' });
}

function unit() {
  return plan.settings?.unit === 'lbs' ? 'lbs' : 'kg';
}

// ── DOM builders ────────────────────────────────────────────────────────────────────────────

function h(tag, attrs = {}, ...children) {
  const node = document.createElement(tag);
  for (const [k, v] of Object.entries(attrs || {})) {
    if (v == null || v === false) continue;
    if (k === 'class') node.className = v;
    else if (k === 'dataset') Object.assign(node.dataset, v);
    else if (k.startsWith('on') && typeof v === 'function') node.addEventListener(k.slice(2).toLowerCase(), v);
    else if (k === 'disabled' || k === 'checked' || k === 'hidden') node[k] = Boolean(v);
    else node.setAttribute(k, String(v));
  }
  for (const child of children.flat()) {
    if (child == null || child === false) continue;
    node.append(child instanceof Node ? child : document.createTextNode(String(child)));
  }
  return node;
}

function svgIcon(id, cls = 'icon') {
  const svg = document.createElementNS('http://www.w3.org/2000/svg', 'svg');
  svg.setAttribute('class', cls);
  svg.setAttribute('aria-hidden', 'true');
  const use = document.createElementNS('http://www.w3.org/2000/svg', 'use');
  use.setAttribute('href', `#${id}`);
  svg.append(use);
  return svg;
}

/**
 * Renders a weight badge/button with the PowerBlock color cleanly on the LEFT side
 * (never a number inside a colored square). Shows exact KG or LBS matching current Settings.
 */
function buildWeightChip(
  weightKg,
  { interactive = false, disabled = false, onClick = null, extraText = '', compact = false, skipped = false } = {},
) {
  const u = unit();
  const preset = weightPresetFor(weightKg);
  const rail = h('span', {
    class: `weight-rail${preset?.needsBorder ? ' bordered' : ''}`,
    'aria-hidden': 'true',
  });
  rail.style.setProperty('--rail-color', preset ? preset.colorHex : 'var(--border-strong)');

  const label = weightKg > 0 ? weightText(weightKg, u) : `0 ${u}`;
  const children = [rail, h('span', {}, label)];
  if (extraText) children.push(h('span', { class: 'weight-chip-sub' }, extraText));

  const cls = `weight-chip${compact ? ' compact' : ''}${skipped ? ' skipped' : ''}`;
  const baseTitle = preset ? `${preset.colorName} band (${preset.lbs} lbs)` : 'Custom weight';
  const title = skipped ? `${baseTitle} (skipped)` : baseTitle;

  if (interactive) {
    return h('button', {
      type: 'button',
      class: cls,
      disabled,
      title,
      onClick,
    }, ...children);
  }
  return h('span', {
    class: cls,
    title,
  }, ...children);
}

function buildTaxonomy(ex) {
  if (!ex) return null;
  return h('span', { class: 'ex-taxonomy' },
    h('span', { class: 'cat-tag' }, categoryName(ex.category)),
    ex.equipment ? h('span', { class: 'equip-text' }, ex.equipment) : null,
  );
}

const MAX_PREVIEW_EXERCISES = 4;

function workoutSummaryLine(exercisesList) {
  if (!exercisesList || !exercisesList.length) return 'No exercises yet';
  const totalSets = exercisesList.reduce((n, ex) => n + (ex.sets?.length || 0), 0);
  return `${plural(exercisesList.length, 'exercise')} · ${plural(totalSets, 'set')}`;
}

function buildExercisePreview(items, { interactive = true, onMore = null } = {}) {
  if (!items || !items.length) return null;
  // Cap at 4 items; when 5+ exist, show 3 + "+N more" so we never show an awkward "+1 more".
  const cap = items.length <= MAX_PREVIEW_EXERCISES ? items.length : MAX_PREVIEW_EXERCISES - 1;
  const visible = items.slice(0, cap);
  const remaining = items.length - visible.length;

  return h('div', { class: `ex-preview-list${interactive ? '' : ' plain'}` },
    ...visible.map((item) => {
      const meta = exercise(item.exerciseId);
      const name = meta?.name || item.exerciseId;
      if (!interactive) {
        return h('span', { class: 'ex-plain-item' },
          h('span', { class: 'ex-plain-name' }, name),
          h('span', { class: 'ex-pill-sets' }, plannedSetsSummary(item.sets)),
        );
      }
      const children = [
        h('span', { class: 'ex-pill-name' }, name),
        h('span', { class: 'ex-pill-sep', 'aria-hidden': 'true' }),
        h('span', { class: 'ex-pill-sets' }, plannedSetsSummary(item.sets)),
      ];
      return meta
        ? h('button', {
            type: 'button',
            class: 'ex-pill',
            title: `Inspect ${name}`,
            onClick: () => openInspectDialog(meta),
          }, ...children)
        : h('span', { class: 'ex-pill' }, ...children);
    }),
    remaining > 0
      ? (interactive && onMore
          ? h('button', {
              type: 'button',
              class: 'ex-pill-more',
              title: 'Edit workout to view all exercises',
              onClick: onMore,
            }, `+${remaining} more`)
          : h('span', { class: interactive ? 'ex-pill-more' : 'ex-plain-more' }, `+${remaining} more`))
      : null,
  );
}

// ── Notifications & Confirmations ───────────────────────────────────────────────────────────

function showBanner(message, type = '') {
  const el = $('banner');
  el.className = `banner${type ? ` ${type}` : ''}`;
  el.replaceChildren(
    h('span', {}, message),
    h('button', { type: 'button', class: 'icon-btn', 'aria-label': 'Dismiss', onClick: () => { el.hidden = true; } }, svgIcon('i-close')),
  );
  el.hidden = false;
  clearTimeout(bannerTimer);
  bannerTimer = setTimeout(() => { el.hidden = true; }, 4500);
}

function confirmAction({ title, message, okLabel = 'Confirm', danger = true }) {
  return new Promise((resolve) => {
    const dlg = $('confirm-dialog');
    $('confirm-title').textContent = title;
    $('confirm-message').textContent = message;
    const okBtn = $('confirm-ok');
    okBtn.textContent = okLabel;
    okBtn.className = `btn ${danger ? 'danger' : 'primary'}`;
    const onClose = () => {
      dlg.removeEventListener('close', onClose);
      resolve(dlg.returnValue === 'ok');
    };
    dlg.addEventListener('close', onClose);
    dlg.returnValue = '';
    dlg.showModal();
  });
}

// ── Persistence & Plan Mutators ─────────────────────────────────────────────────────────────

function commitPlan(nextPlan) {
  plan = store.savePlan(touchPlan(nextPlan));
  if (store.isConnected()) {
    store.setDirty(true);
    scheduleSync();
  }
  render();
}

function applyPlanChange(nextPlan) {
  // While editing a workout, keep edits in memory so Discard can revert cleanly without syncing half-finished drafts.
  if (editingWorkoutId && editSnapshot) {
    plan = nextPlan;
    render();
    return;
  }
  commitPlan(nextPlan);
}

function hasUnsavedWorkoutEdit() {
  if (!editingWorkoutId || !editSnapshot) return false;
  if (editSnapshot.isNew) {
    const wk = getWorkoutById(editingWorkoutId);
    if (!wk) return false;
    const hasDays = getDaysForWorkout(editingWorkoutId).length > 0;
    return (wk.exercises && wk.exercises.length > 0) || hasDays || wk.name !== editSnapshot.initialName;
  }
  return (
    JSON.stringify(plan.workouts || []) !== JSON.stringify(editSnapshot.plan.workouts || []) ||
    JSON.stringify(plan.schedule || {}) !== JSON.stringify(editSnapshot.plan.schedule || {})
  );
}

async function beginWorkoutEdit(workoutId) {
  if (editingWorkoutId === workoutId) return;
  if (editingWorkoutId && !(await discardWorkoutEdit())) return;
  editSnapshot = { plan: structuredClone(plan), workoutId, isNew: false };
  editingWorkoutId = workoutId;
  editExerciseIndex = null;
  stageTransition = null;
  render();
  window.scrollTo(0, 0);
}

function saveWorkoutEdit() {
  if (!editingWorkoutId) return;
  const normalizedWorkouts = (plan.workouts || []).map((w) => (
    w.id === editingWorkoutId ? { ...w, name: (w.name || '').trim() || 'Workout' } : w
  ));
  editingWorkoutId = null;
  editSnapshot = null;
  editExerciseIndex = null;
  stageTransition = null;
  commitPlan({ ...plan, workouts: normalizedWorkouts });
}

async function discardWorkoutEdit() {
  if (!editingWorkoutId || !editSnapshot) return true;
  if (hasUnsavedWorkoutEdit()) {
    const ok = await confirmAction({
      title: 'Discard workout changes?',
      message: editSnapshot.isNew
        ? 'This new workout and its exercises will not be saved.'
        : 'Your unsaved edits to this workout will be reverted.',
      okLabel: 'Discard changes',
    });
    if (!ok) return false;
  }
  plan = structuredClone(editSnapshot.plan);
  editingWorkoutId = null;
  editSnapshot = null;
  editExerciseIndex = null;
  stageTransition = null;
  render();
  if (syncPending) scheduleSync();
  return true;
}

function getWorkoutById(id) {
  return (plan.workouts || []).find((w) => w.id === id) || null;
}

function getScheduledWorkouts(dayId) {
  const ids = plan.schedule?.[dayId] || [];
  return ids.map(getWorkoutById).filter(Boolean);
}

function getDaysForWorkout(workoutId) {
  return DAYS.map((d) => d.id).filter((dayId) => (plan.schedule?.[dayId] || []).includes(workoutId));
}

async function createWorkout() {
  if ((plan.workouts || []).length >= MAX_WORKOUTS) return;
  if (editSnapshot?.isNew && editingWorkoutId === editSnapshot.workoutId) return;
  if (editingWorkoutId && !(await discardWorkoutEdit())) return;
  const id = `w_${generateId()}`;
  const count = (plan.workouts || []).length + 1;
  const initialName = `Workout ${count}`;
  const workout = { id, name: initialName, exercises: [], createdAt: new Date().toISOString() };
  editSnapshot = { plan: structuredClone(plan), workoutId: id, isNew: true, initialName };
  editingWorkoutId = id;
  editExerciseIndex = null;
  stageTransition = null;
  plan = { ...plan, workouts: [workout, ...(plan.workouts || [])] };
  render();
  window.scrollTo(0, 0);
}

function updateWorkout(workoutId, updater) {
  const nextWorkouts = (plan.workouts || []).map((w) => (w.id === workoutId ? updater(w) : w));
  applyPlanChange({ ...plan, workouts: nextWorkouts });
}

function updateWorkoutNameDraft(workoutId, rawName) {
  plan = {
    ...plan,
    workouts: (plan.workouts || []).map((w) => (w.id === workoutId ? { ...w, name: rawName } : w)),
  };
}

function goToEditExercise(targetIdx) {
  const wk = editingWorkoutId ? getWorkoutById(editingWorkoutId) : null;
  if (!wk || !wk.exercises.length) return;
  const clamped = Math.max(0, Math.min(wk.exercises.length - 1, targetIdx));
  if (clamped === editExerciseIndex) return;
  stageTransition = editExerciseIndex === null ? null : (clamped > editExerciseIndex ? 'next' : 'prev');
  editExerciseIndex = clamped;
  render();
  window.scrollTo({ top: 0, behavior: 'smooth' });
}

function exitEditExerciseStage() {
  if (editExerciseIndex === null) return;
  editExerciseIndex = null;
  stageTransition = null;
  render();
  window.scrollTo(0, 0);
}

function mutatePlannedSets(workoutId, itemId, updater, { rerender = true } = {}) {
  const nextWorkouts = (plan.workouts || []).map((w) => {
    if (w.id !== workoutId) return w;
    return {
      ...w,
      exercises: (w.exercises || []).map((ex) => {
        if (ex.id !== itemId) return ex;
        const nextSets = updater((ex.sets || []).map((s) => [s[0], s[1]]));
        return { ...ex, sets: nextSets.length ? nextSets.slice(0, MAX_SETS) : [[0, 10]] };
      }),
    };
  });
  if (rerender) {
    applyPlanChange({ ...plan, workouts: nextWorkouts });
  } else {
    plan = { ...plan, workouts: nextWorkouts };
  }
}

async function deleteWorkoutTemplate(workout) {
  const ok = await confirmAction({
    title: `Delete "${workout.name}"?`,
    message: 'This removes the workout from your library and weekly schedule. Previously logged history stays safe.',
    okLabel: 'Delete workout',
  });
  if (!ok) return;
  const basePlan = editingWorkoutId === workout.id && editSnapshot ? structuredClone(editSnapshot.plan) : plan;
  if (editingWorkoutId === workout.id) {
    editingWorkoutId = null;
    editSnapshot = null;
    editExerciseIndex = null;
    stageTransition = null;
  }
  const nextWorkouts = (basePlan.workouts || []).filter((w) => w.id !== workout.id);
  const nextSchedule = {};
  for (const d of DAYS) {
    nextSchedule[d.id] = (basePlan.schedule?.[d.id] || []).filter((id) => id !== workout.id);
  }
  commitPlan({ ...basePlan, workouts: nextWorkouts, schedule: nextSchedule });
}

function toggleWorkoutOnDay(workoutId, dayId) {
  const current = plan.schedule?.[dayId] || [];
  const exists = current.includes(workoutId);
  const nextIds = exists ? current.filter((id) => id !== workoutId) : [...current, workoutId];
  applyPlanChange({
    ...plan,
    schedule: { ...(plan.schedule || {}), [dayId]: nextIds },
  });
}

function addExerciseToWorkout(workoutId, exId) {
  const wk = getWorkoutById(workoutId);
  if (!wk) return;
  if ((wk.exercises || []).length >= MAX_EXERCISES) {
    showBanner(`Max ${MAX_EXERCISES} exercises per workout.`, 'error');
    return;
  }
  const meta = exercise(exId);
  // Weightless/bodyweight exercises stay at 0 kg; weighted exercises default to last logged weight or 25 lb.
  const defaultKg = meta?.weighted === false
    ? 0
    : (latestExerciseWeights(store.loadAllQuarters(), [exId])[exId] ?? convertToKg(25, 'lbs'));
  const nextIndex = (wk.exercises || []).length;
  if (editingWorkoutId === workoutId) {
    editExerciseIndex = nextIndex;
    stageTransition = null;
  }
  updateWorkout(workoutId, (w) => ({
    ...w,
    exercises: [
      ...(w.exercises || []),
      {
        id: generateId(),
        exerciseId: exId,
        sets: [
          [defaultKg, 10],
          [defaultKg, 10],
          [defaultKg, 10],
        ],
      },
    ],
  }));
  window.scrollTo(0, 0);
}

function reorderPlannedExercise(workoutId, fromIndex, toIndex) {
  if (fromIndex === toIndex) return;
  updateWorkout(workoutId, (w) => {
    const list = [...(w.exercises || [])];
    if (fromIndex < 0 || fromIndex >= list.length || toIndex < 0 || toIndex >= list.length) return w;
    const [moved] = list.splice(fromIndex, 1);
    list.splice(toIndex, 0, moved);
    return { ...w, exercises: list };
  });
  if (editingWorkoutId === workoutId && editExerciseIndex !== null) {
    if (editExerciseIndex === fromIndex) editExerciseIndex = toIndex;
    else if (fromIndex < editExerciseIndex && toIndex >= editExerciseIndex) editExerciseIndex -= 1;
    else if (fromIndex > editExerciseIndex && toIndex <= editExerciseIndex) editExerciseIndex += 1;
  }
}

function startExerciseDrag(ev, workoutId, fromIndex) {
  if (ev.pointerType === 'mouse' && ev.button !== 0) return;
  const handle = ev.currentTarget;
  const row = handle?.closest('.ex-row');
  const listEl = row?.parentElement;
  if (!row || !listEl) return;
  const rows = [...listEl.querySelectorAll(':scope > .ex-row')];
  if (rows.length < 2) return;

  ev.preventDefault();
  try { handle.setPointerCapture(ev.pointerId); } catch (_) { /* synthetic events */ }

  const scrollEl = listEl.closest('.edit-details') || document.documentElement;
  const scrollTopOf = () => (scrollEl === document.documentElement ? window.scrollY : scrollEl.scrollTop);
  const scroll0 = scrollTopOf();
  const rects = rows.map((el) => {
    const r = el.getBoundingClientRect();
    return { top: r.top + scroll0, bottom: r.bottom + scroll0, height: r.height, mid: r.top + scroll0 + r.height / 2 };
  });
  const gap = Math.max(0, rects[1].top - rects[0].bottom);
  const shiftPx = rects[fromIndex].height + gap;
  const startY = ev.clientY + scroll0;
  const minDy = rects[0].top - rects[fromIndex].top;
  const maxDy = rects[rects.length - 1].bottom - rects[fromIndex].bottom;
  let targetIndex = fromIndex;

  listEl.classList.add('is-dragging');
  row.classList.add('dragging');

  const onMove = (moveEv) => {
    const rawDy = (moveEv.clientY + scrollTopOf()) - startY;
    const dy = Math.max(minDy, Math.min(maxDy, rawDy));
    row.style.transform = `translate3d(0, ${dy}px, 0)`;

    const dragMid = rects[fromIndex].mid + dy;
    let nextTarget = 0;
    for (let i = 0; i < rects.length; i += 1) {
      if (i === fromIndex) continue;
      if (dragMid > rects[i].mid) nextTarget += 1;
    }
    if (nextTarget !== targetIndex) {
      targetIndex = nextTarget;
      rows.forEach((el, i) => {
        if (i === fromIndex) return;
        if (targetIndex > fromIndex && i > fromIndex && i <= targetIndex) {
          el.style.transform = `translate3d(0, ${-shiftPx}px, 0)`;
        } else if (targetIndex < fromIndex && i >= targetIndex && i < fromIndex) {
          el.style.transform = `translate3d(0, ${shiftPx}px, 0)`;
        } else {
          el.style.transform = '';
        }
      });
    }
  };

  const finish = (commit) => {
    window.removeEventListener('pointermove', onMove);
    window.removeEventListener('pointerup', onUp);
    window.removeEventListener('pointercancel', onCancel);
    try { handle.releasePointerCapture(ev.pointerId); } catch (_) { /* ignore */ }
    listEl.classList.remove('is-dragging');
    rows.forEach((el) => {
      el.classList.remove('dragging');
      el.style.transform = '';
    });
    if (commit && targetIndex !== fromIndex) {
      reorderPlannedExercise(workoutId, fromIndex, targetIndex);
    }
  };

  const onUp = () => finish(true);
  const onCancel = () => finish(false);
  window.addEventListener('pointermove', onMove);
  window.addEventListener('pointerup', onUp);
  window.addEventListener('pointercancel', onCancel);
}

function removePlannedExercise(workoutId, itemId) {
  const wk = getWorkoutById(workoutId);
  const removedIdx = (wk?.exercises || []).findIndex((ex) => ex.id === itemId);
  const remaining = Math.max(0, (wk?.exercises?.length || 0) - 1);
  if (editingWorkoutId === workoutId && editExerciseIndex !== null) {
    if (remaining === 0) {
      editExerciseIndex = null;
    } else if (removedIdx !== -1 && editExerciseIndex >= remaining) {
      editExerciseIndex = remaining - 1;
    }
  }
  updateWorkout(workoutId, (w) => ({
    ...w,
    exercises: (w.exercises || []).filter((ex) => ex.id !== itemId),
  }));
}

// ── Active Workout (Start Mode — Strictly Locked) ───────────────────────────────────────────

function getLogsForDate(dateStr) {
  const qKey = quarterForDate(dateStr);
  const q = store.loadQuarter(qKey);
  if (!q || !q.entries) return [];
  return Object.entries(q.entries)
    .filter(([key]) => key.startsWith(`${dateStr}#`))
    .map(([entryKey, data]) => ({ entryKey, date: dateStr, ...data }))
    .sort((a, b) => String(a.t || '').localeCompare(String(b.t || '')));
}

async function handleStartWorkout(workout, dayId) {
  if (!workout.exercises || !workout.exercises.length) {
    showBanner('Add at least one exercise to this workout in Plan before starting.', 'error');
    return;
  }
  const dateStr = dateForWeekdayInCurrentWeek(dayId);
  const existing = getLogsForDate(dateStr).find((l) => l.k === workout.id);
  if (existing) {
    const ok = await confirmAction({
      title: `Redo "${workout.name}"?`,
      message: `You already logged "${workout.name}" on ${prettyDate(dateStr)}. Finishing again will overwrite that workout’s log for the day while keeping any other workouts you completed.`,
      okLabel: 'Start workout',
      danger: false,
    });
    if (!ok) return;
  }
  try {
    active = beginWorkout(plan, workout.id, dayId, dateStr, store.loadAllQuarters());
    store.saveActiveWorkout(active);
    timerVisible = false;
    stageTransition = null;
    currentTab = 'train';
    selectedDay = dayId;
    stopElapsedTicker();
    render();
    window.scrollTo(0, 0);
  } catch (err) {
    showBanner(err.message || 'Could not start workout.', 'error');
  }
}

function mutateActive(fn) {
  if (!active) return;
  fn(active);
  store.saveActiveWorkout(active);
  render();
}

function nextUndoneExerciseIndex(a, afterIndex) {
  const list = a?.exercises || [];
  if (!list.length) return -1;
  for (let i = afterIndex + 1; i < list.length; i++) if (!list[i].done) return i;
  for (let i = 0; i <= afterIndex; i++) if (!list[i].done) return i;
  return -1;
}

function countCompletedSets(a) {
  if (!a) return 0;
  return a.exercises.reduce(
    (sum, ex) => sum + (ex.done ? ex.sets.filter((s) => !s.skipped && s.reps > 0).length : 0),
    0,
  );
}

function goToActiveExercise(targetIdx) {
  if (!active) return;
  const maxIdx = active.exercises.length - 1;
  const clamped = Math.max(0, Math.min(maxIdx, targetIdx));
  const prev = active.currentIndex || 0;
  if (clamped === prev) return;
  stageTransition = clamped > prev ? 'next' : 'prev';
  active.currentIndex = clamped;
  store.saveActiveWorkout(active);
  render();
  window.scrollTo({ top: 0, behavior: 'smooth' });
}

function handleCompleteCurrentExercise() {
  if (!active) return;
  const idx = Math.max(0, Math.min(active.exercises.length - 1, active.currentIndex || 0));
  active.exercises[idx].done = true;
  const nextIdx = nextUndoneExerciseIndex(active, idx);
  if (nextIdx !== -1) {
    stageTransition = nextIdx > idx ? 'next' : 'prev';
    active.currentIndex = nextIdx;
    store.saveActiveWorkout(active);
    render();
    window.scrollTo({ top: 0, behavior: 'smooth' });
    return;
  }
  store.saveActiveWorkout(active);
  if (countCompletedSets(active) === 0) {
    render();
    showBanner('All sets were skipped — undo a skip to save this workout, or discard it.', 'error');
    return;
  }
  handleFinishWorkout();
}

async function handleFinishWorkout() {
  if (!active) return;
  if (countCompletedSets(active) === 0) {
    showBanner('Complete at least one exercise with a non-skipped set before finishing.', 'error');
    return;
  }
  try {
    const qKey = quarterForDate(active.date);
    const currentQ = quarterForDate(isoDate());
    const localQ = store.loadQuarter(qKey) || emptyQuarter(qKey);
    const allQ = store.loadAllQuarters();
    const res = completeWorkout(active, localQ, allQ);
    store.saveQuarter(res.quarter);
    plan = store.savePlan(setPlanQuarterUpdated(plan, qKey, res.quarter.updated, currentQ));
    const prCount = (res.prs || res.prExerciseIds || []).length;
    active = null;
    timerVisible = false;
    stageTransition = null;
    store.saveActiveWorkout(null);
    stopElapsedTicker();
    if (store.isConnected()) {
      store.setDirty(true);
      scheduleSync();
    }
    showBanner(
      prCount
        ? `Workout saved — ${prCount} new Personal Record${prCount > 1 ? 's' : ''}!`
        : 'Workout saved to your history.',
      'ok',
    );
    render();
  } catch (err) {
    showBanner(err.message || 'Could not finish workout.', 'error');
  }
}

async function handleDiscardWorkout() {
  if (!active) return;
  const ok = await confirmAction({
    title: 'Discard active workout?',
    message: 'Your in-progress workout will be cleared and nothing will be saved to history.',
    okLabel: 'Discard workout',
  });
  if (!ok) return;
  active = null;
  timerVisible = false;
  stageTransition = null;
  store.saveActiveWorkout(null);
  stopElapsedTicker();
  render();
}

async function handleDeleteLoggedWorkout(entryKey, workoutName, dateStr) {
  const ok = await confirmAction({
    title: `Delete "${workoutName}" log?`,
    message: `Remove this workout from ${prettyDate(dateStr)}? This updates your Statistics and syncs the deletion to Google Drive.`,
    okLabel: 'Delete log',
  });
  if (!ok) return;
  const qKey = quarterForDate(dateStr);
  const currentQ = quarterForDate(isoDate());
  const localQ = store.loadQuarter(qKey);
  if (!localQ) return;
  const updatedQ = deleteWorkoutEntry(localQ, entryKey);
  store.saveQuarter(updatedQ);
  plan = store.savePlan(setPlanQuarterUpdated(plan, qKey, updatedQ.updated, currentQ));
  if (store.isConnected()) {
    store.setDirty(true);
    scheduleSync();
  }
  showBanner('Workout log deleted.', 'ok');
  render();
}

function startElapsedTicker() {
  stopElapsedTicker();
  if (!active || !timerVisible) return;
  elapsedTimer = setInterval(() => {
    const el = document.getElementById('live-elapsed');
    if (el && active && timerVisible) {
      const sec = Math.max(0, Math.floor((Date.now() - Date.parse(active.startedAt)) / 1000));
      el.textContent = formatDuration(sec);
    }
  }, 1000);
}

function stopElapsedTicker() {
  if (elapsedTimer) {
    clearInterval(elapsedTimer);
    elapsedTimer = null;
  }
}

// ── Full-Page Add Exercise View & Dialogs ───────────────────────────────────────────────────

function openExercisePicker(onSelect) {
  pickerState = {
    onSelect,
    category: 'all',
    query: '',
    groupIndices: new Map(),
  };
  // Own history entry so the browser/OS Back button closes the picker instead of leaving the app.
  history.pushState({ overfitPicker: true }, '');
  render();
  window.scrollTo(0, 0);
}

function closeExercisePicker() {
  if (!pickerState) return;
  pickerState = null;
  if (history.state?.overfitPicker) history.back(); // popstate is then a no-op
  render();
}

function renderExercisePickerView() {
  const state = pickerState;
  const grid = h('div', { class: 'picker-grid' });

  const buildGroupedCard = (group) => {
    const members = group.exercises;
    const count = members.length;
    let idx = Math.min(state.groupIndices.get(group.id) || 0, count - 1);

    const imgEl = h('img', { width: 180, height: 180, loading: 'lazy', decoding: 'async' });
    const metaSlots = members.map((ex) => h(
      'div',
      { class: 'picker-card-meta' },
      h('div', { class: 'picker-card-name' }, ex.name),
      ex.equipment ? h('span', { class: 'equip-text' }, ex.equipment) : null,
    ));
    const metaStack = h('div', { class: 'picker-card-meta-stack' }, ...metaSlots);
    const indexEl = h('span', { class: 'picker-group-index', 'aria-live': 'polite' });

    const syncCard = () => {
      const current = members[idx];
      const frame0 = current.frames?.[0];
      if (frame0) {
        imgEl.src = `exercises/${frame0.file}`;
        imgEl.alt = current.name;
        imgEl.hidden = false;
      } else {
        imgEl.hidden = true;
      }
      metaSlots.forEach((slot, i) => {
        const isCurrent = i === idx;
        slot.classList.toggle('is-active', isCurrent);
        slot.setAttribute('aria-hidden', isCurrent ? 'false' : 'true');
      });
      indexEl.textContent = `${idx + 1} / ${count}`;
    };

    const step = (delta) => {
      idx = (idx + delta + count) % count;
      state.groupIndices.set(group.id, idx);
      syncCard();
    };

    syncCard();

    return h(
      'div',
      { class: 'picker-card picker-card-grouped' },
      h(
        'button',
        {
          type: 'button',
          class: 'picker-card-select',
          onClick: () => {
            const cb = state.onSelect;
            closeExercisePicker();
            cb?.(members[idx].id);
          },
        },
        imgEl,
        metaStack,
      ),
      h(
        'div',
        { class: 'picker-group-nav', role: 'group', 'aria-label': `Cycle ${group.id.replace(/-/g, ' ')} variations` },
        h('button', {
          type: 'button',
          class: 'picker-group-arrow',
          'aria-label': 'Previous variation',
          title: 'Previous variation',
          onClick: () => step(-1),
        }, svgIcon('i-left')),
        indexEl,
        h('button', {
          type: 'button',
          class: 'picker-group-arrow',
          'aria-label': 'Next variation',
          title: 'Next variation',
          onClick: () => step(1),
        }, svgIcon('i-right')),
      ),
    );
  };

  const drawGrid = () => {
    const groups = findExerciseGroups(state.query, state.category);
    if (!groups.length) {
      grid.replaceChildren(h('p', { class: 'picker-empty' }, 'No exercises match your search.'));
      return;
    }

    // Group ordered results by category so section dividers ("─── Arms ───") clearly separate sections.
    const sections = [];
    for (const group of groups) {
      const catId = group.exercises[0].category;
      const last = sections[sections.length - 1];
      if (!last || last.catId !== catId) {
        sections.push({ catId, label: categoryName(catId), items: [group] });
      } else {
        last.items.push(group);
      }
    }

    const nodes = [];
    for (const sec of sections) {
      nodes.push(
        h('div', { class: 'picker-cat-divider', role: 'heading', 'aria-level': '2' },
          h('span', { class: 'picker-cat-line', 'aria-hidden': 'true' }),
          h('span', { class: 'picker-cat-label' }, sec.label),
          h('span', { class: 'picker-cat-line', 'aria-hidden': 'true' }),
        ),
      );
      for (const group of sec.items) {
        if (group.exercises.length > 1) {
          nodes.push(buildGroupedCard(group));
        } else {
          const ex = group.exercises[0];
          const frame0 = ex.frames?.[0];
          nodes.push(
            h(
              'button',
              {
                type: 'button',
                class: 'picker-card',
                onClick: () => {
                  const cb = state.onSelect;
                  closeExercisePicker();
                  cb?.(ex.id);
                },
              },
              frame0 ? h('img', { src: `exercises/${frame0.file}`, alt: ex.name, width: 180, height: 180, loading: 'lazy', decoding: 'async' }) : null,
              h('div', { class: 'picker-card-name' }, ex.name),
              ex.equipment ? h('span', { class: 'equip-text' }, ex.equipment) : null,
            ),
          );
        }
      }
    }
    grid.replaceChildren(...nodes);
  };

  const clearBtn = h('button', {
    type: 'button',
    class: 'icon-btn compact',
    'aria-label': 'Clear search',
    hidden: !state.query,
    onClick: () => {
      state.query = '';
      searchInput.value = '';
      clearBtn.hidden = true;
      drawGrid();
      searchInput.focus();
    },
  }, svgIcon('i-close'));

  const searchInput = h('input', {
    type: 'search',
    value: state.query,
    placeholder: 'Search by exercise or category…',
    'aria-label': 'Search exercises',
    autocomplete: 'off',
    onInput: (ev) => {
      state.query = ev.target.value;
      clearBtn.hidden = !state.query;
      drawGrid();
    },
    onKeydown: (ev) => {
      if (ev.key === 'Enter') ev.preventDefault();
    },
  });

  const catSelect = h('select', {
    class: 'picker-cat-select',
    'aria-label': 'Filter by category',
    onChange: (ev) => {
      state.category = ev.target.value;
      drawGrid();
    },
  },
  h('option', { value: 'all', selected: state.category === 'all' ? '' : null }, 'All categories'),
  ...CATEGORIES.map((c) => h('option', {
    value: c.id,
    selected: state.category === c.id ? '' : null,
  }, c.label)),
  );
  catSelect.value = state.category;

  drawGrid();

  return [
    h('div', { class: 'train-top' },
      h('div', { class: 'train-top-left' },
        h('button', {
          type: 'button',
          class: 'icon-btn compact',
          title: 'Back',
          'aria-label': 'Back',
          onClick: closeExercisePicker,
        }, svgIcon('i-left')),
        h('span', { class: 'train-workout-title' }, 'Add exercise'),
      ),
    ),
    h('div', { class: 'picker-toolbar' },
      h('div', { class: 'picker-search' },
        svgIcon('i-search'),
        searchInput,
        clearBtn,
      ),
      h('div', { class: 'picker-cat-wrap' },
        catSelect,
        svgIcon('i-down'),
      ),
    ),
    grid,
  ];
}

function openWeightDialog({ title = 'Select weight', currentKg = 0, onSelect }) {
  weightCallback = onSelect;
  weightCurrentKg = Number(currentKg) || 0;
  const u = unit();
  const dlg = $('weight-dialog');
  $('weight-dialog-title').textContent = title;
  $('weight-dialog-sub').textContent = u === 'kg'
    ? 'Quick color-coded ranges converted to exact KG, or enter any custom value.'
    : 'Quick color-coded ranges (5–90 lbs), or enter any custom value.';

  const input = $('custom-weight-input');
  input.value = weightCurrentKg > 0 ? weightNumberText(weightCurrentKg, u) : '';
  $('custom-weight-unit').textContent = u;

  const currentPreset = weightPresetFor(weightCurrentKg);
  const bandsEl = $('weight-bands');
  const bwBtn = h(
    'button',
    {
      type: 'button',
      class: `weight-preset-btn weight-bw-btn${weightCurrentKg <= 0 ? ' selected' : ''}`,
      onClick: () => {
        dlg.close();
        if (weightCallback) weightCallback(0);
      },
    },
    h('span', { class: 'weight-rail bordered', 'aria-hidden': 'true', style: '--rail-color: transparent' }),
    h('span', { class: 'weight-preset-text' },
      h('span', { class: 'weight-preset-main' }, 'Bodyweight'),
      h('span', { class: 'weight-preset-sub' }, `0 ${u}`),
    ),
  );
  bandsEl.replaceChildren(bwBtn, ...WEIGHT_BANDS.map((band) => {
    const btns = band.presets.map((preset) => {
      const isSelected = currentPreset && Math.abs(currentPreset.lbs - preset.lbs) < 0.01;
      const rail = h('span', { class: `weight-rail${preset.needsBorder ? ' bordered' : ''}`, 'aria-hidden': 'true' });
      rail.style.setProperty('--rail-color', preset.colorHex);
      const primary = u === 'kg' ? `${weightNumberText(preset.weightKg, 'kg')} kg` : `${preset.lbs} lbs`;
      const secondary = u === 'kg' ? `${preset.lbs} lbs` : preset.adderLabel;
      return h(
        'button',
        {
          type: 'button',
          class: `weight-preset-btn${isSelected ? ' selected' : ''}`,
          onClick: () => {
            dlg.close();
            if (weightCallback) weightCallback(preset.weightKg);
          },
        },
        rail,
        h('span', { class: 'weight-preset-text' },
          h('span', { class: 'weight-preset-main' }, primary),
          h('span', { class: 'weight-preset-sub' }, secondary),
        ),
      );
    });
    return h('div', { class: 'weight-band-row' }, ...btns);
  }));

  dlg.showModal();
  input.focus();
}

function openInspectDialog(ex) {
  if (!ex) return;
  $('inspect-title').textContent = ex.name;
  const metaEl = $('inspect-meta');
  metaEl.className = 'ex-taxonomy';
  metaEl.replaceChildren(
    h('span', { class: 'cat-tag' }, categoryName(ex.category)),
    ex.equipment ? h('span', { class: 'equip-text' }, ex.equipment) : null,
  );
  $('inspect-frames').replaceChildren(...(ex.frames || []).map((frame, i) => h(
    'figure',
    { class: 'inspect-frame' },
    h('img', { src: `exercises/${frame.file}`, alt: `${ex.name} — ${frame.label}` }),
    h('figcaption', {}, `${i + 1}. ${frame.label}`),
  )));
  $('inspect-dialog').showModal();
}

function openImageZoom(file, alt, caption = '') {
  if (!file) return;
  const img = $('zoom-img');
  img.src = `exercises/${file}`;
  img.alt = alt || '';
  const cap = $('zoom-caption');
  cap.textContent = caption;
  cap.hidden = !caption;
  $('zoom-dialog').showModal();
}

const THEME_OPTIONS = [
  { id: 'light', label: 'Light mode', icon: 'i-sun' },
  { id: 'dark', label: 'Dark mode', icon: 'i-moon' },
];

const darkMedia = window.matchMedia('(prefers-color-scheme: dark)');

function resolvedTheme(mode = store.getTheme()) {
  if (mode === 'light' || mode === 'dark') return mode;
  return darkMedia.matches ? 'dark' : 'light';
}

function applyTheme(mode = store.getTheme()) {
  const activeTheme = resolvedTheme(mode);
  const dark = activeTheme === 'dark';
  document.documentElement.dataset.theme = activeTheme;
  const meta = document.querySelector('meta[name="theme-color"]');
  if (meta) meta.setAttribute('content', dark ? '#141614' : '#EFEFE8');
  return activeTheme;
}

function setThemeMode(mode) {
  store.setTheme(mode);
  applyTheme(mode);
}

function setWeightUnit(nextUnit) {
  if (editingWorkoutId && editSnapshot) {
    editSnapshot.plan = { ...editSnapshot.plan, settings: { ...editSnapshot.plan.settings, unit: nextUnit } };
    store.savePlan(touchPlan(editSnapshot.plan));
    plan = { ...plan, settings: { ...plan.settings, unit: nextUnit } };
    if (store.isConnected()) {
      store.setDirty(true);
      scheduleSync();
    }
    render();
    return;
  }
  commitPlan({ ...plan, settings: { ...plan.settings, unit: nextUnit } });
}

function openSettingsDialog() {
  const currentTheme = resolvedTheme();
  $('s-theme').replaceChildren(
    ...THEME_OPTIONS.map((opt) =>
      h('button', {
        type: 'button',
        class: `theme-btn${currentTheme === opt.id ? ' active' : ''}`,
        'aria-label': opt.label,
        title: opt.label,
        'aria-pressed': String(currentTheme === opt.id),
        onClick: () => {
          setThemeMode(opt.id);
          openSettingsDialog();
        },
      }, svgIcon(opt.icon)),
    ),
  );

  const u = unit();
  $('s-unit').replaceChildren(
    h('button', {
      type: 'button',
      class: `choice-btn${u === 'kg' ? ' active' : ''}`,
      'aria-pressed': String(u === 'kg'),
      onClick: () => {
        setWeightUnit('kg');
        openSettingsDialog();
      },
    }, 'Kilograms (KG)'),
    h('button', {
      type: 'button',
      class: `choice-btn${u === 'lbs' ? ' active' : ''}`,
      'aria-pressed': String(u === 'lbs'),
      onClick: () => {
        setWeightUnit('lbs');
        openSettingsDialog();
      },
    }, 'Pounds (LBS)'),
  );

  const connected = store.isConnected();
  const expired = connected && !drive.hasToken();
  $('s-drive-btn-label').textContent = !clientId
    ? 'Set up Google Drive sync'
    : expired
      ? 'Drive sync (Sign in needed)'
      : connected
        ? 'Drive sync (Connected)'
        : 'Connect Google Drive';

  const dlg = $('settings-dialog');
  if (!dlg.open) dlg.showModal();
}

function handleExportJson() {
  const json = createBackupJson(plan, store.loadAllQuarters(), true);
  const blob = new Blob([json], { type: 'application/json' });
  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob);
  a.download = `overfit-backup-${isoDate()}.json`;
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 2000);
  showBanner('Backup exported as JSON.', 'ok');
}

function slugifyFileName(name, fallback) {
  return String(name || '')
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
    .slice(0, 40) || fallback;
}

async function shareWorkoutsJson(workout = null) {
  const json = createShareJson(plan, workout ? workout.id : null);
  const filename = workout
    ? `overfit-${slugifyFileName(workout.name, 'workout')}.json`
    : 'overfit-workout-plan.json';
  const title = workout ? `Share "${workout.name}"` : 'Overfit workout plan';
  const blob = new Blob([json], { type: 'application/json' });

  if (typeof navigator.share === 'function') {
    try {
      const file = new File([blob], filename, { type: 'application/json' });
      if (!navigator.canShare || navigator.canShare({ files: [file] })) {
        await navigator.share({ title, files: [file] });
        return;
      }
    } catch (err) {
      if (err?.name === 'AbortError') return;
    }
  }

  const a = document.createElement('a');
  a.href = URL.createObjectURL(blob);
  a.download = filename;
  a.click();
  setTimeout(() => URL.revokeObjectURL(a.href), 2000);
  showBanner(workout ? `Exported "${workout.name}" to share.` : 'Exported full workout plan to share.', 'ok');
}

let shareTargetWorkout = null;

function duplicateWorkout(wk) {
  if (!wk) return;
  const before = (plan.workouts || []).length;
  plan = store.savePlan(cleanPlan(duplicatePlanWorkout(plan, wk.id)));
  if ((plan.workouts || []).length > before) {
    if (store.isConnected()) {
      store.setDirty(true);
      scheduleSync();
    }
    showBanner(`Duplicated "${wk.name}".`, 'ok');
    render();
  }
}

function openWorkoutOptionsDialog(wk) {
  shareTargetWorkout = wk;
  const total = (plan.workouts || []).length;
  $('share-dialog-title').textContent = wk.name;
  $('share-duplicate').hidden = total >= MAX_WORKOUTS;
  $('share-single-title').textContent = `Share "${wk.name}"`;
  $('share-single-sub').textContent = `Only this workout (${workoutSummaryLine(wk.exercises)}) · no statistics`;
  const allBtn = $('share-all');
  allBtn.hidden = total <= 1;
  $('share-all-sub').textContent = `All ${plural(total, 'workout')} and weekly schedule · no statistics`;
  const dlg = $('share-dialog');
  if (!dlg.open) dlg.showModal();
}

function attachCardInteractions(el, { onClick, onLongPress }) {
  let timer = null;
  let startX = 0;
  let startY = 0;
  let longPressFired = false;
  const cancel = () => {
    if (timer) {
      clearTimeout(timer);
      timer = null;
    }
  };
  el.addEventListener('pointerdown', (ev) => {
    if (ev.button !== 0 || ev.target.closest('button, a, input, select, textarea')) return;
    longPressFired = false;
    startX = ev.clientX;
    startY = ev.clientY;
    cancel();
    timer = setTimeout(() => {
      timer = null;
      longPressFired = true;
      onLongPress();
    }, 500);
  });
  el.addEventListener('pointermove', (ev) => {
    if (!timer) return;
    if (Math.hypot(ev.clientX - startX, ev.clientY - startY) > 10) cancel();
  });
  el.addEventListener('pointerup', cancel);
  el.addEventListener('pointercancel', cancel);
  el.addEventListener('pointerleave', cancel);
  el.addEventListener('click', (ev) => {
    if (ev.target.closest('button, a, input, select, textarea')) return;
    if (longPressFired) {
      longPressFired = false;
      return;
    }
    onClick();
  });
  el.addEventListener('keydown', (ev) => {
    if (ev.target !== el) return;
    if (ev.key === 'Enter' || ev.key === ' ') {
      ev.preventDefault();
      onClick();
    }
  });
  el.addEventListener('contextmenu', (ev) => {
    if (ev.target.closest('button, a, input, select, textarea')) return;
    ev.preventDefault();
    cancel();
    longPressFired = true;
    onLongPress();
  });
}

async function handleImportFile(file) {
  if (!file) return;
  try {
    const text = await file.text();
    const currentQ = quarterForDate(isoDate());
    const bundle = importBackupJson(text, currentQ);
    if (bundle.isShared) {
      const addedCount = (bundle.plan.workouts || []).length;
      plan = store.savePlan(cleanPlan(addSharedWorkouts(plan, bundle.plan)));
      if (store.isConnected()) {
        store.setDirty(true);
        scheduleSync();
      }
      showBanner(`Added ${plural(addedCount, 'shared workout')}.`, 'ok');
      render();
      return;
    }
    plan = store.savePlan(cleanPlan(bundle.plan));
    const importedQuarters = Object.values(bundle.quarters || {});
    for (const q of importedQuarters) store.saveQuarter(q);
    if (store.isConnected()) {
      store.setDirty(true);
      scheduleSync();
    }
    showBanner(`Imported ${plural(plan.workouts.length, 'workout')}${importedQuarters.length ? ' and your workout history' : ''}.`, 'ok');
    render();
  } catch (err) {
    showBanner(err.message || 'Could not import that JSON file.', 'error');
  }
}

// ── Google Drive Sync ───────────────────────────────────────────────────────────────────────

function updateDriveButton() {
  const btn = $('drive-btn');
  const connected = Boolean(clientId) && store.isConnected();
  const expired = connected && !drive.hasToken();
  const on = connected && !expired && syncState !== 'error';
  btn.className = `btn sync${syncState === 'syncing' ? ' busy' : syncState === 'error' || expired ? ' error' : on ? ' connected' : ''}`;
  const label = syncState === 'syncing' ? 'Syncing…' : syncState === 'error' ? 'Sync error' : on ? 'Synced' : expired ? 'Sign in' : 'Sync';
  $('drive-label').textContent = label;
  const last = store.getLastSync();
  btn.title = on && last ? `Google Drive synced ${new Date(last).toLocaleString()}` : `Google Drive: ${label}`;
  btn.setAttribute('aria-label', `Google Drive: ${label}`);
}

function openDriveDialog() {
  const dlg = $('drive-dialog');
  const connected = Boolean(clientId) && store.isConnected();
  const expired = connected && !drive.hasToken();
  const busy = syncState === 'syncing';
  const statusEl = $('drive-status');
  const syncLabelEl = $('drive-sync-label');
  const syncValueEl = $('drive-sync-value');
  const connectBtn = $('drive-connect');
  const disconnectBtn = $('drive-disconnect');

  let pillClass = 'status-pill';
  let statusText = 'Not connected';
  let storageLabel = 'Storage';
  let storageValue = 'This device only';
  let stateMsg = '';

  if (!clientId) {
    statusText = 'Not configured';
    stateMsg = 'Add your Google Cloud Web OAuth Client ID to web/config.js (GOOGLE_CLIENT_ID) to enable Drive sync in the browser.';
  } else if (busy) {
    pillClass = 'status-pill busy';
    statusText = 'Syncing…';
    storageLabel = 'Last sync';
    storageValue = store.getLastSync() ? new Date(store.getLastSync()).toLocaleString() : 'In progress';
  } else if (syncState === 'error') {
    pillClass = 'status-pill error';
    statusText = 'Sync error';
    storageLabel = 'Last sync';
    storageValue = store.getLastSync() ? new Date(store.getLastSync()).toLocaleString() : 'Not synced yet';
    stateMsg = syncError;
  } else if (expired) {
    pillClass = 'status-pill error';
    statusText = 'Sign-in needed';
    storageLabel = 'Last sync';
    storageValue = store.getLastSync() ? new Date(store.getLastSync()).toLocaleString() : 'Not synced yet';
    stateMsg = 'Your Google session expired. Sign in again to keep syncing.';
  } else if (connected) {
    pillClass = 'status-pill ok';
    statusText = 'Synced';
    storageLabel = 'Last sync';
    storageValue = store.getLastSync() ? new Date(store.getLastSync()).toLocaleString() : 'Connected';
  }

  statusEl.className = pillClass;
  statusEl.lastElementChild.textContent = statusText;
  syncLabelEl.textContent = storageLabel;
  syncValueEl.textContent = storageValue;

  const qCount = store.listQuarterKeys().length;
  $('drive-detail').textContent = `Plan + ${plural(qCount, 'history file')}`;
  const stateEl = $('drive-state');
  stateEl.textContent = stateMsg;
  stateEl.classList.toggle('error', syncState === 'error' && Boolean(stateMsg));

  const overwriteBtn = $('drive-overwrite');
  overwriteBtn.hidden = !(connected && syncCanOverwrite && !expired);
  overwriteBtn.disabled = busy;

  connectBtn.textContent = !connected ? 'Connect' : expired ? 'Sign in' : 'Sync now';
  connectBtn.disabled = !clientId || busy;
  disconnectBtn.hidden = !connected;
  disconnectBtn.disabled = busy;
  if (!dlg.open) dlg.showModal();
}

function scheduleSync() {
  if (!clientId || !store.isConnected()) return;
  clearTimeout(syncTimer);
  syncTimer = setTimeout(() => {
    if (drive.hasToken()) runSync(false);
    else updateDriveButton();
  }, 1800);
}

async function runSync(interactive = false, { overwriteUnreadable = false } = {}) {
  if (!clientId) return;
  // Never sync twice at once or upload an uncommitted editor draft; retry once the sync or edit finishes.
  if (syncState === 'syncing' || editingWorkoutId) {
    syncPending = true;
    return;
  }
  syncPending = false;
  const startPlan = plan;
  syncState = 'syncing';
  syncError = '';
  syncCanOverwrite = false;
  updateDriveButton();
  if ($('drive-dialog').open) openDriveDialog();
  try {
    if (!drive.hasToken()) await drive.connect(clientId, interactive);
    const currentQ = quarterForDate(isoDate());
    const result = await drive.syncAll({
      localPlan: startPlan,
      localQuarterKeys: store.listQuarterKeys(),
      loadLocalQuarter: store.loadQuarter,
      saveLocalQuarter: store.saveQuarter,
      removeLocalQuarter: store.removeQuarter,
      firstSync: !store.isSynced(),
      currentQuarter: currentQ,
      overwriteUnreadable,
    });
    // Local changes made while Drive calls were in flight win: keep them and sync again instead of overwriting.
    if (plan === startPlan && !editingWorkoutId) {
      plan = store.savePlan(result.plan);
      store.setSynced(true);
      store.setDirty(false);
    } else {
      syncPending = true;
    }
    store.setConnected(true);
    store.setLastSync(Date.now());
    syncState = 'idle';
  } catch (err) {
    syncState = 'error';
    syncError = err.message || 'Drive sync failed.';
    syncCanOverwrite = Boolean(err?.incompatibleRemote);
    if (interactive) showBanner(syncError, 'error');
  }
  updateDriveButton();
  if ($('drive-dialog').open) openDriveDialog();
  render();
  if (syncPending && syncState === 'idle') scheduleSync();
}

// ── Shared Weekday Strip Renderer ───────────────────────────────────────────────────────────

function renderDayStrip() {
  const todayId = todayWeekdayId();
  return h('div', { class: 'day-strip', role: 'tablist', 'aria-label': 'Days of the week' },
    ...DAYS.map((d) => {
      const isToday = d.id === todayId;
      const isSelected = d.id === selectedDay;
      const dateLabel = shortDayMonth(dateForWeekdayInCurrentWeek(d.id));
      return h(
        'button',
        {
          type: 'button',
          role: 'tab',
          'aria-selected': String(isSelected),
          class: `day-pill${isSelected ? ' active' : ''}${isToday ? ' today' : ''}`,
          onClick: () => {
            selectedDay = d.id;
            render();
          },
        },
        h('span', { class: 'day-short' }, d.shortLabel),
        h('span', { class: 'day-meta' },
          isToday ? h('span', { class: 'today-dot', 'aria-hidden': 'true' }) : null,
          dateLabel,
        ),
      );
    }),
  );
}

// ── TRAIN TAB (Middle / Default) ────────────────────────────────────────────────────────────

function formatPrBadgeText(pr, u) {
  if (pr.isRepsPr || pr.weightKg <= 0) return `PR · ${pr.reps} reps`;
  const wText = weightText(pr.weightKg, u);
  return !pr.isWeightPr && pr.is1RmPr ? `PR · ${wText} × ${pr.reps}` : `PR · ${wText}`;
}

function isSetSkipped(pair) {
  return Boolean(pair && pair[2]);
}

function countLoggedDoneSets(log) {
  let n = 0;
  for (const ex of log.e || []) {
    for (const pair of ex.s || []) {
      if (!isSetSkipped(pair)) n += 1;
    }
  }
  return n;
}

function summarizeLoggedWorkout(log, u) {
  let totalSets = 0;
  let totalVolKg = 0;
  let totalReps = 0;
  for (const ex of log.e || []) {
    for (const pair of ex.s || []) {
      if (isSetSkipped(pair)) continue;
      totalSets += 1;
      totalVolKg += pair[0] * pair[1];
      totalReps += pair[1];
    }
  }
  const loadSummary = totalVolKg > 0 ? volumeText(totalVolKg, u) : `${totalReps} reps`;
  return `${formatDuration(log.d || 0)} · ${plural(totalSets, 'set')} · ${loadSummary}`;
}

function buildRepsChip(reps, { compact = false, skipped = false } = {}) {
  return h('span', {
    class: `weight-chip${compact ? ' compact' : ''}${skipped ? ' skipped' : ''}`,
    title: skipped ? 'Skipped set' : null,
  },
    h('span', {}, `${reps} ${reps === 1 ? 'rep' : 'reps'}`),
  );
}

function renderLoggedSetChips(sets) {
  return h('div', { class: 'summary-sets' },
    ...(sets || []).map((pair) => {
      const [wKg, reps] = pair;
      const skipped = isSetSkipped(pair);
      return wKg > 0
        ? buildWeightChip(wKg, { extraText: `× ${reps}`, compact: true, skipped })
        : buildRepsChip(reps, { compact: true, skipped });
    }),
  );
}

function renderDoneWorkoutDetails(log, prs = []) {
  const u = unit();
  const prByEx = new Map(prs.map((p) => [p.exerciseId, p]));
  return h('div', { class: 'done-details' },
    h('div', { class: 'summary-ex-list' },
      ...(log.e || []).map((logged) => {
        const meta = exercise(logged.x);
        const pr = prByEx.get(logged.x);
        return h('div', { class: 'summary-ex-item' },
          h('div', { class: 'summary-ex-title' },
            meta
              ? h('button', {
                  type: 'button',
                  class: 'ex-name-link',
                  onClick: () => openInspectDialog(meta),
                }, meta.name)
              : h('span', { class: 'ex-name' }, logged.x),
            pr
              ? h('span', {
                  class: 'pr-inline',
                  title: pr.isRepsPr
                    ? `New reps PR (${pr.reps} reps)`
                    : pr.isWeightPr
                      ? 'New heaviest weight PR'
                      : `New estimated 1RM PR (${weightText(pr.est1RmKg, u)} est. 1RM)`,
                }, svgIcon('i-trophy'), formatPrBadgeText(pr, u))
              : null,
          ),
          renderLoggedSetChips(logged.s),
        );
      }),
    ),
  );
}

// ── Shared Full-Screen Exercise Stage (Reused by Active Training & Workout Editor) ──────────

function renderExerciseStage({
  mode, // 'train' | 'edit'
  exercises: exList,
  currentIndex,
  onSelectIndex,
  sets, // [{ weightKg, reps, skipped?, extra? }]
  canAddSet = true,
  onAddSet,
  onChangeWeight,
  onChangeReps,
  onToggleSkip = null,
  onDeleteSet = null,
  onRemoveExercise = null,
  extraSetSubtitle = null,
  stepStatus = null,
  footer = null,
}) {
  const totalEx = exList.length;
  const idx = Math.max(0, Math.min(totalEx - 1, currentIndex || 0));
  const ex = exList[idx];
  const meta = exercise(ex.exerciseId);
  const exDisplayName = meta?.name || ex.exerciseId;

  const slideClass = stageTransition === 'next' ? ' slide-next' : stageTransition === 'prev' ? ' slide-prev' : '';
  stageTransition = null;

  // Responsive horizontal swipe gesture with velocity-aware flick detection.
  let swipeStartX = 0;
  let swipeStartY = 0;
  let swipeStartTime = 0;
  let swipeTracking = false;
  const onStageTouchStart = (ev) => {
    if (totalEx <= 1 || ev.touches.length !== 1) return;
    const t = ev.touches[0];
    swipeStartX = t.clientX;
    swipeStartY = t.clientY;
    swipeStartTime = performance.now();
    swipeTracking = true;
  };
  const onStageTouchEnd = (ev) => {
    if (!swipeTracking || !ev.changedTouches.length) return;
    swipeTracking = false;
    const t = ev.changedTouches[0];
    const dx = t.clientX - swipeStartX;
    const dy = t.clientY - swipeStartY;
    const dt = Math.max(1, performance.now() - swipeStartTime);
    const absX = Math.abs(dx);
    const absY = Math.abs(dy);
    const velocity = absX / dt; // px/ms
    const isHorizontal = absX > absY * 1.15;
    if (isHorizontal && (absX >= 36 || (absX >= 20 && velocity >= 0.3))) {
      if (dx < 0 && idx < totalEx - 1) onSelectIndex(idx + 1);
      else if (dx > 0 && idx > 0) onSelectIndex(idx - 1);
    }
  };
  const onStageTouchCancel = () => { swipeTracking = false; };

  const isEdit = mode === 'edit';
  const canDeleteSet = isEdit ? sets.length > 1 : true;

  return [
    // Step progress bar + exercise stepper navigation (prev/next arrows when 2+ exercises).
    h('div', { class: 'train-progress' },
      h('div', { class: 'train-segments', role: 'tablist', 'aria-label': 'Workout exercises' },
        ...exList.map((item, i) => {
          const itemMeta = exercise(item.exerciseId);
          return h('button', {
            type: 'button',
            role: 'tab',
            'aria-selected': String(i === idx),
            'aria-label': `Exercise ${i + 1}: ${itemMeta?.name || item.exerciseId}${item.done ? ' (completed)' : ''}`,
            title: itemMeta?.name || item.exerciseId,
            class: `train-seg${i === idx ? ' current' : ''}${item.done ? ' done' : ''}`,
            onClick: () => onSelectIndex(i),
          });
        }),
      ),
      totalEx > 1
        ? h('div', { class: 'train-step-nav' },
          h('button', {
            type: 'button',
            class: 'icon-btn',
            'aria-label': 'Previous exercise',
            title: 'Previous exercise',
            disabled: idx <= 0,
            onClick: () => onSelectIndex(idx - 1),
          }, svgIcon('i-left')),
          h('div', { class: 'train-step-label' },
            h('span', {}, `Exercise ${idx + 1} of ${totalEx}`),
            ...(stepStatus || []),
          ),
          h('button', {
            type: 'button',
            class: 'icon-btn',
            'aria-label': 'Next exercise',
            title: 'Next exercise',
            disabled: idx >= totalEx - 1,
            onClick: () => onSelectIndex(idx + 1),
          }, svgIcon('i-right')),
        )
        : null,
    ),

    // Single focused exercise stage with smooth slide transition and horizontal swipe navigation.
    h('section', {
      class: `train-stage${slideClass}`,
      'aria-label': exDisplayName,
      onTouchstart: onStageTouchStart,
      onTouchend: onStageTouchEnd,
      onTouchcancel: onStageTouchCancel,
    },
      h('header', { class: 'train-ex-head' },
        h('div', { class: 'train-ex-title-row' },
          h('h1', { class: 'train-ex-name' }, exDisplayName),
          isEdit && onRemoveExercise
            ? h('button', {
                type: 'button',
                class: 'icon-btn compact danger stage-remove-ex',
                title: 'Remove exercise',
                'aria-label': `Remove ${exDisplayName}`,
                onClick: onRemoveExercise,
              }, svgIcon('i-trash'))
            : null,
        ),
        buildTaxonomy(meta),
      ),

      // Both movement images shown clearly side by side — tapping zooms that single frame.
      meta?.frames?.length
        ? h('div', { class: 'train-frames' },
          ...meta.frames.map((frame, fIdx) => h(
            'button',
            {
              type: 'button',
              class: 'train-frame',
              title: `Zoom ${frame.label}`,
              onClick: () => openImageZoom(frame.file, `${meta.name} — ${frame.label}`, `${fIdx + 1}. ${frame.label}`),
            },
            h('img', { src: `exercises/${frame.file}`, alt: `${meta.name} — ${frame.label}` }),
            h('span', { class: 'train-frame-caption' }, `${fIdx + 1}. ${frame.label}`),
          )),
        )
        : null,

      // Flat hairline-separated sets list — zero nested boxes.
      h('div', { class: 'train-sets' },
        h('div', { class: 'train-sets-head' },
          h('div', { class: 'row-actions' },
            h('span', { class: 'train-sets-title' }, 'Sets'),
            h('span', { class: 'muted small' }, extraSetSubtitle || plural(sets.length, 'set')),
          ),
          h('button', {
            type: 'button',
            class: 'btn subtle small',
            disabled: !canAddSet,
            onClick: onAddSet,
          }, svgIcon('i-plus'), 'Add'),
        ),
        h('div', { class: 'train-set-list' },
          ...sets.map((s, setIdx) => {
            const skipped = Boolean(s.skipped);
            return h('div', { class: `train-set-row${skipped ? ' skipped' : ''}` },
              h('span', { class: 'set-index' }, String(setIdx + 1)),
              meta?.weighted === false
                ? h('span', { class: 'bw-label set-equip' }, 'Bodyweight')
                : buildWeightChip(s.weightKg, {
                    interactive: !skipped,
                    disabled: skipped,
                    onClick: () => openWeightDialog({
                      title: `${exDisplayName} — Set ${setIdx + 1}`,
                      currentKg: s.weightKg,
                      onSelect: (newKg) => onChangeWeight(setIdx, newKg),
                    }),
                  }),
              h('div', { class: 'reps-stepper' },
                h('button', {
                  type: 'button',
                  class: 'step-btn',
                  'aria-label': `Decrease set ${setIdx + 1} reps`,
                  disabled: skipped || s.reps <= 1,
                  onClick: () => onChangeReps(setIdx, Math.max(1, s.reps - 1)),
                }, '−'),
                h('label', { class: 'reps-input-wrap', 'aria-label': `Set ${setIdx + 1} reps` },
                  h('input', {
                    type: 'number',
                    min: 1,
                    max: 200,
                    value: s.reps,
                    disabled: skipped,
                    onChange: (ev) => {
                      const val = Math.max(1, Math.min(200, parseInt(ev.target.value, 10) || 1));
                      onChangeReps(setIdx, val);
                    },
                  }),
                  h('span', {}, 'reps'),
                ),
                h('button', {
                  type: 'button',
                  class: 'step-btn',
                  'aria-label': `Increase set ${setIdx + 1} reps`,
                  disabled: skipped || s.reps >= 200,
                  onClick: () => onChangeReps(setIdx, Math.min(200, s.reps + 1)),
                }, '+'),
              ),
              h('div', { class: 'set-row-actions' },
                !isEdit && onToggleSkip
                  ? h('button', {
                      type: 'button',
                      class: `skip-btn${skipped ? ' is-skipped' : ''}`,
                      'aria-label': skipped ? `Undo skip set ${setIdx + 1}` : `Skip set ${setIdx + 1}`,
                      onClick: () => onToggleSkip(setIdx),
                    }, svgIcon(skipped ? 'i-undo' : 'i-skip'), h('span', {}, skipped ? 'Undo' : 'Skip'))
                  : null,
                onDeleteSet && (isEdit ? canDeleteSet : Boolean(s.extra))
                  ? h('button', {
                      type: 'button',
                      class: 'icon-btn danger set-del-btn',
                      title: isEdit ? 'Remove set' : 'Delete added set',
                      'aria-label': isEdit ? `Remove set ${setIdx + 1}` : `Delete added set ${setIdx + 1}`,
                      onClick: () => onDeleteSet(setIdx),
                    }, svgIcon('i-trash'))
                  : null,
              ),
            );
          }),
        ),
      ),

      footer,
    ),
  ];
}

function renderActiveWorkout() {
  const totalEx = active.exercises.length;
  const idx = Math.max(0, Math.min(totalEx - 1, active.currentIndex || 0));
  const ex = active.exercises[idx];
  const elapsedSec = Math.max(0, Math.floor((Date.now() - Date.parse(active.startedAt)) / 1000));

  const doneCount = active.exercises.filter((e) => e.done).length;
  const completedSetsSoFar = countCompletedSets(active);
  const nextUndoneAfter = nextUndoneExerciseIndex(
    { ...active, exercises: active.exercises.map((e, i) => (i === idx ? { ...e, done: true } : e)) },
    idx,
  );
  const isFinalStep = nextUndoneAfter === -1;
  const activeSetCount = ex.sets.filter((s) => !s.skipped).length;
  const completeLabel = isFinalStep ? 'Finish workout' : 'Complete exercise';

  return [
    // Standard full-screen header: close/discard + title on left, timer + optional Finish on right.
    h('div', { class: 'train-top' },
      h('div', { class: 'train-top-left' },
        h('button', {
          type: 'button',
          class: 'icon-btn compact',
          title: 'Discard workout',
          'aria-label': 'Discard workout',
          onClick: handleDiscardWorkout,
        }, svgIcon('i-close')),
        h('span', { class: 'train-workout-title' }, active.name),
      ),
      h('div', { class: 'train-top-actions' },
        h('button', {
          type: 'button',
          class: `timer-toggle${timerVisible ? ' open' : ''}`,
          'aria-expanded': String(timerVisible),
          'aria-label': timerVisible ? 'Hide workout timer' : 'Show workout timer',
          title: timerVisible ? 'Hide timer' : 'Show timer',
          onClick: () => {
            timerVisible = !timerVisible;
            if (timerVisible) startElapsedTicker(); else stopElapsedTicker();
            render();
          },
        },
        svgIcon('i-clock'),
        timerVisible ? h('span', { id: 'live-elapsed', class: 'timer-value' }, formatDuration(elapsedSec)) : null,
        ),
        completedSetsSoFar > 0 && !isFinalStep
          ? h('button', { type: 'button', class: 'btn primary small', onClick: handleFinishWorkout }, svgIcon('i-check'), 'Finish')
          : null,
      ),
    ),

    ...renderExerciseStage({
      mode: 'train',
      exercises: active.exercises,
      currentIndex: idx,
      onSelectIndex: goToActiveExercise,
      sets: ex.sets,
      canAddSet: ex.sets.length < MAX_SETS,
      extraSetSubtitle: activeSetCount < ex.sets.length
        ? `${activeSetCount} of ${ex.sets.length} active`
        : plural(ex.sets.length, 'set'),
      stepStatus: [
        ex.done ? h('span', { class: 'tag accent' }, svgIcon('i-check'), 'Done') : null,
        doneCount > 0 && !ex.done ? h('span', { class: 'muted small' }, `· ${doneCount} done`) : null,
      ],
      onAddSet: () => mutateActive((a) => {
        const sets = a.exercises[idx].sets;
        if (sets.length >= MAX_SETS) return;
        const prev = sets[sets.length - 1] || { weightKg: 0, reps: 10 };
        sets.push({ weightKg: prev.weightKg, reps: prev.reps, skipped: false, extra: true });
      }),
      onChangeWeight: (setIdx, newKg) => mutateActive((a) => {
        a.exercises[idx].sets[setIdx].weightKg = newKg;
      }),
      onChangeReps: (setIdx, val) => mutateActive((a) => {
        a.exercises[idx].sets[setIdx].reps = val;
      }),
      onToggleSkip: (setIdx) => mutateActive((a) => {
        a.exercises[idx].sets[setIdx].skipped = !a.exercises[idx].sets[setIdx].skipped;
      }),
      onDeleteSet: (setIdx) => mutateActive((a) => {
        a.exercises[idx].sets.splice(setIdx, 1);
      }),
      footer: h('div', { class: 'train-complete-area' },
        h('button', {
          type: 'button',
          class: `complete-check-btn${ex.done ? ' completed' : ''}`,
          'aria-label': completeLabel,
          onClick: handleCompleteCurrentExercise,
        }, svgIcon('i-check', 'complete-check-icon')),
        isFinalStep ? h('span', { class: 'complete-check-caption' }, 'Finish workout') : null,
        activeSetCount === 0
          ? h('span', { class: 'muted small' }, 'All sets skipped — this exercise will not be logged')
          : null,
      ),
    }),
  ];
}

function renderTrainTab() {
  if (active) return renderActiveWorkout();

  const u = unit();
  const dateStr = dateForWeekdayInCurrentWeek(selectedDay);
  const isToday = selectedDay === todayWeekdayId();
  const scheduled = getScheduledWorkouts(selectedDay);
  const scheduledIds = new Set(scheduled.map((w) => w.id));
  const dayLogs = getLogsForDate(dateStr);
  const logByWorkoutId = new Map(dayLogs.map((l) => [l.k, l]));
  const extraLogs = dayLogs.filter((l) => !scheduledIds.has(l.k));
  const prsByEntryKey = dayLogs.length ? workoutPrsForDate(dateStr, store.loadAllQuarters()) : {};
  const doneCount = scheduled.filter((w) => logByWorkoutId.has(w.id)).length + extraLogs.length;

  const subtitle = scheduled.length
    ? `${plural(scheduled.length, 'workout')} scheduled${doneCount ? ` · ${doneCount} done` : ''}`
    : extraLogs.length
      ? `${plural(extraLogs.length, 'workout')} completed`
      : 'Rest day — no workouts scheduled';

  const nodes = [
    renderDayStrip(),
    h('div', { class: 'section-head' },
      h('div', {},
        h('h1', { class: 'section-title' }, isToday ? `Today · ${prettyDate(dateStr)}` : prettyDate(dateStr)),
        h('p', { class: 'section-sub' }, subtitle),
      ),
    ),
  ];

  const renderCardForWorkout = (wk, log) => {
    const prs = log ? (prsByEntryKey[log.entryKey] || []) : [];
    return h('article', { class: `workout-card${log ? ' done' : ''}` },
      h('div', { class: 'workout-head' },
        h('div', { class: 'workout-title-group' },
          h('div', { class: 'row-actions' },
            h('h2', { class: 'workout-name' }, wk ? wk.name : (log.n || 'Workout')),
            log ? h('span', { class: 'tag accent' }, svgIcon('i-check'), 'Done') : null,
            prs.length ? h('span', { class: 'pr-inline' }, svgIcon('i-trophy'), plural(prs.length, 'PR')) : null,
          ),
          h('p', { class: 'muted small' }, log ? summarizeLoggedWorkout(log, u) : workoutSummaryLine(wk.exercises)),
        ),
        wk
          ? h('button', {
              type: 'button',
              class: `btn ${log ? 'subtle' : 'primary'}`,
              onClick: () => handleStartWorkout(wk, selectedDay),
            }, svgIcon('i-play'), log ? 'Redo' : 'Start')
          : null,
      ),
      log
        ? renderDoneWorkoutDetails(log, prs)
        : wk.exercises.length
          ? buildExercisePreview(wk.exercises)
          : h('p', { class: 'muted small' }, 'No exercises added yet. Edit this workout in the Plan tab.'),
    );
  };

  if (scheduled.length || extraLogs.length) {
    nodes.push(h('div', { class: 'workout-grid' },
      ...scheduled.map((wk) => renderCardForWorkout(wk, logByWorkoutId.get(wk.id) || null)),
      ...extraLogs.map((log) => {
        const template = (plan.workouts || []).find((w) => w.id === log.k) || null;
        return renderCardForWorkout(template, log);
      }),
    ));
  } else {
    const extraWorkouts = (plan.workouts || []).filter((w) => w.exercises.length > 0);
    nodes.push(h('div', { class: 'empty-state' },
      svgIcon('i-calendar'),
      h('h2', {}, 'Rest day'),
      h('p', { class: 'muted small' }, extraWorkouts.length
        ? 'Assign workouts to this weekday in Plan, or start any saved workout below.'
        : 'Create a workout in Plan and assign it to this weekday.'),
      h('div', { class: 'row-actions' },
        h('button', { type: 'button', class: 'btn primary', onClick: () => { currentTab = 'plan'; render(); } }, svgIcon('i-plan'), 'Open Plan'),
      ),
      extraWorkouts.length
        ? h('div', { class: 'row-actions', style: 'margin-top: 6px; justify-content: center;' },
            ...extraWorkouts.map((wk) => h('button', {
              type: 'button',
              class: 'btn small subtle',
              onClick: () => handleStartWorkout(wk, selectedDay),
            }, svgIcon('i-play'), `Start ${wk.name}`)),
          )
        : null,
    ));
  }

  return nodes;
}

// ── PLAN TAB (Left — Compact Overview + Full-Screen Unified Workout Editor) ─────────────────

function renderWorkoutEditor() {
  const wk = editingWorkoutId ? getWorkoutById(editingWorkoutId) : null;
  if (!wk) {
    editingWorkoutId = null;
    editSnapshot = null;
    editExerciseIndex = null;
    return renderPlanTab();
  }

  const isNewDraft = Boolean(editSnapshot?.isNew && editingWorkoutId === editSnapshot.workoutId);
  const exercisesList = wk.exercises || [];
  const hasExercises = exercisesList.length > 0;
  const assignedDays = new Set(getDaysForWorkout(wk.id));
  const canAddExercise = exercisesList.length < MAX_EXERCISES;
  const inExerciseStage = hasExercises && editExerciseIndex !== null;

  if (inExerciseStage) {
    const idx = Math.max(0, Math.min(exercisesList.length - 1, editExerciseIndex));
    editExerciseIndex = idx;
    const item = exercisesList[idx];
    const stageSets = (item.sets || []).map((pair) => ({
      weightKg: pair[0] || 0,
      reps: pair[1] || 10,
    }));

    return [
      // Standard full-screen header: Back + read-only workout name on left, Add + Save on right.
      h('div', { class: 'train-top' },
        h('div', { class: 'train-top-left' },
          h('button', {
            type: 'button',
            class: 'icon-btn compact',
            title: 'Back to workout',
            'aria-label': 'Back to workout',
            onClick: exitEditExerciseStage,
          }, svgIcon('i-left')),
          h('span', { class: 'train-workout-title' }, wk.name || 'Workout'),
        ),
        h('div', { class: 'train-top-actions' },
          h('button', {
            type: 'button',
            class: 'icon-btn compact',
            title: 'Add exercise',
            'aria-label': 'Add exercise',
            disabled: !canAddExercise,
            onClick: () => openExercisePicker((exId) => addExerciseToWorkout(wk.id, exId)),
          }, svgIcon('i-plus')),
          h('button', { type: 'button', class: 'btn primary small', onClick: saveWorkoutEdit }, svgIcon('i-check'), 'Save'),
        ),
      ),

      ...renderExerciseStage({
        mode: 'edit',
        exercises: exercisesList,
        currentIndex: idx,
        onSelectIndex: goToEditExercise,
        sets: stageSets,
        canAddSet: stageSets.length < MAX_SETS,
        onAddSet: () => mutatePlannedSets(wk.id, item.id, (list) => {
          if (list.length >= MAX_SETS) return list;
          const prev = list[list.length - 1] || [0, 10];
          return [...list, [prev[0], prev[1]]];
        }),
        onChangeWeight: (setIdx, newKg) => mutatePlannedSets(wk.id, item.id, (list) => {
          if (list[setIdx]) list[setIdx][0] = newKg;
          return list;
        }),
        onChangeReps: (setIdx, val) => mutatePlannedSets(wk.id, item.id, (list) => {
          if (list[setIdx]) list[setIdx][1] = val;
          return list;
        }),
        onDeleteSet: (setIdx) => mutatePlannedSets(wk.id, item.id, (list) => {
          if (list.length <= 1) return list;
          list.splice(setIdx, 1);
          return list;
        }),
        onRemoveExercise: () => removePlannedExercise(wk.id, item.id),
      }),
    ];
  }

  // Standard full-screen header: Back/discard + screen title on left, Save on right.
  return [
    h('div', { class: 'train-top' },
      h('div', { class: 'train-top-left' },
        h('button', {
          type: 'button',
          class: 'icon-btn compact',
          title: 'Close editor',
          'aria-label': 'Close editor',
          onClick: discardWorkoutEdit,
        }, svgIcon('i-left')),
        h('span', { class: 'train-workout-title' }, isNewDraft ? 'New workout' : 'Edit workout'),
      ),
      h('div', { class: 'train-top-actions' },
        h('button', { type: 'button', class: 'btn primary small', onClick: saveWorkoutEdit }, svgIcon('i-check'), 'Save'),
      ),
    ),

    h('section', { class: 'edit-details' },
      h('div', { class: 'edit-field' },
        h('label', { class: 'field-caption', for: 'edit-workout-name' }, 'Workout name'),
        h('input', {
          id: 'edit-workout-name',
          type: 'text',
          class: 'workout-name-input',
          value: wk.name,
          maxlength: 60,
          placeholder: 'e.g. Push & Forearms',
          onInput: (ev) => updateWorkoutNameDraft(wk.id, ev.target.value),
        }),
      ),

      h('div', { class: 'edit-field' },
        h('span', { class: 'field-caption' }, 'Weekly schedule'),
        h('div', { class: 'day-assign-row' },
          ...DAYS.map((d) => {
            const isOn = assignedDays.has(d.id);
            return h('button', {
              type: 'button',
              class: `day-chip${isOn ? ' assigned' : ''}`,
              onClick: () => toggleWorkoutOnDay(wk.id, d.id),
            }, d.shortLabel);
          }),
        ),
      ),

      h('div', { class: 'edit-field' },
        h('div', { class: 'train-sets-head' },
          h('div', { class: 'row-actions' },
            h('span', { class: 'train-sets-title' }, 'Exercises'),
            h('span', { class: 'muted small' }, workoutSummaryLine(exercisesList)),
          ),
          hasExercises
            ? h('button', {
                type: 'button',
                class: 'btn subtle small',
                disabled: !canAddExercise,
                onClick: () => openExercisePicker((exId) => addExerciseToWorkout(wk.id, exId)),
              }, svgIcon('i-plus'), 'Add')
            : null,
        ),
        hasExercises
          ? h('div', { class: 'ex-list' },
              ...exercisesList.map((item, idx) => {
                const meta = exercise(item.exerciseId);
                const exName = meta?.name || item.exerciseId;
                const canDrag = exercisesList.length > 1;
                return h('div', { class: 'ex-row', dataset: { exItemId: item.id } },
                  h('button', {
                    type: 'button',
                    class: 'drag-handle',
                    disabled: !canDrag,
                    title: canDrag ? 'Drag to reorder' : 'Add another exercise to reorder',
                    'aria-label': `Drag to reorder ${exName}`,
                    onPointerdown: (ev) => startExerciseDrag(ev, wk.id, idx),
                    onKeydown: (ev) => {
                      if (!canDrag) return;
                      const list = ev.currentTarget.closest('.ex-list');
                      if (ev.key === 'ArrowUp' && idx > 0) {
                        ev.preventDefault();
                        reorderPlannedExercise(wk.id, idx, idx - 1);
                        list?.querySelectorAll('.drag-handle')[idx - 1]?.focus();
                      } else if (ev.key === 'ArrowDown' && idx < exercisesList.length - 1) {
                        ev.preventDefault();
                        reorderPlannedExercise(wk.id, idx, idx + 1);
                        list?.querySelectorAll('.drag-handle')[idx + 1]?.focus();
                      }
                    },
                  }, svgIcon('i-drag')),
                  h('button', {
                    type: 'button',
                    class: 'ex-row-open',
                    title: `Edit sets for ${exName}`,
                    onClick: () => goToEditExercise(idx),
                  },
                    h('span', { class: 'ex-order-idx' }, String(idx + 1)),
                    h('span', { class: 'ex-row-info' },
                      h('span', { class: 'ex-name' }, exName),
                      h('span', { class: 'muted small' }, plannedSetsSummary(item.sets)),
                    ),
                    svgIcon('i-right', 'icon ex-row-chevron'),
                  ),
                  h('button', {
                    type: 'button',
                    class: 'icon-btn compact danger',
                    title: 'Remove exercise',
                    'aria-label': `Remove ${exName}`,
                    onClick: () => removePlannedExercise(wk.id, item.id),
                  }, svgIcon('i-trash')),
                );
              }),
            )
          : h('div', { class: 'empty-state' },
              svgIcon('i-dumbbell'),
              h('h2', {}, 'No exercises yet'),
              h('p', { class: 'muted small' }, 'Add exercises and customize weights and reps for every set.'),
              h('button', {
                type: 'button',
                class: 'btn primary',
                onClick: () => openExercisePicker((exId) => addExerciseToWorkout(wk.id, exId)),
              }, svgIcon('i-plus'), 'Add exercise'),
            ),
      ),

      !isNewDraft
        ? h('div', { class: 'edit-danger-foot' },
            h('button', {
              type: 'button',
              class: 'btn subtle small danger-text',
              onClick: () => deleteWorkoutTemplate(wk),
            }, svgIcon('i-trash'), 'Delete workout'),
          )
        : null,
    ),
  ];
}

function renderPlanTab() {
  const workouts = plan.workouts || [];
  const savedCount = workouts.length;
  const orderedSaved = sortedPlanWorkouts(plan, planSort);

  const sortSelect = h('select', {
    'aria-label': 'Sort workouts',
    onChange: (ev) => { savePlanSort(ev.target.value); render(); },
  }, ...PLAN_SORT_OPTIONS.map((opt) => {
    const el = h('option', { value: opt.id }, opt.label);
    if (opt.id === planSort) el.selected = true;
    return el;
  }));

  const nodes = [
    h('div', { class: 'section-head' },
      h('h1', { class: 'section-title' }, 'Workouts'),
      h('div', { class: 'row-actions' },
        savedCount > 1
          ? h('label', { class: 'sort-control', title: 'Sort workouts' },
              svgIcon('i-sort'),
              sortSelect,
            )
          : null,
        h('button', {
          type: 'button',
          class: 'btn primary',
          disabled: savedCount >= MAX_WORKOUTS,
          title: savedCount >= MAX_WORKOUTS ? `Limit of ${MAX_WORKOUTS} workouts reached` : null,
          onClick: createWorkout,
        }, svgIcon('i-plus'), 'New workout'),
      ),
    ),
  ];

  if (!savedCount) {
    nodes.push(h('div', { class: 'empty-state' },
      svgIcon('i-dumbbell'),
      h('h2', {}, 'No saved workouts yet'),
      h('p', { class: 'muted small' }, 'Create your first workout to get started.'),
    ));
    return nodes;
  }

  nodes.push(h('div', { class: 'workout-grid' },
    ...orderedSaved.map((wk) => {
      const assignedDays = new Set(getDaysForWorkout(wk.id));
      const card = h('article', {
        class: 'workout-card clickable-card shareable',
        role: 'button',
        tabindex: '0',
        'aria-label': `Edit ${wk.name}`,
        title: 'Click to edit · long-press or right-click for more options',
      },
        h('div', { class: 'workout-head compact' },
          h('h3', { class: 'workout-name' }, wk.name),
        ),
        h('div', { class: 'plan-meta-row' },
          assignedDays.size
            ? DAYS.filter((d) => assignedDays.has(d.id))
                .map((d) => h('span', { class: 'day-chip assigned readonly' }, d.shortLabel))
            : h('span', { class: 'plan-meta-text' }, 'Unscheduled'),
          h('span', { class: 'plan-meta-text' }, `· ${workoutSummaryLine(wk.exercises)}`),
        ),
        wk.exercises.length
          ? buildExercisePreview(wk.exercises, { interactive: false })
          : null,
      );
      attachCardInteractions(card, {
        onClick: () => beginWorkoutEdit(wk.id),
        onLongPress: () => openWorkoutOptionsDialog(wk),
      });
      return card;
    }),
  ));

  return nodes;
}

// ── STATISTICS TAB (Right) ──────────────────────────────────────────────────────────────────

function renderStatsTab() {
  const u = unit();
  const quarters = store.loadAllQuarters();
  const summary = statsSummary(quarters, selectedRange, isoDate());

  const prs = summary.prs || [];
  if (!selectedStatExercise || !EXERCISES.some((e) => e.id === selectedStatExercise)) {
    selectedStatExercise = prs[0]?.exerciseId || EXERCISES[0]?.id || null;
  }

  const nodes = [
    h('div', { class: 'section-head' },
      h('div', {},
        h('h1', { class: 'section-title' }, 'Statistics & Personal Records'),
        h('p', { class: 'section-sub' }, 'Personal records, progression charts, and workout history.'),
      ),
      h('div', { class: 'chips', role: 'tablist', 'aria-label': 'Time range' },
        ...STAT_RANGES.map((r) => h('button', {
          type: 'button',
          class: `chip${selectedRange === r.id ? ' active' : ''}`,
          onClick: () => { selectedRange = r.id; historyPage = 1; render(); },
        }, r.label)),
      ),
    ),

    // KPI Cards
    h('div', { class: 'kpi-grid' },
      h('div', { class: 'kpi-card' },
        h('span', { class: 'kpi-label' }, 'Workouts'),
        h('span', { class: 'kpi-val' }, String(summary.totalWorkouts || 0)),
        h('span', { class: 'kpi-sub' }, plural(summary.activeDays || 0, 'active day')),
      ),
      h('div', { class: 'kpi-card' },
        h('span', { class: 'kpi-label' }, 'Completed Sets'),
        h('span', { class: 'kpi-val' }, String(summary.totalSets || 0)),
        h('span', { class: 'kpi-sub' }, `${plural(prs.length, 'exercise')} tracked`),
      ),
      h('div', { class: 'kpi-card' },
        h('span', { class: 'kpi-label' }, 'Total Volume'),
        h('span', { class: 'kpi-val' }, volumeText(summary.totalVolumeKg || 0, u)),
        h('span', { class: 'kpi-sub' }, 'weight × reps'),
      ),
      h('div', { class: 'kpi-card' },
        h('span', { class: 'kpi-label' }, 'Weekly Streak'),
        h('span', { class: 'kpi-val' }, plural(summary.currentStreakWeeks || 0, 'week')),
        h('span', { class: 'kpi-sub' }, 'in a row with a workout'),
      ),
    ),
  ];

  // Exercise Progression Chart
  const progressChartBox = h('div', { class: 'chart-box' });
  const activePoints = selectedStatExercise ? (summary.series?.[selectedStatExercise] || []) : [];
  const selectedMeta = selectedStatExercise ? exercise(selectedStatExercise) : null;
  const isWeightlessSelected = (selectedMeta?.weighted === false) || (activePoints.length > 0 && activePoints.every((p) => (p.maxWeightKg || 0) <= 0));
  const metricChoices = isWeightlessSelected
    ? [['maxWeight', 'Max Reps'], ['volume', 'Total Reps']]
    : [['maxWeight', 'Max Weight'], ['est1Rm', 'Est. 1RM'], ['volume', 'Volume']];
  if (isWeightlessSelected && selectedStatMetric === 'est1Rm') selectedStatMetric = 'maxWeight';
  renderProgressChart(progressChartBox, activePoints, { unit: u, metric: selectedStatMetric, weightless: isWeightlessSelected });

  const exSelect = h('select', {
    class: 'chart-ex-select',
    'aria-label': 'Select exercise for progression chart',
    onChange: (ev) => { selectedStatExercise = ev.target.value; render(); },
  },
    ...EXERCISES.map((ex) => {
      const opt = h('option', { value: ex.id }, ex.name);
      if (ex.id === selectedStatExercise) opt.selected = true;
      return opt;
    }),
  );

  nodes.push(h('section', { class: 'card' },
    h('div', { class: 'section-head' },
      h('div', {},
        h('h2', { class: 'workout-name' }, 'Exercise Progression'),
        h('p', { class: 'muted small' }, 'Track progression and PR peaks over time.'),
      ),
      h('div', { class: 'chart-controls' },
        exSelect,
        h('div', { class: 'chips' },
          ...metricChoices.map(([id, label]) => h('button', {
            type: 'button',
            class: `chip${selectedStatMetric === id ? ' active' : ''}`,
            onClick: () => { selectedStatMetric = id; render(); },
          }, label)),
        ),
      ),
    ),
    progressChartBox,
  ));

  // Collapsible Personal Records Dropdown with Category Filter
  const filteredPrs = prCategory === 'all'
    ? prs
    : prs.filter((pr) => exercise(pr.exerciseId)?.category === prCategory);

  nodes.push(h('section', { class: 'card' },
    h('button', {
      type: 'button',
      class: 'pr-toggle',
      'aria-expanded': String(prOpen),
      onClick: () => { prOpen = !prOpen; render(); },
    },
      h('div', { class: 'pr-toggle-title' },
        h('h2', { class: 'workout-name' }, 'Personal Records'),
        h('span', { class: 'tag gold' }, svgIcon('i-trophy'), String(prs.length)),
      ),
      h('span', { class: 'pr-toggle-action' },
        prOpen ? 'Hide' : 'Show',
        svgIcon(prOpen ? 'i-up' : 'i-down'),
      ),
    ),
    prOpen
      ? h('div', { class: 'pr-dropdown-body' },
          h('div', { class: 'chips', role: 'tablist', 'aria-label': 'Filter personal records by category' },
            h('button', {
              type: 'button',
              class: `chip${prCategory === 'all' ? ' active' : ''}`,
              onClick: () => { prCategory = 'all'; render(); },
            }, 'All'),
            ...CATEGORIES.map((c) => h('button', {
              type: 'button',
              class: `chip${prCategory === c.id ? ' active' : ''}`,
              onClick: () => { prCategory = c.id; render(); },
            }, c.label)),
          ),
          h('div', { class: 'pr-content' },
            filteredPrs.length
              ? h('div', { class: 'pr-list' },
                  ...filteredPrs.map((pr) => {
                    const meta = exercise(pr.exerciseId);
                    const weightless = meta?.weighted === false || pr.maxWeightKg <= 0;
                    return h('button', {
                      type: 'button',
                      class: `pr-card${selectedStatExercise === pr.exerciseId ? ' selected' : ''}`,
                      onClick: () => { selectedStatExercise = pr.exerciseId; render(); },
                    },
                    h('div', { class: 'ex-body' },
                      h('div', { class: 'ex-head' },
                        h('span', { class: 'ex-name' }, meta?.name || pr.exerciseId),
                        h('span', { class: 'tag gold' }, svgIcon('i-trophy'), 'PR'),
                      ),
                      h('div', { class: 'ex-meta' },
                        weightless
                          ? buildRepsChip(pr.maxReps || pr.repsAtMax)
                          : buildWeightChip(pr.maxWeightKg, { extraText: `× ${pr.repsAtMax}` }),
                      ),
                      h('span', { class: 'muted small' }, weightless
                        ? `Best set · ${pr.maxRepsDate || pr.maxWeightDate}`
                        : `Est. 1RM ${weightText(pr.best1RmKg, u)} · ${pr.maxWeightDate}`),
                    ));
                  }),
                )
              : h('p', { class: 'muted small' }, prs.length
                  ? 'No personal records in this category yet.'
                  : 'Complete your first workout in Train to record Personal Records.'),
          ),
        )
      : null,
  ));

  // Frequency + Body-part Volume
  const freqBox = h('div', { class: 'chart-box' });
  renderFrequencyChart(freqBox, summary.frequency || []);

  const cats = summary.categories || [];
  const maxCatSets = Math.max(1, ...cats.map((c) => c.sets));

  nodes.push(h('div', { class: 'stats-grid' },
    h('section', { class: 'card' },
      h('h2', { class: 'workout-name' }, 'Workout Frequency'),
      freqBox,
    ),
    h('section', { class: 'card' },
      h('h2', { class: 'workout-name' }, 'Muscle Group Volume'),
      cats.length
        ? h('div', { class: 'cat-bars' },
            ...cats.map((c) => h('div', { class: 'cat-bar-row' },
              h('div', { class: 'cat-bar-head' },
                h('span', {}, categoryName(c.category)),
                h('span', { class: 'muted' }, plural(c.sets, 'set')),
              ),
              h('div', { class: 'cat-track' },
                h('div', { class: 'cat-fill', style: `width: ${Math.round((c.sets / maxCatSets) * 100)}%` }),
              ),
            )),
          )
        : h('p', { class: 'chart-empty' }, 'No muscle group data in this range.'),
    ),
  ));

  // Paginated Workout History with easy delete
  const recent = summary.logs || [];
  const totalPages = Math.max(1, Math.ceil(recent.length / HISTORY_PAGE_SIZE));
  const safePage = Math.min(Math.max(1, historyPage), totalPages);
  historyPage = safePage;
  const startIdx = (safePage - 1) * HISTORY_PAGE_SIZE;
  const pageLogs = recent.slice(startIdx, startIdx + HISTORY_PAGE_SIZE);

  nodes.push(h('section', { class: 'card' },
    h('div', { class: 'section-head' },
      h('div', {},
        h('h2', { class: 'workout-name' }, 'Workout History'),
        h('p', { class: 'muted small' }, recent.length
          ? `Showing ${startIdx + 1}–${startIdx + pageLogs.length} of ${plural(recent.length, 'session')}. Delete any individual session if logged by mistake.`
          : 'No workouts recorded yet.'),
      ),
    ),
    pageLogs.length
      ? h('div', { class: 'history-list' },
          ...pageLogs.map((log) => {
            const doneSets = countLoggedDoneSets(log);
            return h('div', { class: 'history-row' },
              h('div', { class: 'history-row-head' },
                h('div', { class: 'history-row-top' },
                  h('span', { class: 'ex-name' }, log.n || 'Workout'),
                  h('button', {
                    type: 'button',
                    class: 'icon-btn compact danger',
                    title: 'Delete workout log',
                    'aria-label': `Delete ${log.n || 'Workout'} on ${log.date}`,
                    onClick: () => handleDeleteLoggedWorkout(log.entryKey, log.n || 'Workout', log.date),
                  }, svgIcon('i-trash')),
                ),
                h('div', { class: 'history-row-meta' },
                  h('span', { class: 'history-date' }, log.date),
                  h('span', {}, `· ${formatDuration(log.d || 0)} · ${plural(doneSets, 'set')} · ${plural((log.e || []).length, 'exercise')}`),
                ),
              ),
              (log.e || []).length
                ? h('div', { class: 'summary-ex-list' },
                    ...(log.e || []).map((logged) => {
                      const meta = exercise(logged.x);
                      return h('div', { class: 'summary-ex-item' },
                        meta
                          ? h('button', {
                              type: 'button',
                              class: 'ex-name-link',
                              onClick: () => openInspectDialog(meta),
                            }, meta.name)
                          : h('span', { class: 'ex-name' }, logged.x),
                        renderLoggedSetChips(logged.s),
                      );
                    }),
                  )
                : null,
            );
          }),
        )
      : null,
    totalPages > 1
      ? h('div', { class: 'pagination', role: 'navigation', 'aria-label': 'Workout history pagination' },
          h('button', {
            type: 'button',
            class: 'btn small',
            disabled: safePage <= 1,
            onClick: () => { historyPage = Math.max(1, safePage - 1); render(); },
          }, svgIcon('i-left'), 'Prev'),
          h('span', { class: 'pagination-info' }, `Page ${safePage} of ${totalPages}`),
          h('button', {
            type: 'button',
            class: 'btn small',
            disabled: safePage >= totalPages,
            onClick: () => { historyPage = Math.min(totalPages, safePage + 1); render(); },
          }, 'Next', svgIcon('i-right')),
        )
      : null,
  ));

  return nodes;
}

// ── Top-level Render ────────────────────────────────────────────────────────────────────────

function render() {
  const isTraining = Boolean(active);
  const isEditing = !isTraining && Boolean(editingWorkoutId && getWorkoutById(editingWorkoutId));
  if (!isTraining && editingWorkoutId && !isEditing) {
    editingWorkoutId = null;
    editSnapshot = null;
  }
  const fullScreen = isTraining || isEditing;
  document.body.classList.toggle('is-fullscreen', fullScreen);
  document.body.classList.toggle('is-picker-open', Boolean(pickerState));

  // Keep Wake Lock strictly for active training (never edit mode) to save battery.
  syncWakeLock(isTraining);

  const navPlan = $('nav-plan');
  const navTrain = $('nav-train');
  const navStats = $('nav-stats');
  const settingsBtn = $('settings-btn');

  navPlan.classList.toggle('active', currentTab === 'plan');
  navTrain.classList.toggle('active', currentTab === 'train');
  navStats.classList.toggle('active', currentTab === 'stats');

  navPlan.disabled = fullScreen;
  navStats.disabled = fullScreen;
  settingsBtn.disabled = fullScreen;

  const app = $('app');
  if (isTraining) app.replaceChildren(...renderActiveWorkout());
  else if (pickerState) app.replaceChildren(...renderExercisePickerView());
  else if (isEditing) app.replaceChildren(...renderWorkoutEditor());
  else if (currentTab === 'plan') app.replaceChildren(...renderPlanTab());
  else if (currentTab === 'stats') app.replaceChildren(...renderStatsTab());
  else app.replaceChildren(...renderTrainTab());
}

// ── Wiring & Boot ───────────────────────────────────────────────────────────────────────────

function bindEvents() {
  window.addEventListener('popstate', () => {
    if (pickerState) { pickerState = null; render(); }
  });
  document.addEventListener('keydown', (ev) => {
    if (document.querySelector('dialog[open]')) return;
    if (ev.key === 'Escape') {
      if (pickerState) closeExercisePicker();
      else if (editingWorkoutId && editExerciseIndex !== null) exitEditExerciseStage();
      else if (editingWorkoutId) discardWorkoutEdit();
      return;
    }
    if ((ev.key === 'ArrowLeft' || ev.key === 'ArrowRight') && !ev.altKey && !ev.ctrlKey && !ev.metaKey && !ev.shiftKey) {
      const target = ev.target;
      if (target && (target.matches?.('input, textarea, select') || target.isContentEditable)) return;
      const delta = ev.key === 'ArrowRight' ? 1 : -1;
      if (active && (active.exercises?.length || 0) > 1) {
        const next = Math.max(0, Math.min(active.exercises.length - 1, (active.currentIndex || 0) + delta));
        if (next !== (active.currentIndex || 0)) {
          ev.preventDefault();
          goToActiveExercise(next);
        }
      } else if (!pickerState && editingWorkoutId && editExerciseIndex !== null) {
        const wk = getWorkoutById(editingWorkoutId);
        const total = wk?.exercises?.length || 0;
        if (total > 1) {
          const next = Math.max(0, Math.min(total - 1, editExerciseIndex + delta));
          if (next !== editExerciseIndex) {
            ev.preventDefault();
            goToEditExercise(next);
          }
        }
      }
    }
  });
  $('nav-plan').addEventListener('click', () => {
    if (active || editingWorkoutId) return;
    pickerState = null;
    currentTab = 'plan';
    render();
  });
  $('nav-train').addEventListener('click', () => {
    if (active || editingWorkoutId) return;
    pickerState = null;
    currentTab = 'train';
    render();
  });
  $('nav-stats').addEventListener('click', () => {
    if (active || editingWorkoutId) return;
    pickerState = null;
    currentTab = 'stats';
    render();
  });
  $('settings-btn').addEventListener('click', () => {
    if (active || editingWorkoutId) return;
    openSettingsDialog();
  });
  $('drive-btn').addEventListener('click', openDriveDialog);
  $('s-drive-open').addEventListener('click', () => {
    $('settings-dialog').close();
    openDriveDialog();
  });
  $('s-export').addEventListener('click', handleExportJson);
  $('s-import').addEventListener('click', () => $('import-file').click());
  $('import-file').addEventListener('change', (ev) => {
    const file = ev.target.files?.[0];
    ev.target.value = '';
    if (file) {
      $('settings-dialog').close();
      handleImportFile(file);
    }
  });

  // Custom weight apply inside weight picker dialog
  const applyCustomWeight = () => {
    const raw = parseFloat($('custom-weight-input').value);
    const kg = Number.isFinite(raw) && raw >= 0 ? convertToKg(raw, unit()) : 0;
    $('weight-dialog').close();
    if (weightCallback) weightCallback(kg);
  };
  $('custom-weight-apply').addEventListener('click', applyCustomWeight);
  $('custom-weight-input').addEventListener('keydown', (ev) => {
    if (ev.key === 'Enter') {
      ev.preventDefault();
      applyCustomWeight();
    }
  });

  // Workout options dialog buttons (duplicate & share)
  $('share-duplicate').addEventListener('click', () => {
    const target = shareTargetWorkout;
    $('share-dialog').close();
    if (target) duplicateWorkout(target);
  });
  $('share-single').addEventListener('click', () => {
    const target = shareTargetWorkout;
    $('share-dialog').close();
    if (target) shareWorkoutsJson(target);
  });
  $('share-all').addEventListener('click', () => {
    $('share-dialog').close();
    shareWorkoutsJson(null);
  });

  // Google Drive dialog buttons
  $('drive-connect').addEventListener('click', () => runSync(true));
  $('drive-overwrite').addEventListener('click', async () => {
    const ok = await confirmAction({
      title: 'Replace unreadable cloud file?',
      message: "Overwrites any unreadable Overfit file in Google Drive with this device's data. Valid workout history stays intact.",
      okLabel: 'Replace cloud file',
    });
    if (ok) runSync(true, { overwriteUnreadable: true });
  });
  $('drive-disconnect').addEventListener('click', async () => {
    await drive.disconnect().catch(() => {}); // revoking needs Google's script; disconnect locally even when offline
    store.setConnected(false);
    store.setSynced(false);
    store.setDirty(false);
    syncState = 'idle';
    syncError = '';
    syncCanOverwrite = false;
    updateDriveButton();
    $('drive-dialog').close();
    showBanner('Disconnected from Google Drive.');
  });

  // Close single-image zoom lightbox on click anywhere.
  $('zoom-dialog').addEventListener('click', () => $('zoom-dialog').close());

  // Close blurred modal dialogs when clicking outside the dialog box.
  for (const dlg of document.querySelectorAll('dialog.dialog')) {
    let pointerDownOnBackdrop = false;
    dlg.addEventListener('pointerdown', (ev) => {
      if (ev.target !== dlg) { pointerDownOnBackdrop = false; return; }
      const r = dlg.getBoundingClientRect();
      pointerDownOnBackdrop = ev.clientX < r.left || ev.clientX > r.right || ev.clientY < r.top || ev.clientY > r.bottom;
    });
    dlg.addEventListener('click', (ev) => {
      if (!pointerDownOnBackdrop || ev.target !== dlg) return;
      pointerDownOnBackdrop = false;
      const r = dlg.getBoundingClientRect();
      if (ev.clientX < r.left || ev.clientX > r.right || ev.clientY < r.top || ev.clientY > r.bottom) {
        dlg.close('cancel');
      }
    });
  }

  // Follow OS theme changes until the user picks Light or Dark explicitly
  darkMedia.addEventListener('change', () => {
    applyTheme();
    if ($('settings-dialog').open) openSettingsDialog();
  });

  // Sync across tabs in the same browser
  window.addEventListener('storage', (ev) => {
    const key = ev.key; // null when another tab cleared storage
    store.invalidateCache(key);
    applyTheme();
    updateDriveButton();
    if ($('settings-dialog').open) openSettingsDialog();
    if ($('drive-dialog').open) openDriveDialog();
    if (key !== null && !store.isDataKey(key)) return;
    if ((key === null || key === store.PLAN_KEY) && !editingWorkoutId) plan = store.loadPlan();
    if (key === null || key === store.ACTIVE_KEY) active = store.loadActiveWorkout();
    render();
  });

  // Auto-sync on return to tab or reconnect when Drive session is active; re-acquire Wake Lock during training
  document.addEventListener('visibilitychange', () => {
    if (!document.hidden && active) syncWakeLock(true);
    if (!document.hidden && clientId && store.isConnected()) {
      if (!drive.hasToken()) updateDriveButton();
      else if (store.isDirty() || Date.now() - store.getLastSync() > 60_000) runSync(false);
    }
  });
  window.addEventListener('online', () => {
    if (clientId && store.isConnected() && drive.hasToken()) runSync(false);
  });
}

async function boot() {
  applyTheme();
  bindEvents();
  try {
    const cfg = await import('./config.js');
    clientId = cfg.GOOGLE_CLIENT_ID || '';
  } catch {
    clientId = '';
  }
  updateDriveButton();
  if (active) startElapsedTicker();
  render();

  if (clientId && store.isConnected() && drive.hasToken()) {
    runSync(false);
  }
  if ('serviceWorker' in navigator && location.protocol === 'https:') {
    navigator.serviceWorker.register('sw.js').catch(() => {});
  }
}

boot();
