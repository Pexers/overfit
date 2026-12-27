package com.pexers.overfit.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.core.content.FileProvider
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.Identity
import com.pexers.overfit.BuildConfig
import com.pexers.overfit.R
import com.pexers.overfit.app
import com.pexers.overfit.core.ActiveWorkout
import com.pexers.overfit.core.DAYS
import com.pexers.overfit.core.Exercise
import com.pexers.overfit.core.MAX_EXERCISES_PER_WORKOUT
import com.pexers.overfit.core.OverfitDataException
import com.pexers.overfit.core.PlannedExercise
import com.pexers.overfit.core.QuarterHistory
import com.pexers.overfit.core.WorkoutLog
import com.pexers.overfit.core.WorkoutTemplate
import com.pexers.overfit.core.defaultPlannedSets
import com.pexers.overfit.core.evaluateWorkoutPrDetails
import com.pexers.overfit.core.exportBackup
import com.pexers.overfit.core.exportSharedWorkouts
import com.pexers.overfit.core.finishWorkout
import com.pexers.overfit.core.latestWeightsByExercise
import com.pexers.overfit.core.mergeSharedWorkouts
import com.pexers.overfit.core.newId
import com.pexers.overfit.core.parseBackup
import com.pexers.overfit.core.quarterOfDate
import com.pexers.overfit.core.startWorkout
import com.pexers.overfit.core.toKg
import com.pexers.overfit.data.Drive
import com.pexers.overfit.data.THEME_DARK
import com.pexers.overfit.data.THEME_LIGHT
import com.pexers.overfit.update.AppUpdater
import com.pexers.overfit.update.ReleaseUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            val themeMode by app.store.theme.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (themeMode) {
                THEME_DARK -> true
                THEME_LIGHT -> false
                else -> systemDark
            }
            DisposableEffect(darkTheme) {
                val lightScrim = android.graphics.Color.TRANSPARENT
                val darkFallbackScrim = android.graphics.Color.argb(0x80, 0x1B, 0x1B, 0x1B)
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(lightScrim, darkFallbackScrim)
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(lightScrim, darkFallbackScrim)
                    },
                )
                onDispose {}
            }
            OverfitTheme(darkTheme = darkTheme) {
                OverfitApp()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        if (app.store.driveConnected) app.sync.launch()
    }

    override fun onStop() {
        super.onStop()
        app.sync.flushPending()
    }
}

private fun todayDayId(): String = when (LocalDate.now().dayOfWeek) {
    DayOfWeek.MONDAY -> "mon"
    DayOfWeek.TUESDAY -> "tue"
    DayOfWeek.WEDNESDAY -> "wed"
    DayOfWeek.THURSDAY -> "thu"
    DayOfWeek.FRIDAY -> "fri"
    DayOfWeek.SATURDAY -> "sat"
    DayOfWeek.SUNDAY -> "sun"
    else -> "mon"
}

private fun dateForWeekdayInCurrentWeek(dayId: String): String {
    val today = LocalDate.now()
    val todayIdx = DAYS.indexOfFirst { it.id == todayDayId() }.coerceAtLeast(0)
    val targetIdx = DAYS.indexOfFirst { it.id == dayId }.coerceAtLeast(0)
    return today.plusDays((targetIdx - todayIdx).toLong()).toString()
}

private enum class MainTab {
    PLAN,
    TRAIN,
    STATS,
}

