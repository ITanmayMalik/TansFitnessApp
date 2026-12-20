package com.alderrhythm.app.ui

import android.content.Context
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.createGraph
import androidx.navigation.navArgument
import com.alderrhythm.app.RestTimer
import com.alderrhythm.app.Routes
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.sessionPhase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val checkInSaver = listSaver<CheckIn, Int>(
    save = { listOf(it.sleep.ordinal, it.lowEnergy.ordinal, it.hotFlashes.ordinal, it.jointPain.ordinal) },
    restore = {
        CheckIn(Severity.entries[it[0]], Severity.entries[it[1]], Severity.entries[it[2]], Severity.entries[it[3]])
    },
)

@Composable
fun AlderRhythmApp(repository: FitnessRepository, engine: PlanEngine, timer: RestTimer) {
    val snapshot by repository.state.collectAsStateWithLifecycle(initialValue = null)
    AlderTheme {
        val state = snapshot
        if (state == null) {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
        } else {
            AlderNavigation(state, repository, engine, timer)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlderNavigation(state: FitnessState, repository: FitnessRepository, engine: PlanEngine, timer: RestTimer) {
    val controller = rememberNavController()
    val entry by controller.currentBackStackEntryAsState()
    val activeRoute = entry?.destination?.route
    val profile = state.profile
    val latestState = rememberUpdatedState(state)
    val context = LocalContext.current
    val systemReducedMotion = remember(context) {
        runCatching {
            Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        }.getOrDefault(false)
    }
    val effectiveReducedMotion = state.reducedMotion || systemReducedMotion
    val scope = rememberCoroutineScope()
    val messages = remember { SnackbarHostState() }
    var busy by remember { mutableStateOf(false) }
    var pendingCheckIn by rememberSaveable(stateSaver = checkInSaver) { mutableStateOf(CheckIn()) }

    fun submit(block: suspend () -> String?) {
        if (busy) return
        busy = true
        scope.launch {
            val message = try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                error.message ?: "Something went wrong. Please try again."
            } finally {
                busy = false
            }
            message?.let { messages.showSnackbar(it) }
        }
    }

    fun openTab(route: String, restore: Boolean = true) {
        val current = controller.currentDestination?.route
        if (route == current) return
        if (route == Routes.PLAN) {
            val saveTab = restore && RhythmTab.entries.any { it.route == current }
            if (!controller.popBackStack(Routes.PLAN, inclusive = false, saveState = saveTab)) {
                controller.navigate(Routes.PLAN) { launchSingleTop = true }
            }
            return
        }
        controller.navigate(route) {
            popUpTo(Routes.PLAN) { saveState = restore }
            launchSingleTop = true
            restoreState = restore
        }
    }

    fun returnToPlan() = openTab(Routes.PLAN, restore = false)

    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) submit {
            val contents = repository.exportBackup()
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(contents) }
                    ?: error("The backup file could not be opened.")
            }
            "Backup saved."
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) submit {
            val contents = withContext(Dispatchers.IO) { readBackup(context, uri) }
            val count = repository.importBackup(contents)
            when (count) {
                0 -> "Your workout history is up to date."
                1 -> "Imported one workout."
                else -> "Imported $count workouts."
            }
        }
    }

    val account: @Composable () -> Unit = {
        val state = latestState.value
        val profile = state.profile
        ProfileScreen(
            initial = profile ?: Profile(),
            initialRest = state.restSeconds,
            initialReducedMotion = state.reducedMotion,
            active = state.draft != null,
            onSave = { updated, seconds ->
                submit {
                    val closesWorkout = state.draft != null && profile?.copy(unit = updated.unit) != updated
                    val hadSets = state.draft?.sets?.isNotEmpty() == true
                    repository.saveProfile(updated)
                    if (closesWorkout) timer.cancel()
                    repository.setRestSeconds(seconds)
                    returnToPlan()
                    when {
                        closesWorkout && hadSets -> "Profile saved. Active workout saved as a partial session."
                        closesWorkout -> "Profile saved. Active workout cleared."
                        else -> "Profile saved."
                    }
                }
            },
            onReducedMotionChange = { enabled ->
                submit {
                    repository.setReducedMotion(enabled)
                    if (enabled) "Reduced motion turned on." else "Animated coach turned on."
                }
            },
            onOpenOnboarding = {
                controller.navigate(Routes.ONBOARDING) { launchSingleTop = true }
            },
            onExport = { export.launch("steadyrise-backup.json") },
            onImport = { import.launch(arrayOf("application/json", "text/*")) },
            onboarding = profile == null,
            busy = busy,
        )
    }

    val onboardingContent: @Composable (isRevisit: Boolean) -> Unit = { isRevisit ->
        val current = latestState.value
        OnboardingScreen(
            initial = current.profile ?: Profile(),
            initialRest = current.restSeconds,
            initialReducedMotion = current.reducedMotion,
            isRevisit = isRevisit,
            busy = busy,
            onComplete = { updated, seconds, reduced ->
                submit {
                    val closesWorkout = current.draft != null && current.profile?.copy(unit = updated.unit) != updated
                    val hadSets = current.draft?.sets?.isNotEmpty() == true
                    repository.saveProfile(updated)
                    if (closesWorkout) timer.cancel()
                    repository.setRestSeconds(seconds)
                    repository.setReducedMotion(reduced)
                    returnToPlan()
                    when {
                        closesWorkout && hadSets -> "Plan updated. Active workout saved as a partial session."
                        isRevisit -> "Plan updated."
                        else -> "Your SteadyRise plan is ready."
                    }
                }
            },
            onImport = { import.launch(arrayOf("application/json", "text/*")) },
            onCancel = if (isRevisit) ({ controller.popBackStack() }) else null,
        )
    }

    val graph = remember(controller) {
        controller.createGraph(startDestination = Routes.PLAN) {
            composable(Routes.PLAN) {
                val state = latestState.value
                val profile = state.profile
                if (profile == null) {
                    onboardingContent(false)
                } else {
                    val plan = remember(profile, state.history) { engine.weekly(profile, state.history) }
                    TodayScreen(
                        plan = plan,
                        state = state,
                        onSession = { day ->
                            controller.navigate(if (state.draft == null) Routes.checkIn(day) else Routes.WORKOUT) {
                                launchSingleTop = true
                            }
                        },
                        onResume = { controller.navigate(Routes.WORKOUT) { launchSingleTop = true } },
                        onProfile = { openTab(Routes.PROFILE) },
                        onLogQuickActivity = { title, exercise, seconds ->
                            submit {
                                repository.logQuickActivity(title, exercise, seconds)
                                "Logged ${seconds / 60} min of ${title.lowercase()}."
                            }
                        },
                        onRestDay = { isoDate ->
                            submit {
                                repository.setRestDay(isoDate)
                                if (isoDate != null) "Rest day noted. Take it easy today." else null
                            }
                        },
                        onStartRestorative = {
                            submit {
                                repository.startRestorativeSession()
                                controller.navigate(Routes.WORKOUT) { launchSingleTop = true }
                                null
                            }
                        },
                    )
                }
            }
            composable(Routes.ONBOARDING) {
                onboardingContent(latestState.value.profile != null)
            }
            composable(Routes.LIBRARY) { LibraryScreen() }
            composable(Routes.HISTORY) {
                val state = latestState.value
                HistoryScreen(state.history, state.profile?.unit ?: WeightUnit.LB)
            }
            composable(Routes.PROFILE) { account() }
            composable(Routes.CHECK_IN, arguments = listOf(navArgument("day") { type = NavType.IntType })) { screen ->
                val day = screen.arguments?.getInt("day") ?: 0
                ScreenColumn {
                    SectionBack("Training plan") { controller.popBackStack() }
                    CheckInScreen(
                        onPreview = { checkIn ->
                            val state = latestState.value
                            val plan = state.profile?.let { engine.session(it, day, checkIn, state.history) }
                            if (plan == null) {
                                scope.launch { messages.showSnackbar("Take a rest day if joint pain is high. If symptoms persist, check with your clinician.") }
                            } else {
                                pendingCheckIn = checkIn
                                controller.navigate(Routes.preview(day)) { launchSingleTop = true }
                            }
                        },
                        onRestDay = ::returnToPlan,
                    )
                }
            }
            composable(Routes.PREVIEW, arguments = listOf(navArgument("day") { type = NavType.IntType })) { screen ->
                val state = latestState.value
                val profile = state.profile
                val day = screen.arguments?.getInt("day") ?: 0
                val plan = remember(profile, day, pendingCheckIn, state.history) {
                    profile?.let { engine.session(it, day, pendingCheckIn, state.history) }
                }
                PreviewScreen(
                    plan = plan,
                    unit = profile?.unit ?: WeightUnit.LB,
                    busy = busy,
                    onBack = { controller.popBackStack() },
                    onStart = {
                        submit {
                            if (latestState.value.draft == null) repository.startWorkout(day, pendingCheckIn)
                            controller.navigate(Routes.WORKOUT) {
                                popUpTo(Routes.PLAN)
                                launchSingleTop = true
                            }
                            null
                        }
                    },
                )
            }
            composable(Routes.WORKOUT) {
                val state = latestState.value
                val profile = state.profile
                val workout = state.draft
                if (workout == null || profile == null) {
                    ScreenColumn {
                        SectionBack("Training plan", ::returnToPlan)
                        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else Text("There is no workout in progress.", style = MaterialTheme.typography.titleMedium)
                    }
                } else {
                    WorkoutScreen(
                        w = workout,
                        p = profile,
                        rest = state.restSeconds,
                        reducedMotion = effectiveReducedMotion,
                        timer = timer,
                        engine = engine,
                        history = state.history,
                        onSet = { slot, count, load, amount, effort ->
                            submit {
                                repository.recordSet(workout.id, slot, workout.plan.exercises[slot].exercise.id, count, load, amount, effort)
                                null
                            }
                        },
                        onSubstitute = { slot, id ->
                            submit {
                                repository.substitute(workout.id, slot, id)
                                null
                            }
                        },
                        onSkip = { slot ->
                            submit {
                                repository.skipMovement(workout.id, slot)
                                "Movement skipped for today."
                            }
                        },
                        onUnskip = { slot ->
                            submit {
                                repository.unskipMovement(workout.id, slot)
                                null
                            }
                        },
                        onFinish = {
                            submit {
                                repository.finishWorkout(workout.id)
                                timer.cancel()
                                openTab(Routes.HISTORY, restore = false)
                                null
                            }
                        },
                        onBack = ::returnToPlan,
                        busy = busy,
                    )
                }
            }
        }
    }
    Scaffold(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(messages) },
        bottomBar = {
            if (!WindowInsets.isImeVisible && profile != null && RhythmTab.entries.any { it.route == activeRoute }) {
                RhythmNavigation(activeRoute) { openTab(it) }
            }
        },
    ) { padding ->
        NavHost(
            navController = controller,
            graph = graph,
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),
            enterTransition = { fadeIn(tween(180)) },
            exitTransition = { fadeOut(tween(130)) },
            popEnterTransition = { fadeIn(tween(160)) },
            popExitTransition = { fadeOut(tween(120)) },
        )
    }
}

