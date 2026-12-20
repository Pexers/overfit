// Google Drive sync in the browser (scope drive.appdata):
// syncs overfit.json + quarterly history shards (overfit-history-YYYY-Q#.json, max 40 files / 10 years).
import {
  cleanPlan,
  cleanQuarter,
  computeQuarterSyncPlan,
  emptyQuarter,
  historyVersion,
  mergePlans,
  mergeQuarter,
  planVersion,
  quarterFile,
  quarterFromFile,
  setPlanQuarterUpdated,
  touchPlan,
} from '../core/overfit.mjs';

const SCOPE = 'https://www.googleapis.com/auth/drive.appdata';
const PLAN_FILE = 'overfit.json';
const API = 'https://www.googleapis.com/drive/v3/files';
const UPLOAD = 'https://www.googleapis.com/upload/drive/v3/files';
const TOKEN = 'overfit:drive-token';

let gisReady;

function loadGis() {
  gisReady ??= new Promise((resolve, reject) => {
    const s = document.createElement('script');
    s.src = 'https://accounts.google.com/gsi/client';
    s.onload = resolve;
    s.onerror = () => { gisReady = null; reject(new Error('Couldn’t load Google sign-in.')); };
    document.head.append(s);
  });
  return gisReady;
}

function savedToken() {
  try {
    const t = JSON.parse(localStorage.getItem(TOKEN));
    return t && t.expires > Date.now() + 60000 ? t.value : null;
  } catch {
    return null;
  }
}

export const hasToken = () => !!savedToken();

export async function connect(clientId, interactive = true) {
  await loadGis();
  return new Promise((resolve, reject) => {
    const client = google.accounts.oauth2.initTokenClient({
      client_id: clientId,
      scope: SCOPE,
      callback: (r) => {
        if (r.error || !google.accounts.oauth2.hasGrantedAllScopes(r, SCOPE)) {
          reject(new Error(r.error === 'access_denied' || !r.error ? 'Google Drive permission was not allowed.' : 'Google sign-in failed. Please try again.'));
          return;
        }
        localStorage.setItem(TOKEN, JSON.stringify({ value: r.access_token, expires: Date.now() + r.expires_in * 1000 }));
        resolve();
      },
      error_callback: (e) => reject(new Error(e.type === 'popup_closed' ? 'You closed the sign-in window.' : 'Google sign-in failed.')),
    });
    client.requestAccessToken({ prompt: interactive ? 'consent' : '' });
  });
}

export async function disconnect() {
  const token = savedToken();
  localStorage.removeItem(TOKEN);
  if (token) {
    await loadGis();
    google.accounts.oauth2.revoke(token, () => {});
  }
}

async function api(url, options = {}) {
  const token = savedToken();
  if (!token) throw Object.assign(new Error('Sign in to Google Drive again.'), { auth: true });
  let res;
  try {
    res = await fetch(url, { cache: 'no-store', ...options, headers: { Authorization: `Bearer ${token}`, ...options.headers } });
  } catch {
    throw new Error('Couldn’t reach Google Drive.');
  }
  if (res.status === 401) {
    localStorage.removeItem(TOKEN);
    throw Object.assign(new Error('Sign in to Google Drive again.'), { auth: true });
  }
  if (!res.ok) throw new Error('Couldn’t sync with Google Drive. Please try again.');
  return res;
}

/** Lists all files in appDataFolder oldest-first so concurrent creations converge on the same file id. */
async function listAppFiles() {
  const byName = new Map();
  let pageToken = '';
  do {
    const params = new URLSearchParams({
      spaces: 'appDataFolder',
      q: 'trashed=false',
      fields: 'nextPageToken,files(id,name)',
      orderBy: 'createdTime',
      pageSize: '100',
    });
    if (pageToken) params.set('pageToken', pageToken);
    const data = await (await api(`${API}?${params}`)).json();
    for (const f of data.files || []) {
      if (!byName.has(f.name)) byName.set(f.name, f.id);
    }
    pageToken = data.nextPageToken || '';
  } while (pageToken);
  return byName;
}

async function readJsonFile(fileId, label) {
  const res = await api(`${API}/${fileId}?alt=media`);
  try {
    return await res.json();
  } catch {
    throw Object.assign(new Error(`Not a valid Overfit ${label} file.`), { incompatibleRemote: true });
  }
}

function isIncompatibleDataError(err) {
  if (!err) return false;
  if (err.incompatibleRemote) return true;
  const msg = String(err.message || '');
  return msg === 'Not a valid Overfit workout file.' || msg === 'Not a valid Overfit history file.';
}

