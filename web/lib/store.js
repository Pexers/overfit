// Local browser persistence for Overfit plan, quarterly history shards, active workout, and Drive flags.
import { cleanPlan, cleanQuarter, cleanActiveWorkout, emptyPlan } from '../core/overfit.mjs';

export const PLAN_KEY = 'overfit:plan';
const QUARTER_PREFIX = 'overfit:history:';
export const ACTIVE_KEY = 'overfit:active';
const THEME_KEY = 'overfit:theme';
const SYNCED_KEY = 'overfit:synced';
const CONNECTED_KEY = 'overfit:drive-connected';
const DIRTY_KEY = 'overfit:drive-dirty';
const LAST_SYNC_KEY = 'overfit:last-sync';

const quarterCache = new Map();

export function invalidateCache(key) {
  if (!key) {
    quarterCache.clear();
  } else if (key.startsWith(QUARTER_PREFIX)) {
    quarterCache.delete(key.slice(QUARTER_PREFIX.length));
  }
}

export function loadPlan() {
  try {
    const raw = localStorage.getItem(PLAN_KEY);
    return raw ? cleanPlan(JSON.parse(raw)) : emptyPlan();
  } catch {
    return emptyPlan();
  }
}

export function savePlan(plan) {
  const clean = cleanPlan(plan);
  localStorage.setItem(PLAN_KEY, JSON.stringify(clean));
  return clean;
}

export const isDataKey = (key) => key === PLAN_KEY || key === ACTIVE_KEY || key.startsWith(QUARTER_PREFIX);

export function listQuarterKeys() {
  const keys = [];
  for (let i = 0; i < localStorage.length; i++) {
    const k = localStorage.key(i);
    if (k && k.startsWith(QUARTER_PREFIX)) keys.push(k.slice(QUARTER_PREFIX.length));
  }
  return keys.sort().reverse();
}

export function loadQuarter(quarter) {
  if (quarterCache.has(quarter)) return quarterCache.get(quarter);
  try {
    const raw = localStorage.getItem(QUARTER_PREFIX + quarter);
    if (!raw) {
      quarterCache.set(quarter, null);
      return null;
    }
    const clean = cleanQuarter(JSON.parse(raw));
    quarterCache.set(quarter, clean);
    return clean;
  } catch {
    return null;
  }
}

export function saveQuarter(quarterHistory) {
  const clean = cleanQuarter(quarterHistory);
  quarterCache.set(clean.quarter, clean);
  localStorage.setItem(QUARTER_PREFIX + clean.quarter, JSON.stringify(clean));
  return clean;
}

export function removeQuarter(quarter) {
  quarterCache.delete(quarter);
  localStorage.removeItem(QUARTER_PREFIX + quarter);
}

export function loadAllQuarters() {
  return listQuarterKeys().map(loadQuarter).filter(Boolean);
}

export function loadActiveWorkout() {
  try {
    const raw = localStorage.getItem(ACTIVE_KEY);
    return raw ? cleanActiveWorkout(JSON.parse(raw)) : null;
  } catch {
    return null;
  }
}

export function saveActiveWorkout(active) {
  if (!active) {
    localStorage.removeItem(ACTIVE_KEY);
    return;
  }
  localStorage.setItem(ACTIVE_KEY, JSON.stringify(active));
}

export const isConnected = () => localStorage.getItem(CONNECTED_KEY) === '1';
export const setConnected = (v) => (v ? localStorage.setItem(CONNECTED_KEY, '1') : localStorage.removeItem(CONNECTED_KEY));

export const isSynced = () => localStorage.getItem(SYNCED_KEY) === '1';
export const setSynced = (v) => (v ? localStorage.setItem(SYNCED_KEY, '1') : localStorage.removeItem(SYNCED_KEY));

export const isDirty = () => localStorage.getItem(DIRTY_KEY) === '1';
export const setDirty = (v) => (v ? localStorage.setItem(DIRTY_KEY, '1') : localStorage.removeItem(DIRTY_KEY));

export const getLastSync = () => Number(localStorage.getItem(LAST_SYNC_KEY) || 0);
export const setLastSync = (ms) => localStorage.setItem(LAST_SYNC_KEY, String(ms));

export function getTheme() {
  try {
    const v = localStorage.getItem(THEME_KEY);
    return v === 'light' || v === 'dark' ? v : null;
  } catch {
    return null;
  }
}

export function setTheme(mode) {
  try {
    if (mode === 'light' || mode === 'dark') {
      localStorage.setItem(THEME_KEY, mode);
    } else {
      localStorage.removeItem(THEME_KEY);
    }
  } catch {
    // Ignore storage quota / privacy mode failures
  }
}
