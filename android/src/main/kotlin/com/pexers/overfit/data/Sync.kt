package com.pexers.overfit.data

import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.ApiException
import com.pexers.overfit.App
import com.pexers.overfit.core.OverfitDataException
import com.pexers.overfit.core.PLAN_FILE
import com.pexers.overfit.core.QuarterHistory
import com.pexers.overfit.core.mergePlan
import com.pexers.overfit.core.mergeQuarterHistory
import com.pexers.overfit.core.parsePlan
import com.pexers.overfit.core.parseQuarterHistory
import com.pexers.overfit.core.planQuarterSync
import com.pexers.overfit.core.quarterFileName
import com.pexers.overfit.core.quarterFromFileName
import com.pexers.overfit.core.quarterOfDate
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import java.io.IOException
import java.time.LocalDate

/**
 * Serialized two-way sync for overfit.json + quarterly history shards (max 40 quarters / 10 years).
 * Only changed quarters are transferred on each sync; expired quarters are pruned on both sides.
 */
class Sync(private val app: App) {
    private val store get() = app.store
    private val mutex = Mutex()
    private val pushLock = Any()
    private var pushJob: Job? = null

    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()

    fun launch(initialToken: String? = null): Job = app.scope.launch { run(initialToken) }

    fun schedulePush() {
        if (!store.driveConnected) return
        synchronized(pushLock) {
            pushJob?.cancel()
            pushJob = app.scope.launch {
                delay(EDIT_DEBOUNCE_MS)
                if (store.driveDirty) run(null)
            }
        }
    }

    fun flushPending() {
        if (!store.driveConnected || !store.driveDirty) return
        synchronized(pushLock) {
            pushJob?.cancel()
            pushJob = null
        }
        app.scope.launch { run(null) }
    }

    suspend fun run(initialToken: String? = null) {
        if (!store.driveConnected) return
        mutex.withLock {
            _syncing.value = true
            var token: String? = null
            try {
                store.syncError = try {
                    token = initialToken ?: Drive.token(app, store.driveAccount) ?: throw DriveAuthException()
                    val drive = Drive(token)
                    syncWithDrive(drive, store, quarterOfDate(LocalDate.now().toString()))
                    store.synced = true
                    store.driveNeedsAuth = false
                    store.lastSync = System.currentTimeMillis()
                    null
                } catch (e: DriveAuthException) {
                    store.driveNeedsAuth = true
                    if (token != null) {
                        try {
                            Identity.getAuthorizationClient(app)
                                .clearToken(ClearTokenRequest.builder().setToken(token).build())
                                .await()
                        } catch (_: Exception) {
                        }
                    }
                    e.message
                } catch (e: ApiException) {
                    store.driveNeedsAuth = true
                    Drive.authError(e)
                } catch (e: OverfitDataException) {
                    store.driveNeedsAuth = false
                    e.message
                } catch (_: IOException) {
                    store.driveNeedsAuth = false
                    "Couldn’t reach Google Drive."
                }
                store.changed()
            } finally {
                _syncing.value = false
            }
        }
    }

    companion object {
        const val EDIT_DEBOUNCE_MS = 4_000L

        internal suspend fun syncWithDrive(drive: Drive, store: Store, currentQuarter: String) {
            val files = drive.listFiles()
            val planFileId = files[PLAN_FILE]
            val remotePlan = planFileId?.let { id -> drive.downloadText(id)?.let(::parsePlan) }

            val remoteQuarters = LinkedHashMap<String, String>()
            for ((name, id) in files) {
                quarterFromFileName(name)?.let { q -> remoteQuarters[q] = id }
            }

            val localPlanSnapshot = store.plan.value
            val mergedPlanResult = mergePlan(
                local = localPlanSnapshot,
                remote = remotePlan,
                firstSync = !store.synced,
                currentQuarter = currentQuarter,
            )
            var finalPlan = mergedPlanResult.plan
            var pushPlan = mergedPlanResult.push || planFileId == null

            val syncPlan = planQuarterSync(
                localManifest = localPlanSnapshot.quarterUpdated,
                remoteManifest = remotePlan?.quarterUpdated ?: emptyMap(),
                localQuarterKeys = store.listQuarterKeys(),
                remoteQuarterKeys = remoteQuarters.keys,
                currentQuarter = currentQuarter,
            )

            for (q in syncPlan.pruneQuarters) {
                store.removeQuarter(q)
                remoteQuarters[q]?.let { drive.deleteFile(it) }
            }

            for (q in syncPlan.syncQuarters) {
                val localQ = store.loadQuarter(q) ?: QuarterHistory(q)
                val remoteId = remoteQuarters[q]
                val remoteQ = remoteId?.let { id -> drive.downloadText(id)?.let(::parseQuarterHistory) }
                val mergedQ = mergeQuarterHistory(localQ, remoteQ)
                if (mergedQ.history.updated > 0L) {
                    if (mergedQ.history != localQ) store.saveQuarter(mergedQ.history, markDirty = false)
                    finalPlan = finalPlan.withQuarterUpdated(q, mergedQ.history.updated, currentQuarter)
                }
                if (mergedQ.push) {
                    drive.writeText(quarterFileName(q), remoteId, mergedQ.history.encode())
                    pushPlan = true
                }
            }

            if (pushPlan) {
                drive.writeText(PLAN_FILE, planFileId, finalPlan.encode())
            }
            if (store.replacePlan(localPlanSnapshot, finalPlan)) {
                store.driveDirty = false
            }
        }
    }
}
