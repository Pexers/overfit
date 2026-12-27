package com.pexers.overfit.data

import android.content.Context
import androidx.core.content.edit
import androidx.core.util.AtomicFile
import com.pexers.overfit.core.ActiveWorkout
import com.pexers.overfit.core.OverfitDataException
import com.pexers.overfit.core.PLAN_FILE
import com.pexers.overfit.core.Plan
import com.pexers.overfit.core.QuarterHistory
import com.pexers.overfit.core.isValidQuarter
import com.pexers.overfit.core.parseActiveWorkout
import com.pexers.overfit.core.parsePlan
import com.pexers.overfit.core.parseQuarterHistory
import com.pexers.overfit.update.UpdateCache
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.FileNotFoundException

const val THEME_LIGHT = "light"
const val THEME_DARK = "dark"
val THEMES: List<String> = listOf(THEME_LIGHT, THEME_DARK)

fun normalizeTheme(raw: String?): String? = when (raw) {
    THEME_LIGHT -> THEME_LIGHT
    THEME_DARK -> THEME_DARK
    else -> null
}

/** Device-local storage: synced overfit.json plan, quarterly history files, active workout, and sync flags. */
class Store(context: Context) : UpdateCache {
    private val planFile = AtomicFile(File(context.filesDir, PLAN_FILE))
    private val activeFile = AtomicFile(File(context.filesDir, "active_workout.json"))
    private val historyDir = File(context.filesDir, "history")
    private val prefs = context.getSharedPreferences("overfit", Context.MODE_PRIVATE)

    private val _plan = MutableStateFlow(readPlan())
    val plan: StateFlow<Plan> = _plan.asStateFlow()

    private val _quarters = MutableStateFlow(readAllQuarters())
    val quarters: StateFlow<Map<String, QuarterHistory>> = _quarters.asStateFlow()

    private val _active = MutableStateFlow(readActiveWorkout())
    val active: StateFlow<ActiveWorkout?> = _active.asStateFlow()

    private val _theme = MutableStateFlow(normalizeTheme(prefs.getString("theme", null)))
    val theme: StateFlow<String?> = _theme.asStateFlow()

    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    fun setTheme(mode: String?) {
        val clean = normalizeTheme(mode)
        prefs.edit {
            if (clean == null) remove("theme") else putString("theme", clean)
        }
        _theme.value = clean
    }

    fun editPlan(change: (Plan) -> Plan) = synchronized(this) {
        val next = change(_plan.value)
        writeAtomic(planFile, next.encode())
        _plan.value = next
        if (driveConnected) driveDirty = true
    }

    fun replacePlan(expected: Plan, next: Plan): Boolean = synchronized(this) {
        if (_plan.value != expected) return false
        if (next != expected) {
            writeAtomic(planFile, next.encode())
            _plan.value = next
        }
        true
    }

    fun loadQuarter(quarter: String): QuarterHistory? = _quarters.value[quarter]

    fun listQuarterKeys(): Set<String> = _quarters.value.keys

    fun saveQuarter(history: QuarterHistory, markDirty: Boolean = true) = synchronized(this) {
        historyDir.mkdirs()
        writeAtomic(AtomicFile(File(historyDir, "${history.quarter}.json")), history.encode())
        _quarters.value = _quarters.value + (history.quarter to history)
        if (markDirty && driveConnected) driveDirty = true
    }

    fun removeQuarter(quarter: String) = synchronized(this) {
        File(historyDir, "$quarter.json").delete()
        _quarters.value = _quarters.value - quarter
    }

    fun saveActiveWorkout(workout: ActiveWorkout?) = synchronized(this) {
        if (workout == null) {
            activeFile.delete()
        } else {
            writeAtomic(activeFile, workout.encode())
        }
        _active.value = workout
    }

    fun changed() = _version.update { it + 1 }

    private fun readPlan(): Plan = try {
        parsePlan(planFile.readFully().decodeToString())
    } catch (_: FileNotFoundException) {
        Plan()
    } catch (_: OverfitDataException) {
        Plan()
    }

    private fun readActiveWorkout(): ActiveWorkout? = try {
        parseActiveWorkout(activeFile.readFully().decodeToString())
    } catch (_: Exception) {
        null
    }

    private fun readAllQuarters(): Map<String, QuarterHistory> {
        val files = historyDir.listFiles { f -> f.isFile && f.name.endsWith(".json") } ?: return emptyMap()
        return buildMap {
            for (f in files) {
                val q = f.nameWithoutExtension
                if (!isValidQuarter(q)) continue
                try {
                    val parsed = parseQuarterHistory(f.readText())
                    if (parsed.quarter == q) put(q, parsed)
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun writeAtomic(target: AtomicFile, text: String) {
        val out = target.startWrite()
        try {
            out.write(text.toByteArray())
            target.finishWrite(out)
        } catch (e: Exception) {
            target.failWrite(out)
            throw e
        }
    }

    var driveConnected: Boolean
        get() = prefs.getBoolean("driveConnected", false)
        set(value) = prefs.edit { putBoolean("driveConnected", value) }

    var driveAccount: String?
        get() = prefs.getString("driveAccount", null)
        set(value) = prefs.edit { putString("driveAccount", value) }

    var synced: Boolean
        get() = prefs.getBoolean("synced", false)
        set(value) = prefs.edit { putBoolean("synced", value) }

    var driveDirty: Boolean
        get() = prefs.getBoolean("driveDirty", false)
        set(value) = prefs.edit { putBoolean("driveDirty", value) }

    var lastSync: Long
        get() = prefs.getLong("lastSync", 0L)
        set(value) = prefs.edit { putLong("lastSync", value) }

    var syncError: String?
        get() = prefs.getString("syncError", null)
        set(value) = prefs.edit { putString("syncError", value) }

    var syncCanOverwrite: Boolean
        get() = prefs.getBoolean("syncCanOverwrite", false)
        set(value) = prefs.edit { putBoolean("syncCanOverwrite", value) }

    var driveNeedsAuth: Boolean
        get() = prefs.getBoolean("driveNeedsAuth", false)
        set(value) = prefs.edit { putBoolean("driveNeedsAuth", value) }

    override var lastUpdateCheck: Long
        get() = prefs.getLong("lastUpdateCheck", 0L)
        set(value) = prefs.edit { putLong("lastUpdateCheck", value) }

    override var updateReleaseEtag: String?
        get() = prefs.getString("updateReleaseEtag", null)
        set(value) = prefs.edit {
            if (value == null) remove("updateReleaseEtag") else putString("updateReleaseEtag", value)
        }

    override var cachedUpdateJson: String?
        get() = prefs.getString("cachedUpdateJson", null)
        set(value) = prefs.edit {
            if (value == null) remove("cachedUpdateJson") else putString("cachedUpdateJson", value)
        }
}