private data class WeightPickerRequest(
    val title: String,
    val currentKg: Double,
    val onSelect: (Double) -> Unit,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OverfitApp() {
    val context = LocalContext.current
    val activity = context as Activity
    val app = context.app
    val store = app.store
    val sync = app.sync
    val updater = app.updater
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val plan by store.plan.collectAsState()
    val quarters by store.quarters.collectAsState()
    val activeWorkout by store.active.collectAsState()
    val darkTheme = LocalOverfitDarkTheme.current
    val syncing by sync.syncing.collectAsState()
    val storeVersion by store.version.collectAsState()

    val todayIso = LocalDate.now().toString()
    val todayDay = todayDayId()
    val currentQuarter = quarterOfDate(todayIso)

    // 3 primary menus: Plan | Train (middle & default) | Statistics
    val pagerState = rememberPagerState(
        initialPage = MainTab.TRAIN.ordinal,
        pageCount = { MainTab.entries.size },
    )
    var selectedDay by rememberSaveable { mutableStateOf(activeWorkout?.day ?: todayDay) }

    var editDraft by remember { mutableStateOf<WorkoutEditDraft?>(null) }
    var pendingDiscardEditAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    var pickerWorkoutId by rememberSaveable { mutableStateOf<String?>(null) }
    var weightPickerReq by remember { mutableStateOf<WeightPickerRequest?>(null) }
    var inspecting by remember { mutableStateOf<Exercise?>(null) }
    var settingsOpen by remember { mutableStateOf(false) }
    var driveOpen by remember { mutableStateOf(false) }

    // Confirmation dialog states
    var pendingDeleteLog by remember { mutableStateOf<WorkoutLog?>(null) }
    var pendingDeleteWorkout by remember { mutableStateOf<WorkoutTemplate?>(null) }
    var pendingRedoWorkout by remember { mutableStateOf<WorkoutTemplate?>(null) }
    var confirmDiscard by remember { mutableStateOf(false) }

    fun requestEndEdit(onProceed: () -> Unit) {
        val draft = editDraft
        if (draft == null || !draft.hasChanges) {
            editDraft = null
            onProceed()
        } else {
            pendingDiscardEditAction = onProceed
        }
    }

    fun startCreateWorkoutDraft() {
        if (editDraft?.isNew == true) return
        val initialName = "Workout ${plan.workouts.size + 1}"
        val created = WorkoutTemplate(id = "w_${newId()}", name = initialName, exercises = emptyList())
        editDraft = WorkoutEditDraft(
            workout = created,
            assignedDays = emptySet(),
            originalWorkout = null,
            originalDays = emptySet(),
            initialName = initialName,
            editingExerciseIndex = null,
        )
    }

    fun startEditWorkoutDraft(wk: WorkoutTemplate) {
        val days = plan.daysForWorkout(wk.id).toSet()
        editDraft = WorkoutEditDraft(
            workout = wk,
            assignedDays = days,
            originalWorkout = wk,
            originalDays = days,
            initialName = wk.name,
            editingExerciseIndex = null,
        )
    }

    fun saveCurrentEditDraft() {
        val draft = editDraft ?: return
        val normalized = draft.workout.copy(name = draft.workout.name.trim().ifEmpty { "Workout" })
        store.editPlan { p ->
            var next = p.withWorkout(normalized)
            for (d in DAYS) {
                val cur = next.schedule[d.id].orEmpty()
                val shouldHave = d.id in draft.assignedDays
                val has = normalized.id in cur
                if (shouldHave && !has) {
                    next = next.withDaySchedule(d.id, cur + normalized.id)
                } else if (!shouldHave && has) {
                    next = next.withDaySchedule(d.id, cur.filterNot { it == normalized.id })
                }
            }
            next
        }
        sync.schedulePush()
        editDraft = null
    }

    // Auto-updater state
    var availableUpdate by remember { mutableStateOf<ReleaseUpdate?>(null) }
    var updateDialogOpen by remember { mutableStateOf(false) }
    var updateDownloading by remember { mutableStateOf(false) }
    var updateProgress by remember { mutableFloatStateOf(0f) }
    var updateError by remember { mutableStateOf<String?>(null) }
    var pendingApkInstall by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(Unit) {
        val now = System.currentTimeMillis()
        if (now - store.lastUpdateCheck >= AppUpdater.AUTO_CHECK_INTERVAL_MS) {
            store.lastUpdateCheck = now
            runCatching { updater.checkForUpdate() }.getOrNull()?.let { release ->
                availableUpdate = release
            }
        }
    }

    val driveAuthLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK && res.data != null) {
            runCatching { Identity.getAuthorizationClient(activity).getAuthorizationResultFromIntent(res.data) }
                .onSuccess { auth: AuthorizationResult ->
                    store.driveConnected = true
                    store.driveNeedsAuth = false
                    store.syncError = null
                    store.changed()
                    sync.launch(initialToken = auth.accessToken)
                }
                .onFailure { e ->
                    store.syncError = Drive.authError(e)
                    store.changed()
                }
        } else {
            store.syncError = "Google Drive sign-in was canceled."
            store.changed()
        }
    }

    fun startDriveConnect() {
        scope.launch {
            runCatching { Drive.authorize(activity, store.driveAccount) }
                .onSuccess { auth ->
                    if (auth.hasResolution() && auth.pendingIntent != null) {
                        driveAuthLauncher.launch(IntentSenderRequest.Builder(auth.pendingIntent!!.intentSender).build())
                    } else {
                        store.driveConnected = true
                        store.driveNeedsAuth = false
                        store.syncError = null
                        store.changed()
                        sync.launch(initialToken = auth.accessToken)
                    }
                }
                .onFailure { e ->
                    store.syncError = Drive.authError(e)
                    store.changed()
                }
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = exportBackup(store.plan.value, store.quarters.value, includeHistory = true)
                    context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
                }
            }
            snackbar.showSnackbar(if (result.isSuccess) "Exported Overfit JSON backup." else "Could not export backup file.")
        }
    }

    fun shareWorkoutsJson(workout: WorkoutTemplate?) {
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val json = exportSharedWorkouts(store.plan.value, workout?.id)
                    val dir = File(context.cacheDir, "shares").apply { mkdirs() }
                    dir.listFiles()?.forEach { it.delete() }
                    val slug = workout?.name
                        ?.lowercase()
                        ?.replace(Regex("[^a-z0-9]+"), "-")
                        ?.trim('-')
                        ?.take(40)
                        ?.ifEmpty { "workout" }
                        ?: "workout-plan"
                    val file = File(dir, "overfit-$slug.json")
                    file.writeText(json)
                    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                }
            }
            result.onSuccess { uri ->
                val title = if (workout != null) "Share \"${workout.name}\"" else "Share Overfit workout plan"
                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, title)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(sendIntent, title))
            }.onFailure {
                snackbar.showSnackbar("Could not prepare share file.")
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        ?: throw OverfitDataException("Could not read file.")
                    parseBackup(text, currentQuarter)
                }
            }
            result.onSuccess { bundle ->
                if (bundle.isShared) {
                    val addedCount = bundle.plan.workouts.size
                    store.editPlan { cur -> mergeSharedWorkouts(cur, bundle.plan) }
                    sync.schedulePush()
                    snackbar.showSnackbar("Added ${plural(addedCount, "shared workout")}.")
                } else {
                    for ((_, q) in bundle.quarters) store.saveQuarter(q)
                    store.editPlan { bundle.plan.touched() }
                    sync.schedulePush()
                    snackbar.showSnackbar("Imported ${plural(bundle.plan.workouts.size, "workout")} and your workout history.")
                }
            }.onFailure { e ->
                snackbar.showSnackbar(e.message ?: "Not a valid Overfit backup file.")
            }
        }
    }

    val installPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val apk = pendingApkInstall
        if (apk != null && AppUpdater.canInstallPackages(context)) {
            pendingApkInstall = null
            context.startActivity(AppUpdater.installIntent(context, apk))
        }
    }

    fun triggerApkInstall(apkFile: File) {
        if (AppUpdater.canInstallPackages(context)) {
            context.startActivity(AppUpdater.installIntent(context, apkFile))
        } else {
            pendingApkInstall = apkFile
            installPermLauncher.launch(AppUpdater.unknownSourcesIntent(context))
        }
    }

    val selectedDateIso = dateForWeekdayInCurrentWeek(selectedDay)
    val selectedDateQuarter = quarterOfDate(selectedDateIso)
    val dayLogs = remember(quarters, selectedDateIso, selectedDateQuarter) {
        quarters[selectedDateQuarter]
            ?.entries
            ?.values
            ?.filter { it.date == selectedDateIso }
            ?.sortedBy { it.completedAt }
            .orEmpty()
    }
    val dayPrsByEntryKey = remember(quarters, dayLogs) {
        val allQ = quarters.values.toList()
        dayLogs.associate { it.entryKey to evaluateWorkoutPrDetails(it, allQ) }
    }

    fun launchWorkout(workout: WorkoutTemplate) {
        if (workout.exercises.isEmpty()) {
            scope.launch { snackbar.showSnackbar("Add at least one exercise to this workout in Plan first.") }
            return
        }
        val lastWeights = latestWeightsByExercise(quarters.values.toList(), workout.exercises.mapTo(HashSet()) { it.exerciseId })
        val started = startWorkout(workout, day = selectedDay, date = selectedDateIso, lastWeightsKg = lastWeights)
        store.saveActiveWorkout(started)
    }

    fun completeActiveSession(session: ActiveWorkout) {
        try {
            val log = finishWorkout(session)
            val qKey = quarterOfDate(log.date)
            val existing = store.loadQuarter(qKey) ?: QuarterHistory(qKey)
            val prs = evaluateWorkoutPrDetails(log, quarters.values.toList())
            val updatedQ = existing.recordWorkout(log)
            store.saveQuarter(updatedQ)
            store.editPlan { it.withQuarterUpdated(qKey, updatedQ.updated, currentQuarter) }
            store.saveActiveWorkout(null)
            sync.schedulePush()
            scope.launch {
                snackbar.showSnackbar(
                    if (prs.isNotEmpty()) "Workout saved — ${prs.size} new Personal Record${if (prs.size > 1) "s" else ""}!"
                    else "Workout saved for ${log.date}.",
                )
            }
        } catch (e: OverfitDataException) {
            scope.launch { snackbar.showSnackbar(e.message ?: "Complete at least one exercise first.") }
        }
    }

    val active = activeWorkout
    val locked = active != null
    val editingWorkout = !locked && editDraft != null
    val fullScreenOverlay = locked || editingWorkout || pickerWorkoutId != null || settingsOpen
    val syncErr = remember(storeVersion, syncing) { store.syncError }

    LaunchedEffect(locked) {
        if (locked && pagerState.currentPage != MainTab.TRAIN.ordinal) {
            pagerState.requestScrollToPage(MainTab.TRAIN.ordinal)
        }
    }

    // Keep the screen awake strictly while actively training (not during editing) to save battery.
    DisposableEffect(locked) {
        if (locked) {
            activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    BackHandler(enabled = locked || editingWorkout || pickerWorkoutId != null || settingsOpen) {
        when {
            pickerWorkoutId != null -> pickerWorkoutId = null
            settingsOpen -> settingsOpen = false
            locked -> confirmDiscard = true
            editingWorkout && editDraft?.editingExerciseIndex != null -> {
                editDraft = editDraft?.copy(editingExerciseIndex = null)
            }
            editingWorkout -> requestEndEdit {}
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            if (!fullScreenOverlay) {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Image(painterResource(R.drawable.ic_mark), contentDescription = null, modifier = Modifier.size(28.dp))
                            Text(
                                buildAnnotatedString {
                                    append("Over")
                                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.ExtraBold)) {
                                        append("fit")
                                    }
                                },
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    },
                    actions = {
                        TextButton(onClick = { driveOpen = true }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_cloud),
                                contentDescription = "Google Drive sync",
                                modifier = Modifier.size(18.dp),
                                tint = when {
                                    !store.driveConnected -> MaterialTheme.colorScheme.onSurfaceVariant
                                    syncErr != null -> MaterialTheme.colorScheme.error
                                    else -> MaterialTheme.colorScheme.primary
                                },
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = when {
                                    syncing -> "Syncing"
                                    !store.driveConnected -> "Sync"
                                    syncErr != null -> "Sync error"
                                    else -> "Synced"
                                },
                                color = if (store.driveConnected && syncErr != null && !syncing) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.primary
                                },
                            )
                        }
                        IconButton(onClick = { settingsOpen = true }) {
                            Icon(painterResource(R.drawable.ic_settings), contentDescription = "Settings")
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (!fullScreenOverlay) {
                val activeTab = MainTab.entries[pagerState.targetPage.coerceIn(0, MainTab.entries.lastIndex)]
                fun selectTab(dest: MainTab) {
                    if (activeTab != dest) {
                        requestEndEdit {
                            scope.launch { pagerState.animateScrollToPage(dest.ordinal) }
                        }
                    }
                }
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    NavigationBarItem(
                        selected = activeTab == MainTab.PLAN,
                        onClick = { selectTab(MainTab.PLAN) },
                        icon = { Icon(painterResource(R.drawable.ic_plan), contentDescription = null) },
                        label = { Text("Plan") },
                    )
                    NavigationBarItem(
                        selected = activeTab == MainTab.TRAIN,
                        onClick = { selectTab(MainTab.TRAIN) },
                        icon = { Icon(painterResource(R.drawable.ic_dumbbell), contentDescription = null) },
                        label = { Text("Train") },
                    )
                    NavigationBarItem(
                        selected = activeTab == MainTab.STATS,
                        onClick = { selectTab(MainTab.STATS) },
                        icon = { Icon(painterResource(R.drawable.ic_chart), contentDescription = null) },
                        label = { Text("Statistics") },
                    )
                }
            }
        },
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            val pendingUpdate = availableUpdate
            if (pendingUpdate != null && !fullScreenOverlay) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Overfit ${pendingUpdate.tag} available",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        TextButton(onClick = { updateDialogOpen = true }) { Text("Update") }
                    }
                }
            }

            when {
                pickerWorkoutId != null -> {
                    val wkId = pickerWorkoutId!!
                    ExercisePickerScreen(
                        onPick = { ex ->
                            val latestKg = if (!ex.weighted) {
                                0.0
                            } else {
                                latestWeightsByExercise(quarters.values.toList(), setOf(ex.id))[ex.id] ?: toKg(25.0, "lbs")
                            }
                            val added = PlannedExercise(
                                id = newId(),
                                exerciseId = ex.id,
                                sets = defaultPlannedSets(count = 3, reps = 10, weightKg = latestKg),
                            )
                            val draft = editDraft
                            if (draft != null && draft.workout.id == wkId) {
                                if (draft.workout.exercises.size >= MAX_EXERCISES_PER_WORKOUT) {
                                    scope.launch { snackbar.showSnackbar("Max $MAX_EXERCISES_PER_WORKOUT exercises per workout.") }
                                } else {
                                    val nextExercises = draft.workout.exercises + added
                                    editDraft = draft.copy(
                                        workout = draft.workout.copy(exercises = nextExercises),
                                        editingExerciseIndex = nextExercises.lastIndex,
                                    )
                                }
                            } else {
                                store.editPlan { p ->
                                    val wk = p.workout(wkId) ?: return@editPlan p
                                    p.withWorkout(wk.copy(exercises = wk.exercises + added))
                                }
                                sync.schedulePush()
                            }
                            pickerWorkoutId = null
                        },
                        onBack = { pickerWorkoutId = null },
                    )
                }

                editingWorkout -> {
                    val draft = editDraft!!
                    WorkoutEditorScreen(
                        draft = draft,
                        unit = plan.settings.unit,
                        onUpdateDraft = { updated -> editDraft = updated },
                        onSave = { saveCurrentEditDraft() },
                        onDiscard = { requestEndEdit {} },
                        onDeleteWorkout = { pendingDeleteWorkout = draft.workout },
                        onOpenExercisePicker = { pickerWorkoutId = draft.workout.id },
                        onOpenWeightPicker = { title, currentKg, onSelect ->
                            weightPickerReq = WeightPickerRequest(title, currentKg, onSelect)
                        },
                    )
                }

                active != null -> ActiveWorkoutView(
                    active = active,
                    unit = plan.settings.unit,
                    onUpdateActive = { store.saveActiveWorkout(it) },
                    onFinish = { session -> completeActiveSession(session) },
                    onDiscard = { confirmDiscard = true },
                    onOpenWeightPicker = { title, currentKg, onSelect ->
                        weightPickerReq = WeightPickerRequest(title, currentKg, onSelect)
                    },
                )

                settingsOpen -> SettingsScreen(
                    darkTheme = darkTheme,
                    unit = plan.settings.unit,
                    driveConnected = store.driveConnected,
                    appVersion = BuildConfig.VERSION_NAME,
                    onDarkThemeChange = { store.setTheme(if (it) THEME_DARK else THEME_LIGHT) },
                    onUnitChange = { u ->
                        store.editPlan { it.withUnit(u) }
                        sync.schedulePush()
                    },
                    onExportBackup = {
                        exportLauncher.launch("overfit-backup-$todayIso.json")
                    },
                    onImportBackup = {
                        importLauncher.launch(arrayOf("application/json", "text/plain"))
                    },
                    onOpenDrive = {
                        driveOpen = true
                    },
                    onCheckUpdates = {
                        scope.launch {
                            runCatching { updater.checkForUpdate() }
                                .onSuccess { release ->
                                    if (release != null) {
                                        availableUpdate = release
                                        updateDialogOpen = true
                                    } else {
                                        snackbar.showSnackbar("Overfit is up to date (${BuildConfig.VERSION_NAME}).")
                                    }
                                }
                                .onFailure { e -> snackbar.showSnackbar(e.message ?: "Could not check for updates.") }
                        }
                    },
                    onBack = { settingsOpen = false },
                )

                else -> HorizontalPager(
                    state = pagerState,
                    key = { page -> MainTab.entries[page].name },
                    beyondViewportPageCount = 1,
                    flingBehavior = PagerDefaults.flingBehavior(
                        state = pagerState,
                        pagerSnapDistance = PagerSnapDistance.atMost(1),
                        snapPositionalThreshold = 0.25f,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                ) { page ->
                    when (MainTab.entries[page]) {
                        MainTab.PLAN -> PlanTab(
                            plan = plan,
                            onStartCreateWorkout = { startCreateWorkoutDraft() },
                            onStartEditWorkout = { wk -> startEditWorkoutDraft(wk) },
                            onDuplicateWorkout = { wk ->
                                store.editPlan { it.duplicateWorkout(wk.id) }
                                sync.schedulePush()
                                scope.launch { snackbar.showSnackbar("Duplicated \"${wk.name}\".") }
                            },
                            onShareWorkout = { wk -> shareWorkoutsJson(wk) },
                            onShareAllWorkouts = { shareWorkoutsJson(null) },
                        )

                        MainTab.TRAIN -> TrainTab(
                            plan = plan,
                            selectedDay = selectedDay,
                            todayDayId = todayDay,
                            selectedDateIso = selectedDateIso,
                            dayLogs = dayLogs,
                            dayPrsByEntryKey = dayPrsByEntryKey,
                            onSelectDay = { selectedDay = it },
                            onStartWorkout = { wk ->
                                val alreadyDone = dayLogs.any { it.workoutId == wk.id }
                                if (alreadyDone) pendingRedoWorkout = wk else launchWorkout(wk)
                            },
                            onInspectExercise = { ex -> inspecting = ex },
                            onOpenPlan = {
                                scope.launch { pagerState.animateScrollToPage(MainTab.PLAN.ordinal) }
                            },
                        )

                        MainTab.STATS -> StatsTab(
                            quarters = quarters,
                            unit = plan.settings.unit,
                            todayIso = todayIso,
                            onDeleteLog = { log -> pendingDeleteLog = log },
                        )
                    }
                }
            }
        }
    }

    weightPickerReq?.let { req ->
        WeightPickerDialog(
            title = req.title,
            currentKg = req.currentKg,
            unit = plan.settings.unit,
            onSelectKg = { kg ->
                req.onSelect(kg)
                weightPickerReq = null
            },
            onDismiss = { weightPickerReq = null },
        )
    }

    inspecting?.let { ex ->
        ExerciseInspectorDialog(exercise = ex, onDismiss = { inspecting = null })
    }

    if (driveOpen) {
        DriveSyncDialog(
            connected = store.driveConnected,
            syncing = syncing,
            quarterCount = quarters.size,
            syncError = syncErr,
            canOverwriteCloud = store.syncCanOverwrite,
            onConnectOrSync = {
                if (store.driveConnected && !store.driveNeedsAuth) sync.launch() else startDriveConnect()
            },
            onOverwriteCloud = {
                if (store.driveConnected && !store.driveNeedsAuth) {
                    sync.launch(overwriteUnreadable = true)
                } else {
                    startDriveConnect()
                }
            },
            onDisconnect = {
                store.driveConnected = false
                store.driveAccount = null
                store.driveNeedsAuth = false
                store.driveDirty = false
                store.syncError = null
                store.syncCanOverwrite = false
                store.changed()
                driveOpen = false
            },
            onDismiss = { driveOpen = false },
        )
    }

    val upd = availableUpdate
    if (updateDialogOpen && upd != null) {
        UpdateDialog(
            update = upd,
            downloading = updateDownloading,
            progress = updateProgress,
            error = updateError,
            onInstall = {
                updateDownloading = true
                updateProgress = 0f
                updateError = null
                scope.launch {
                    runCatching {
                        updater.downloadAndVerify(upd, File(context.cacheDir, "updates")) { frac -> updateProgress = frac }
                    }.onSuccess { file ->
                        updateDownloading = false
                        updateDialogOpen = false
                        triggerApkInstall(file)
                    }.onFailure { e ->
                        updateDownloading = false
                        updateError = e.message ?: "Update download failed."
                    }
                }
            },
            onDismiss = { updateDialogOpen = false },
        )
    }

    pendingDeleteLog?.let { log ->
        ConfirmDialog(
            title = "Delete \"${log.name.ifBlank { "Workout" }}\" log?",
            message = "Remove this workout from ${log.date}? Your statistics and Google Drive history will update.",
            confirmLabel = "Delete log",
            onConfirm = {
                val qKey = quarterOfDate(log.date)
                val q = store.loadQuarter(qKey)
                if (q != null) {
                    val updated = q.deleteWorkout(log.entryKey)
                    store.saveQuarter(updated)
                    store.editPlan { it.withQuarterUpdated(qKey, updated.updated, currentQuarter) }
                    sync.schedulePush()
                }
                pendingDeleteLog = null
                scope.launch { snackbar.showSnackbar("Workout log deleted.") }
            },
            onDismiss = { pendingDeleteLog = null },
        )
    }

    pendingDeleteWorkout?.let { wk ->
        ConfirmDialog(
            title = "Delete \"${wk.name}\"?",
            message = "Removes this workout from your Plan and weekly schedule. Previously completed history stays safe.",
            confirmLabel = "Delete workout",
            onConfirm = {
                store.editPlan { it.withoutWorkout(wk.id) }
                sync.schedulePush()
                if (editDraft?.workout?.id == wk.id) editDraft = null
                pendingDeleteWorkout = null
            },
            onDismiss = { pendingDeleteWorkout = null },
        )
    }

    pendingDiscardEditAction?.let { onProceed ->
        val isNew = editDraft?.isNew == true
        ConfirmDialog(
            title = if (isNew) "Discard new workout?" else "Discard workout changes?",
            message = if (isNew) {
                "Your unsaved workout will be dropped."
            } else {
                "Unsaved changes to this workout will be reverted."
            },
            confirmLabel = "Discard",
            onConfirm = {
                editDraft = null
                pendingDiscardEditAction = null
                onProceed()
            },
            onDismiss = { pendingDiscardEditAction = null },
        )
    }

    pendingRedoWorkout?.let { wk ->
        ConfirmDialog(
            title = "Redo \"${wk.name}\"?",
            message = "Finishing again will overwrite this workout’s log for $selectedDateIso while keeping other workouts done that day.",
            confirmLabel = "Start workout",
            destructive = false,
            onConfirm = {
                pendingRedoWorkout = null
                launchWorkout(wk)
            },
            onDismiss = { pendingRedoWorkout = null },
        )
    }

    if (confirmDiscard) {
        ConfirmDialog(
            title = "Discard active workout?",
            message = "Your in-progress sets will be cleared and nothing will be saved to history.",
            confirmLabel = "Discard workout",
            onConfirm = {
                store.saveActiveWorkout(null)
                confirmDiscard = false
            },
            onDismiss = { confirmDiscard = false },
        )
    }
}
