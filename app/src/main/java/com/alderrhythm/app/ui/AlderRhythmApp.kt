package com.alderrhythm.app.ui

import com.alderrhythm.app.i18n.tr
import com.alderrhythm.app.data.trainingInputs
import com.alderrhythm.app.engine.difficultyPreset
import java.time.LocalDate

import android.content.Context
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.activity.compose.LocalActivity
import kotlinx.coroutines.delay
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.createGraph
import androidx.navigation.navArgument
import com.alderrhythm.app.AlderRhythmApplication
import com.alderrhythm.app.RestTimer
import com.alderrhythm.app.Routes
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.AlderPlanEngine
import com.alderrhythm.app.engine.guidedQuickWorkouts
import com.alderrhythm.app.engine.sessionPhase
import com.alderrhythm.app.engine.targetMusclesLabel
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
fun AlderRhythmApp(
    repository: FitnessRepository,
    engine: PlanEngine,
    timer: RestTimer,
    openGps: Boolean = false,
    onGpsOpened: () -> Unit = {},
) {
    val snapshot by repository.state.collectAsStateWithLifecycle(initialValue = null)
    AlderTheme(snapshot?.themeMode ?: "LIGHT") {
        val state = snapshot
        if (state == null) {
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
                contentAlignment = Alignment.Center,
            ) { CircularProgressIndicator() }
        } else {
            AlderNavigation(state, repository, engine, timer, openGps, onGpsOpened)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AlderNavigation(
    state: FitnessState,
    repository: FitnessRepository,
    engine: PlanEngine,
    timer: RestTimer,
    openGps: Boolean,
    onGpsOpened: () -> Unit,
) {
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
    val alderEngine = remember(engine) { engine as? AlderPlanEngine ?: AlderPlanEngine() }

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
            message?.let { messages.showSnackbar(tr(it)) }
        }
    }

    // Once the plan is on screen, get the map and demo player ready so both open without a wait.
    val activity = LocalActivity.current
    LaunchedEffect(profile != null, activity) {
        if (profile == null || activity == null) return@LaunchedEffect
        // Opening straight onto the map needs the browser at once; otherwise the first screen goes first.
        if (!openGps) repeat(2) { withFrameNanos { } }
        (activity.application as? AlderRhythmApplication)?.warmBrowser()
        delay(900)
        warmMap(activity)
        delay(1_500)
        warmDemoPlayer(activity)
    }

    val stepAccess = rememberStepAccess(ready = profile != null)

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
            val backup = repository.exportBackup()
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(backup.contents) }
                    ?: error("The backup file could not be opened.")
            }
            if (backup.routeMapsOmitted == 0) "Backup saved."
            else "Backup saved. Older route maps left out to fit: ${backup.routeMapsOmitted}."
        }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) submit {
            val contents = withContext(Dispatchers.IO) { readBackup(context, uri) }
            val added = repository.importBackup(contents)
            if (added == BackupImport(0, 0, 0)) "Your history is up to date."
            else "Imported workouts: ${added.workouts}, routes: ${added.routes}, daily logs: ${added.days}."
        }
    }

    val account: @Composable () -> Unit = {
        val current = latestState.value
        val currentProfile = current.profile
        val points = remember(current) { GamificationEngine.pointsSummary(current) }
        val badges = remember(current) { GamificationEngine.badges(current) }
        ProfileScreen(
            initial = currentProfile ?: Profile(),
            initialRest = current.restSeconds,
            initialReducedMotion = current.reducedMotion,
            pointsSummary = points,
            unlockedBadges = badges.count { it.unlocked },
            totalBadges = badges.size,
            stepGoal = current.stepGoal,
            followersEnabled = current.followersEnabled,
            active = current.draft != null,
            onSave = { updated, seconds ->
                submit {
                    val closesWorkout = current.draft != null && currentProfile?.trainingInputs() != updated.trainingInputs()
                    val hadSets = current.draft?.sets?.isNotEmpty() == true
                    repository.saveProfile(updated)
                    if (closesWorkout) timer.cancel()
                    repository.setRestSeconds(seconds)
                    returnToPlan()
                    when {
                        closesWorkout && hadSets -> "Profile saved. Active workout saved as a partial session."
                        closesWorkout -> "Profile saved. Workout plan refreshed."
                        else -> "Profile saved."
                    }
                }
            },
            onStepGoalChange = { goal ->
                submit {
                    repository.setStepGoal(goal)
                    "Daily step goal updated."
                }
            },
            onFollowersEnabledChange = { enabled ->
                submit {
                    repository.setFollowersEnabled(enabled)
                    if (enabled) "Local accountability circle turned on." else "Followers circle hidden."
                }
            },
            onDifficultyChanged = { level ->
                submit {
                    val latest = requireNotNull(latestState.value.profile)
                    repository.saveProfile(latest.copy(difficulty = level, trainingScore = difficultyPreset(level), tweak = 0))
                    timer.cancel()
                    "Workout plan updated."
                }
            },
            onScheduleChange = { count, dates ->
                submit {
                    val latest = requireNotNull(latestState.value.profile)
                    repository.saveProfile(latest.copy(daysPerWeek = count, trainingDays = dates))
                    timer.cancel()
                    "Workout schedule updated."
                }
            },
            themeMode = current.themeMode,
            onThemeModeChange = { mode -> submit { repository.setThemeMode(mode); null } },
            onReducedMotionChange = { enabled ->
                submit {
                    repository.setReducedMotion(enabled)
                    if (enabled) "Reduced motion turned on." else "Animated coach turned on."
                }
            },
            onOpenOnboarding = {
                controller.navigate(Routes.ONBOARDING) { launchSingleTop = true }
            },
            onExport = { export.launch("custom-fitness-app-backup.json") },
            onImport = { import.launch(arrayOf("application/json", "text/*")) },
            onboarding = currentProfile == null,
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
                    val closesWorkout = current.draft != null && current.profile?.trainingInputs() != updated.trainingInputs()
                    val hadSets = current.draft?.sets?.isNotEmpty() == true
                    repository.saveProfile(updated)
                    if (closesWorkout) timer.cancel()
                    repository.setRestSeconds(seconds)
                    repository.setReducedMotion(reduced)
                    returnToPlan()
                    when {
                        closesWorkout && hadSets -> "Plan updated. Active workout saved as a partial session."
                        isRevisit -> "Plan updated."
                        else -> "Your Tan's Fitness App plan is ready."
                    }
                }
            },
            onImport = { import.launch(arrayOf("application/json", "text/*")) },
            onCancel = if (isRevisit) ({ controller.popBackStack() }) else null,
        )
    }

    val lastPlan = remember { LastPlan() }
    val graph = remember(controller) {
        controller.createGraph(startDestination = Routes.PLAN) {
            composable(Routes.PLAN) {
                val current = latestState.value
                val currentProfile = current.profile
                if (currentProfile == null) {
                    onboardingContent(false)
                } else {
                    val plan = remember(currentProfile, current.history) { lastPlan.get(engine, currentProfile, current.history) }
                    // The preview only differs when there is no plan to train from yet.
                    val previewPlan = if (plan.days.isNotEmpty()) plan
                    else remember(currentProfile, current.history) { engine.previewWeekly(currentProfile, current.history) }
                    TodayScreen(
                        plan = plan,
                        previewPlan = previewPlan,
                        state = current,
                        reducedMotion = effectiveReducedMotion,
                        onSession = { day ->
                            controller.navigate(if (current.draft == null) Routes.checkIn(day) else Routes.WORKOUT) {
                                launchSingleTop = true
                            }
                        },
                        onResume = { controller.navigate(Routes.WORKOUT) { launchSingleTop = true } },
                        onOpenTrack = { openTab(Routes.TRACK) },
                        stepAccess = stepAccess,
                        onSetSteps = { iso, steps ->
                            submit {
                                repository.updateSteps(iso, steps)
                                "Steps updated."
                            }
                        },
                    )
                }
            }
            composable(Routes.TRACK) {
                GpsTrackScreen(
                    onSaveSession = { session, onSaved ->
                        submit {
                            val claimed = GamificationEngine.activityAwards(latestState.value).containsKey(LocalDate.now())
                            repository.saveGpsSession(session)
                            onSaved()
                            if (claimed) "Workout logged. Today's points were already earned."
                            else "Workout logged."
                        }
                    },
                    busy = busy,
                )
            }
            composable(Routes.ONBOARDING) {
                onboardingContent(latestState.value.profile != null)
            }
            composable(Routes.LIBRARY) {
                val current = latestState.value
                LibraryScreen(
                    profile = current.profile,
                    history = current.history,
                    engine = alderEngine,
                    reducedMotion = effectiveReducedMotion,
                    hasActiveDraft = current.draft != null,
                    onPreferenceChange = { id, preference ->
                        submit {
                            repository.updateExercisePreference(id, preference)
                            null
                        }
                    },
                    onHideWorkout = { quick, hidden ->
                        submit {
                            repository.setWorkoutHidden(quick.id, hidden)
                            if (hidden) "${quick.title} hidden. Find it at the end of the list." else "${quick.title} is back."
                        }
                    },
                    busy = busy,
                    onStartGuided = { session ->
                        submit {
                            repository.startCustomWorkout(session)
                            controller.navigate(Routes.WORKOUT) { launchSingleTop = true }
                            null
                        }
                    },
                )
            }
            composable(Routes.HISTORY) {
                HistoryScreen(latestState.value, busy = busy, onRateWorkout = { id, reaction ->
                    submit {
                        repository.rateWorkoutExercises(id, reaction)
                        null
                    }
                })
            }
            composable(Routes.PROFILE) { account() }
            composable(Routes.CHECK_IN, arguments = listOf(navArgument("day") { type = NavType.IntType })) { screen ->
                val day = screen.arguments?.getInt("day") ?: 0
                ScreenColumn {
                    SectionBack("Training plan") { controller.popBackStack() }
                    CheckInScreen(
                        onPreview = { checkIn ->
                            val current = latestState.value
                            val plan = current.profile?.let { engine.session(it, day, checkIn, current.history) }
                            if (plan == null) {
                                scope.launch { messages.showSnackbar(tr("Take a rest day if joint pain is high. If symptoms persist, check with your clinician.")) }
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
                val current = latestState.value
                val currentProfile = current.profile
                val day = screen.arguments?.getInt("day") ?: 0
                val plan = remember(currentProfile, day, pendingCheckIn, current.history) {
                    currentProfile?.let { engine.session(it, day, pendingCheckIn, current.history) }
                }
                PreviewScreen(
                    plan = plan,
                    unit = currentProfile?.unit ?: WeightUnit.LB,
                    reducedMotion = effectiveReducedMotion,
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
                val current = latestState.value
                val currentProfile = current.profile
                val workout = current.draft
                if (workout == null || currentProfile == null) {
                    ScreenColumn {
                        SectionBack("Training plan", ::returnToPlan)
                        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                        else Text("There is no workout in progress.", style = MaterialTheme.typography.titleMedium)
                    }
                } else {
                    WorkoutScreen(
                        w = workout,
                        p = currentProfile,
                        rest = current.restSeconds,
                        reducedMotion = effectiveReducedMotion,
                        timer = timer,
                        engine = engine,
                        history = current.history,
                        onBegin = {
                            submit {
                                repository.beginWorkout(workout.id)
                                null
                            }
                        },
                        onExercisePreferenceChanged = { id, preference ->
                            submit {
                                repository.updateExercisePreference(id, preference)
                                if (preference.reaction == ExerciseReaction.LESS) "Saved. You'll see it less from now on." else null
                            }
                        },
                        onWorkoutReaction = { reaction ->
                            submit {
                                repository.rateWorkoutExercises(workout.id, reaction)
                                null
                            }
                        },
                        onLoadChanged = { slot, load ->
                            submit {
                                val exerciseId = workout.plan.exercises[slot].exercise.id
                                repository.updateWorkoutLoad(workout.id, slot, exerciseId, load)
                                null
                            }
                        },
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
                        onFinish = { feedback ->
                            submit {
                                val claimed = GamificationEngine.activityAwards(latestState.value).containsKey(LocalDate.now())
                                repository.finishWorkout(workout.id, feedback)
                                timer.cancel()
                                openTab(Routes.HISTORY, restore = false)
                                when {
                                    workout.sets.isEmpty() -> "Workout ended. Nothing was logged, so nothing was saved."
                                    claimed -> "Workout saved. You already earned today's workout points."
                                    else -> "Workout saved. +${GamificationEngine.POINTS_PER_WORKOUT + workout.sets.size * GamificationEngine.POINTS_PER_SET} workout points."
                                }
                            }
                        },
                        onBack = ::returnToPlan,
                        busy = busy,
                    )
                }
            }
        }
    }
    LaunchedEffect(openGps, activeRoute) {
        if (openGps && activeRoute != null) {
            openTab(Routes.TRACK)
            onGpsOpened()
        }
    }
    Scaffold(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        // Messages reserve space above navigation instead of floating over screen actions.
        bottomBar = {
            Column {
                SnackbarHost(messages)
                if (!WindowInsets.isImeVisible && profile != null && RhythmTab.entries.any { it.route == activeRoute }) {
                    RhythmNavigation(activeRoute) { openTab(it) }
                } else {
                    // An empty bar counts as zero height, which would put buttons under the phone's own ones.
                    Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.safeDrawing))
                }
            }
        },
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),
            contentAlignment = Alignment.TopCenter,
        ) {
            NavHost(
                navController = controller,
                graph = graph,
                modifier = Modifier.widthIn(max = maxContentWidth()).fillMaxSize(),
                enterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(240)) { it / 16 } },
                exitTransition = { fadeOut(tween(140)) },
                popEnterTransition = { fadeIn(tween(220)) + slideInHorizontally(tween(240)) { -it / 16 } },
                popExitTransition = { fadeOut(tween(140)) + slideOutHorizontally(tween(220)) { it / 16 } },
            )
        }
    }
}