private fun readBackup(context: Context, uri: Uri): String =
    context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
        val buffer = CharArray(8192)
        val contents = StringBuilder()
        while (true) {
            val count = reader.read(buffer)
            if (count < 0) break
            require(contents.length + count <= MAX_BACKUP_CHARS) { "The backup is too large." }
            contents.append(buffer, 0, count)
        }
        contents.toString()
    } ?: error("The backup file could not be opened.")

@Composable
internal fun ScreenColumn(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        content = content,
    )
}

@Composable
private fun PreviewScreen(plan: SessionPlan?, unit: WeightUnit, busy: Boolean, onBack: () -> Unit, onStart: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionBack("Check-in", onBack)
            Text(plan?.title ?: "Session unavailable", style = MaterialTheme.typography.headlineLarge)
            if (plan == null) {
                Text("Return to your plan to choose another session.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(
                    "${plan.minutes} min · ${plan.exercises.size} movements",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleMedium,
                )
                if (plan.lighter) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.large,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ) {
                        Text(
                            "Adjusted to a lighter pace based on today's check-in.",
                            modifier = Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                plan.exercises.forEachIndexed { index, prescription ->
                    Card(Modifier.fillMaxWidth()) {
                        Row(
                            Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ExerciseThumbnail(prescription.exercise.id, prescription.exercise.name, Modifier.size(48.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    sessionPhase(prescription.exercise).title,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    "${index + 1}. ${prescription.exercise.name}",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                val sets = if (prescription.sets == 1) "1 set" else "${prescription.sets} sets"
                                Text(
                                    "$sets · ${prescription.minimum}–${prescription.maximum} ${label(prescription.exercise.targetUnit).lowercase()} · ${loadLabel(prescription.load, unit)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                prescription.tempo?.let {
                                    Text(
                                        "Tempo: $it",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        if (plan != null) {
            Surface(tonalElevation = 2.dp) {
                Button(
                    onClick = onStart,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 12.dp).heightIn(min = 52.dp),
                ) { Text(if (busy) "Starting…" else "Start workout") }
            }
        }
    }
}