async function writeJsonFile(fileName, existingId, data) {
  const body = JSON.stringify(data);
  if (existingId) {
    await api(`${UPLOAD}/${existingId}?uploadType=media`, {
      method: 'PATCH',
      headers: { 'Content-Type': 'application/json' },
      body,
    });
    return existingId;
  }
  const form = new FormData();
  form.append('metadata', new Blob([JSON.stringify({ name: fileName, parents: ['appDataFolder'], mimeType: 'application/json' })], { type: 'application/json' }));
  form.append('file', new Blob([body], { type: 'application/json' }));
  const res = await api(`${UPLOAD}?uploadType=multipart&fields=id`, { method: 'POST', body: form });
  return (await res.json()).id;
}

async function deleteFile(fileId) {
  await api(`${API}/${fileId}`, { method: 'DELETE' });
}

/**
 * Full two-way sync of overfit.json and only changed quarterly history shards.
 * Automatically upgrades v1/v2 remote plans to v3, prunes expired quarters,
 * and can replace genuinely unreadable remote files when overwriteUnreadable is true.
 */
export async function syncAll({
  localPlan,
  localQuarterKeys,
  loadLocalQuarter,
  saveLocalQuarter,
  removeLocalQuarter,
  firstSync,
  currentQuarter,
  overwriteUnreadable = false,
}) {
  const files = await listAppFiles();
  const planFileId = files.get(PLAN_FILE) || null;
  let remotePlan = null;
  let planUpgraded = false;
  let planReplaced = false;
  if (planFileId) {
    try {
      const rawPlan = await readJsonFile(planFileId, 'workout');
      const rawV = Number(rawPlan?.version);
      remotePlan = cleanPlan(rawPlan);
      if (Number.isFinite(rawV) && rawV < planVersion()) planUpgraded = true;
    } catch (err) {
      if (isIncompatibleDataError(err)) {
        if (overwriteUnreadable) {
          planReplaced = true;
          remotePlan = null;
        } else {
          err.incompatibleRemote = true;
          throw err;
        }
      } else {
        throw err;
      }
    }
  }

  const remoteQuarterFiles = new Map();
  for (const [name, id] of files.entries()) {
    const q = quarterFromFile(name);
    if (q) remoteQuarterFiles.set(q, id);
  }

  let { plan, push: pushPlan } = mergePlans(localPlan, remotePlan, firstSync, currentQuarter);
  if (planReplaced) plan = touchPlan(plan);
  if (planUpgraded || planReplaced) pushPlan = true;

  const { syncQuarters, pruneQuarters } = computeQuarterSyncPlan(
    localPlan,
    remotePlan,
    localQuarterKeys,
    [...remoteQuarterFiles.keys()],
    currentQuarter,
  );

  for (const q of pruneQuarters) {
    removeLocalQuarter(q);
    const rid = remoteQuarterFiles.get(q);
    if (rid) await deleteFile(rid);
  }

  for (const q of syncQuarters) {
    const localQ = loadLocalQuarter(q) || emptyQuarter(q);
    const remoteId = remoteQuarterFiles.get(q) || null;
    let remoteQ = null;
    let quarterUpgraded = false;
    let quarterReplaced = false;
    if (remoteId) {
      try {
        const rawQ = await readJsonFile(remoteId, 'history');
        const rawV = Number(rawQ?.version);
        remoteQ = cleanQuarter(rawQ);
        if (Number.isFinite(rawV) && rawV < historyVersion()) quarterUpgraded = true;
      } catch (err) {
        if (isIncompatibleDataError(err)) {
          if (overwriteUnreadable) {
            quarterReplaced = true;
            remoteQ = null;
          } else {
            err.incompatibleRemote = true;
            throw err;
          }
        } else {
          throw err;
        }
      }
    }
    const { history, push } = mergeQuarter(localQ, remoteQ);

    if (history.updated) {
      // Re-read the local shard: a workout logged while this sync awaited Drive must not be overwritten.
      const freshQ = loadLocalQuarter(q);
      saveLocalQuarter(freshQ ? mergeQuarter(freshQ, history).history : history);
      plan = setPlanQuarterUpdated(plan, q, history.updated, currentQuarter);
      if (push || quarterUpgraded || quarterReplaced) {
        await writeJsonFile(quarterFile(q), remoteId, history);
        pushPlan = true;
      }
    } else if (quarterReplaced && remoteId) {
      await deleteFile(remoteId);
      pushPlan = true;
    }
  }

  if (pushPlan || !planFileId) {
    await writeJsonFile(PLAN_FILE, planFileId, plan);
  }

  return { plan };
}