/** Keeps the latest weekly plan while other tabs are open, so coming back to Plan does not build it again. */
private class LastPlan {
    private var profile: Profile? = null
    private var history: List<Workout>? = null
    private var plan: WeeklyPlan? = null

    fun get(engine: PlanEngine, profile: Profile, history: List<Workout>): WeeklyPlan {
        plan?.takeIf { this.profile == profile && this.history == history }?.let { return it }
        return engine.weekly(profile, history).also {
            this.profile = profile
            this.history = history
            plan = it
        }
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
private fun PreviewScreen(
    plan: SessionPlan?,
    unit: WeightUnit,
    reducedMotion: Boolean,
    busy: Boolean,
    onBack: () -> Unit,
    onStart: () -> Unit,
) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionBack("Check-in", onBack)
            Text(plan?.title ?: "Session unavailable", style = MaterialTheme.typography.headlineLarge)
            if (plan == null) {
                Text("Return to your plan to choose another session.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text(
                    "${plan.minutes} min · ${plan.exercises.size} movements · Owned weights",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.titleMedium,
                )
                if (plan.lighter) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ) {
                        Text(
                            "Adjusted to a lighter pace based on today's check-in.",
                            modifier = Modifier.padding(14.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
                plan.exercises.forEachIndexed { index, prescription ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shadowElevation = 1.dp,
                    ) {
                        Row(
                            Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            AnimatedCoachThumbnail(
                                exerciseId = prescription.exercise.id,
                                exerciseName = prescription.exercise.name,
                                reducedMotion = reducedMotion,
                                animate = index < 2,
                                modifier = Modifier.size(60.dp),
                            )
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    "${sessionPhase(prescription.exercise).title} · ${targetMusclesLabel(prescription.exercise)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    "${index + 1}. ${prescription.exercise.name}",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                val sets = if (prescription.sets == 1) "1 set" else "${prescription.sets} sets"
                                val unitTxt = if (prescription.exercise.targetUnit == TargetUnit.SECONDS) "sec" else "reps"
                                Text(
                                    "$sets · ${prescription.target()} $unitTxt · ${loadLabel(prescription.load, unit)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
        if (plan != null) {
            Surface(tonalElevation = 3.dp, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
                Button(
                    onClick = onStart,
                    enabled = !busy,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = if (isShortLandscape()) 8.dp else 16.dp)
                        .heightIn(min = if (isShortLandscape()) 48.dp else 54.dp),
                ) { Text(if (busy) "Starting…" else "Start workout", fontWeight = FontWeight.Bold) }
            }
        }
    }
}
