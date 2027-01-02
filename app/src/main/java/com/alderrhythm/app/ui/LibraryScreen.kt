package com.alderrhythm.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.catalog.CuratedExerciseLibrary
import com.alderrhythm.app.catalog.LibrarySection
import com.alderrhythm.app.catalog.ReferenceCatalog
import com.alderrhythm.app.catalog.ReferenceExercise
import com.alderrhythm.app.catalog.catalogLabel
import com.alderrhythm.app.coach.CoachCatalog
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.AlderPlanEngine
import com.alderrhythm.app.engine.ExerciseDifficultyCatalog
import com.alderrhythm.app.engine.GuidedQuickWorkout
import com.alderrhythm.app.engine.HomeTraining
import com.alderrhythm.app.engine.MovementRole
import com.alderrhythm.app.engine.effortFor
import com.alderrhythm.app.engine.effortLevel
import com.alderrhythm.app.engine.exercisePreferenceId
import com.alderrhythm.app.engine.guidedQuickWorkouts
import com.alderrhythm.app.engine.movements
import com.alderrhythm.app.engine.muscles
import com.alderrhythm.app.engine.musclesFor
import com.alderrhythm.app.engine.plannableMovementById
import com.alderrhythm.app.engine.plannedSeconds
import com.alderrhythm.app.engine.preferenceFor
import com.alderrhythm.app.engine.requiresCardiovascularClearance
import com.alderrhythm.app.engine.restSecondsFor
import com.alderrhythm.app.engine.targetMusclesLabel
import com.alderrhythm.app.engine.withWorkoutExerciseReactions
import com.alderrhythm.app.i18n.tr
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private data class LibrarySheetEntry(
    val id: String,
    val name: String,
    val description: String,
    val cues: List<String>,
    val muscles: String,
    val secondaryMuscles: String,
    val reference: ReferenceExercise? = null,
)

/** A result worked out in the background. [value] is null when nothing suits the profile. */
private class Built<T>(val value: T?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryScreen(
    profile: Profile?,
    history: List<Workout>,
    engine: AlderPlanEngine,
    reducedMotion: Boolean,
    hasActiveDraft: Boolean,
    onStartGuided: (SessionPlan) -> Unit,
    onPreferenceChange: (String, ExercisePreference) -> Unit,
    onHideWorkout: (GuidedQuickWorkout, Boolean) -> Unit,
    busy: Boolean,
) {
    val context = LocalContext.current
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 = guided workouts, 1 = exercises, 2 = starred
    var selectedCategory by rememberSaveable { mutableStateOf("All") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFocus by rememberSaveable { mutableStateOf<String?>(null) }
    var librarySection by rememberSaveable { mutableStateOf(LibrarySection.EXERCISES) }
    var previewId by rememberSaveable { mutableStateOf<String?>(null) }
    var inspectedId by rememberSaveable { mutableStateOf<String?>(null) }
    // Held here so the list keeps its place while a workout overview is showing.
    val listState = rememberLazyListState()

    val planningProfile = remember(profile, history) { profile?.withWorkoutExerciseReactions(history) ?: Profile() }
    fun changeStar(id: String) {
        val direct = profile?.preferenceFor(id) ?: ExercisePreference()
        onPreferenceChange(id, direct.copy(starred = !direct.starred))
    }
    fun changeReaction(id: String, reaction: ExerciseReaction?) {
        val direct = profile?.preferenceFor(id) ?: ExercisePreference()
        onPreferenceChange(id, direct.copy(reaction = reaction, reactionOverride = true))
    }
    val catalog = remember(context) { ReferenceCatalog.loadCached(context) }
    val searchTerms = remember(searchQuery) {
        searchQuery.trim().lowercase().split(Regex("\\s+")).filter(String::isNotBlank)
    }
    fun matchesQuery(id: String, name: String, muscles: String): Boolean {
        if (searchTerms.isEmpty()) return true
        val variations = CuratedExerciseLibrary.variations[id].orEmpty().mapNotNull(catalog::find)
        val text = (listOf(name, muscles) + variations.map { it.name }).joinToString(" ").lowercase()
        return searchTerms.all { it in text }
    }
    fun matchesSection(id: String, category: String? = null): Boolean =
        librarySection == LibrarySection.ALL || CuratedExerciseLibrary.section(id, category) == librarySection

    val homeMovements = remember {
        movements.filter { it.exercise.id in CuratedExerciseLibrary.guidedIds }.sortedBy { it.exercise.name }
    }
    val hiddenIds = profile?.hiddenWorkouts.orEmpty()
    val (hiddenList, guidedList) = remember(selectedCategory, hiddenIds) {
        guidedQuickWorkouts.filter { selectedCategory == "All" || it.category == selectedCategory }
            .partition { it.id in hiddenIds }
    }

    // Building a session is too slow for the main thread, so sessions and suggestions are made in the background.
    val builtSessions = remember(profile, history) { ConcurrentHashMap<String, Built<SessionPlan>>() }
    val builtSuggestions = remember(profile, history) { ConcurrentHashMap<String, Built<Prescription>>() }
    fun buildSession(quick: GuidedQuickWorkout): SessionPlan? =
        engine.buildGuidedSession(quick, profile ?: Profile(), history)
    /** Sets, reps or seconds and load as the plan engine would give this exercise in a session of the usual length. */
    fun buildSuggestion(id: String): Prescription? {
        val movement = plannableMovementById(id)?.takeIf { HomeTraining.canPlan(id) } ?: return null
        val only = GuidedQuickWorkout("preview-$id", movement.exercise.name, "", "Strength",
            (profile?.minutesPerSession ?: Profile().minutesPerSession).coerceIn(5, 60), exerciseIds = listOf(id))
        // Recent warm-ups and stretches are rotated out of sessions, which would hide them here.
        val past = if (movement.role == MovementRole.MAIN) history else emptyList()
        return engine.buildGuidedSession(only, profile ?: Profile(), past)?.exercises?.firstOrNull { it.exercise.id == id }
    }
    LaunchedEffect(builtSessions) {
        withContext(Dispatchers.Default) {
            guidedQuickWorkouts.forEach {
                ensureActive()
                builtSessions.getOrPut(it.id) { Built(buildSession(it)) }
            }
        }
    }

    val filteredCurated = remember(searchTerms, selectedFocus, homeMovements, planningProfile, tab, librarySection) {
        homeMovements.filter { m ->
            val focusMatch = selectedFocus == null || m.exercise.focus.name == selectedFocus
            val muscleText = targetMusclesLabel(m.exercise) + " " +
                musclesFor(m.exercise)?.all.orEmpty().joinToString(" ") { it.label }
            val textMatch = matchesQuery(m.exercise.id, m.exercise.name, muscleText) && matchesSection(m.exercise.id)
            focusMatch && textMatch && (tab != 2 || profile?.preferenceFor(m.exercise.id)?.starred == true)
        }.sortedBy { planningProfile.preferenceFor(it.exercise.id).reaction == ExerciseReaction.LESS }
    }

    val filteredExtended: List<ReferenceExercise> = remember(catalog, searchTerms, selectedFocus, planningProfile, tab, librarySection) {
        catalog.browse().flatMap { it.exercises }
            .filter { ex ->
                if (tab == 2) profile?.preferenceFor(ex.id)?.starred == true &&
                    homeMovements.none { it.exercise.id == exercisePreferenceId(ex.id) }
                else ex.id in CuratedExerciseLibrary.referenceIds
            }
            .filter { ex -> matchesSection(ex.id, ex.category) &&
                matchesQuery(ex.id, ex.name, (ex.primaryMuscles + ex.secondaryMuscles).joinToString(" ")) }
            .filter { ex ->
                if (selectedFocus == null) true
                else {
                    val m = ex.primaryMuscles.joinToString(" ").lowercase()
                    when (selectedFocus) {
                        Focus.LOWER_BODY.name -> listOf("quad", "glute", "hamstring", "calv", "adductor", "abductor").any { it in m }
                        Focus.PUSH.name -> "chest" in m || "shoulder" in m || "tricep" in m
                        Focus.PULL.name -> "back" in m || "lat" in m || "bicep" in m || "trap" in m || "forearm" in m
                        Focus.CORE.name -> "abdominal" in m
                        Focus.CARDIO.name -> ex.category == "cardio" || ex.id == "Mountain_Climbers"
                        Focus.MOBILITY.name -> CuratedExerciseLibrary.section(ex.id, ex.category) != LibrarySection.EXERCISES
                        Focus.BALANCE.name -> ex.id in setOf("Kettlebell_One-Legged_Deadlift", "Kettlebell_Turkish_Get-Up_Lunge_style")
                        else -> true
                    }
                }
            }.sortedWith(compareBy<ReferenceExercise> { planningProfile.preferenceFor(it.id).reaction == ExerciseReaction.LESS }
                .thenBy { it.id !in CuratedExerciseLibrary.referenceIds }.thenBy { it.name })
    }

    val preview = previewId?.let { id -> guidedQuickWorkouts.firstOrNull { it.id == id } }
    if (preview != null) {
        BackHandler { previewId = null }
        val built = rememberBuilt(builtSessions, preview.id) { buildSession(preview) }
        if (built == null) {
            Column(Modifier.fillMaxSize().padding(Space.md), verticalArrangement = Arrangement.spacedBy(Space.md)) {
                SectionBack("Back") { previewId = null }
                LinearProgressIndicator(Modifier.fillMaxWidth())
                Text("Preparing your workout…")
            }
        } else {
            WorkoutOverviewScreen(
                plan = built.value,
                description = preview.subtitle,
                profile = profile ?: Profile(),
                reducedMotion = reducedMotion,
                onBack = { previewId = null },
                onStart = {
                    built.value?.let {
                        previewId = null
                        onStartGuided(it)
                    }
                },
                busy = busy,
                startEnabled = !hasActiveDraft,
                startLabel = if (hasActiveDraft) "Workout active" else "Start workout",
            )
        }
        return
    }

    fun entryFor(id: String): LibrarySheetEntry? {
        homeMovements.firstOrNull { it.exercise.id == id }?.let { m ->
            val targets = musclesFor(m.exercise)
            return LibrarySheetEntry(
                id = id,
                name = m.exercise.name,
                description = m.exercise.directions,
                cues = CoachCatalog.find(id)?.formChecklist?.take(3).orEmpty(),
                muscles = targets?.primary?.joinToString { it.label } ?: targetMusclesLabel(m.exercise),
                secondaryMuscles = targets?.secondary?.joinToString { it.label }.orEmpty(),
            )
        }
        val ex = catalog.find(id) ?: return null
        val targets = musclesFor(ex)
        return LibrarySheetEntry(
            id = id,
            name = ex.name,
            description = ex.steps.firstOrNull().orEmpty(),
            cues = ex.steps.drop(1),
            muscles = targets.primary.joinToString { it.label },
            secondaryMuscles = targets.secondary.joinToString { it.label },
            reference = ex,
        )
    }

    inspectedId?.let(::entryFor)?.let { item ->
        val suggestion = rememberBuilt(builtSuggestions, item.id) { buildSuggestion(item.id) }
        val detailScroll = key(item.id) { rememberScrollState() }
        ModalBottomSheet(
            onDismissRequest = { inspectedId = null },
            // Opens in full so the demo and its controls are never cut off.
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(detailScroll).padding(horizontal = Space.md).padding(bottom = Space.xl),
                verticalArrangement = Arrangement.spacedBy(Space.md),
            ) {
                ExerciseHero(item.id, item.name, reducedMotion)
                ScreenHeader(item.name)
                if (item.muscles.isNotBlank()) Text("Primary: ${item.muscles}", style = MaterialTheme.typography.titleSmall)
                if (item.secondaryMuscles.isNotBlank()) {
                    Text("Secondary: ${item.secondaryMuscles}", style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (item.description.isNotBlank()) Text(item.description, style = MaterialTheme.typography.bodyLarge)
                ExerciseFacts(item, suggestion?.value, profile ?: Profile())
                if (suggestion == null && plannableMovementById(item.id) != null) LinearProgressIndicator(Modifier.fillMaxWidth())
                PrimaryButton("Done", { inspectedId = null })
                ExercisePreferenceControls(
                    planningProfile.preferenceFor(item.id),
                    onStar = { changeStar(item.id) },
                    onReaction = { changeReaction(item.id, it) },
                    enabled = !busy && profile != null,
                )
                if (item.reference != null && item.id !in CuratedExerciseLibrary.referenceIds) {
                    Text("This variation stays available here and can be saved to Starred.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (item.reference != null && plannableMovementById(exercisePreferenceId(item.id)) == null) {
                    Text("Reference favorite. This exercise is available to browse; generated plans use the guided exercise collection.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (item.cues.isNotEmpty()) {
                    SectionHeader("Quick form cues")
                    item.cues.forEach { cue ->
                        Text("• $cue", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val variants = CuratedExerciseLibrary.variations[item.id].orEmpty().mapNotNull(catalog::find)
                if (variants.isNotEmpty()) {
                    SectionHeader("Variations")
                    variants.forEach { variant ->
                        OutlinedButton(onClick = { inspectedId = variant.id },
                            modifier = Modifier.fillMaxWidth().heightIn(min = Space.xxl)) { Text(variant.name) }
                    }
                }
            }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        state = listState,
        contentPadding = PaddingValues(Space.md),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        item(contentType = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(Space.md)) {
                ScreenHeader("Workouts")
                SegmentedPillBar(
                    options = listOf("Guided", "Exercises", "Starred"),
                    selectedIndex = tab,
                    onSelect = { tab = it; librarySection = if (it == 2) LibrarySection.ALL else LibrarySection.EXERCISES },
                )
            }
        }

        if (tab == 0) {
            item(contentType = "filters") {
                val cats = listOf("All", "Chest", "Back", "Legs", "Arms", "Shoulders", "Core", "Full Body",
                    "Quick", "Strength", "Mobility & Calm", "Cardio")
                ChipRow {
                    cats.forEach { cat ->
                        SelectionChip(selected = selectedCategory == cat, onClick = { selectedCategory = cat },
                            label = { Text(cat) })
                    }
                }
            }
            if (guidedList.isEmpty()) item(contentType = "empty") {
                Text("No workouts to show",
                    style = MaterialTheme.typography.bodyMedium)
            }
            items(guidedList, key = GuidedQuickWorkout::id, contentType = { "guided" }) { quick ->
                val built = rememberBuilt(builtSessions, quick.id) { buildSession(quick) }
                GuidedWorkoutCard(
                    quick = quick,
                    built = built,
                    profile = profile,
                    reducedMotion = reducedMotion,
                    hideEnabled = !busy,
                    onOpen = { previewId = quick.id },
                    onHide = { onHideWorkout(quick, true) },
                )
            }
            if (hiddenList.isNotEmpty()) {
                item(key = "hidden-title", contentType = "hidden-title") { SectionHeader("Hidden workouts") }
                items(hiddenList, key = { "hidden-${it.id}" }, contentType = { "hidden" }) { quick ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        Text(quick.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { onHideWorkout(quick, false) }, enabled = !busy,
                            modifier = Modifier.heightIn(min = Space.xxl)) { Text("Show again") }
                    }
                }
            }
        } else {
            item(contentType = "filters") {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text("${CuratedExerciseLibrary.size} carefully selected exercises", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ChipRow {
                        LibrarySection.entries.forEach { section ->
                            SelectionChip(selected = librarySection == section, onClick = { librarySection = section },
                                label = { Text(section.label) })
                        }
                    }
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        label = { Text("Search exercises or muscles") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ChipRow {
                        listOf(
                            null to "All",
                            Focus.LOWER_BODY.name to "Lower",
                            Focus.PUSH.name to "Push",
                            Focus.PULL.name to "Pull",
                            Focus.BALANCE.name to "Balance",
                            Focus.CORE.name to "Core",
                            Focus.MOBILITY.name to "Mobility",
                            Focus.CARDIO.name to "Cardio",
                        ).forEach { (key, title) ->
                            SelectionChip(selected = selectedFocus == key, onClick = { selectedFocus = key },
                                label = { Text(title) })
                        }
                    }
                }
            }

            if (filteredCurated.isEmpty() && filteredExtended.isEmpty()) item(contentType = "empty") {
                val filtering = searchQuery.isNotBlank() || selectedFocus != null ||
                    librarySection != (if (tab == 2) LibrarySection.ALL else LibrarySection.EXERCISES)
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text(
                        if (tab == 2 && !filtering) "Star exercises to keep them here. Your weekly plan favors suitable favorites alongside other movements."
                        else "No matches. Try another section, muscle group, or search.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    if (filtering) TextButton(
                        onClick = {
                            searchQuery = ""
                            selectedFocus = null
                            librarySection = if (tab == 2) LibrarySection.ALL else LibrarySection.EXERCISES
                        },
                        modifier = Modifier.heightIn(min = Space.xxl),
                    ) { Text("Clear filters") }
                }
            }
            items(filteredCurated, key = { "curated-${it.exercise.id}" }, contentType = { "exercise" }) { m ->
                val id = m.exercise.id
                val suggestion = rememberBuilt(builtSuggestions, id) { buildSuggestion(id) }
                val rx = suggestion?.value
                ExerciseCard(
                    id = id,
                    name = m.exercise.name,
                    metric = rx?.let(::setsLabel),
                    muscles = musclesFor(m.exercise)?.primary?.joinToString { it.label } ?: targetMusclesLabel(m.exercise),
                    effort = rx?.let { (profile ?: Profile()).effortFor(it) } ?: catalogEffort(id),
                    note = null,
                    starred = planningProfile.preferenceFor(id).starred,
                    starEnabled = !busy && profile != null,
                    reducedMotion = reducedMotion,
                    onOpen = { inspectedId = id },
                    onStar = { changeStar(id) },
                )
            }
            items(filteredExtended, key = { "ext-${it.id}" }, contentType = { "exercise" }) { ex ->
                ExerciseCard(
                    id = ex.id,
                    name = ex.name,
                    metric = null,
                    muscles = musclesFor(ex).primary.joinToString { it.label },
                    effort = catalogEffort(ex.id),
                    note = if (ex.id !in CuratedExerciseLibrary.referenceIds) "Saved variation" else catalogLabel(ex.equipment),
                    starred = planningProfile.preferenceFor(ex.id).starred,
                    starEnabled = !busy && profile != null,
                    reducedMotion = reducedMotion,
                    onOpen = { inspectedId = ex.id },
                    onStar = { changeStar(ex.id) },
                )
            }
        }
    }
}

/** Reads a background result, or null while it is still being worked out. */
@Composable
private fun <T> rememberBuilt(cache: ConcurrentHashMap<String, Built<T>>, id: String, build: () -> T?): Built<T>? =
    key(cache, id) {
        val result by produceState(cache[id]) {
            if (value == null) value = withContext(Dispatchers.Default) { cache.getOrPut(id) { Built(build()) } }
        }
        result
    }

private fun setsLabel(rx: Prescription): String {
    val unit = if (rx.exercise.targetUnit == TargetUnit.SECONDS) "sec" else "reps"
    return "${rx.sets} × ${rx.target()} $unit"
}

/** Effort from the exercise's own rating, for when there is no personal prescription. */
private fun catalogEffort(id: String): Int? = ExerciseDifficultyCatalog.find(id)?.let { effortLevel(it.base) }

@Composable
private fun ChipRow(content: @Composable RowScope.() -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(Space.xs), content = content)
}

/** Large picture on a soft tinted tile. Shows a book when there is no picture for the exercise. */
@Composable
private fun ExerciseTile(id: String?, name: String, reducedMotion: Boolean, modifier: Modifier) {
    Box(
        modifier.clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.secondaryContainer).padding(Space.xs),
        contentAlignment = Alignment.Center,
    ) {
        val videos by rememberVideoDemoCatalog()
        if (id != null && (videos?.find(id) != null || CoachCatalog.findExact(id, name) != null)) {
            RhythmIcon(RhythmSymbol.BOOK, Modifier.size(Space.xl))
            AnimatedCoachThumbnail(id, name, reducedMotion, Modifier.fillMaxSize(), animate = false)
        } else {
            ExerciseThumbnail(id.orEmpty(), name, Modifier.fillMaxSize())
        }
    }
}

/** Tile beside the details, or above them when the screen is narrow or the text is large. */
@Composable
private fun TiledCard(
    tileId: String?,
    tileName: String,
    reducedMotion: Boolean,
    onOpen: (() -> Unit)?,
    details: @Composable ColumnScope.() -> Unit,
) {
    AppCard(onClick = onOpen) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth < 280.dp || LocalDensity.current.fontScale > 1.3f) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    ExerciseTile(tileId, tileName, reducedMotion, Modifier.fillMaxWidth().height(160.dp))
                    details()
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(Space.md), verticalAlignment = Alignment.CenterVertically) {
                    ExerciseTile(tileId, tileName, reducedMotion, Modifier.width(104.dp).height(128.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xs), content = details)
                }
            }
        }
    }
}

@Composable
private fun ExerciseCard(
    id: String,
    name: String,
    metric: String?,
    muscles: String,
    effort: Int?,
    note: String?,
    starred: Boolean,
    starEnabled: Boolean,
    reducedMotion: Boolean,
    onOpen: () -> Unit,
    onStar: () -> Unit,
) {
    TiledCard(id, name, reducedMotion, onOpen) {
        Text(name, style = MaterialTheme.typography.titleMedium)
        if (metric != null) Text(metric, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.primary)
        if (muscles.isNotBlank()) Text(muscles, style = MaterialTheme.typography.labelMedium)
        if (note != null) Text(note, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (effort != null) EffortMeter(effort)
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ExerciseStarButton(name, starred, starEnabled, onStar)
            Spacer(Modifier.weight(1f))
            RhythmIcon(RhythmSymbol.NEXT, Modifier.size(Space.lg), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun GuidedWorkoutCard(
    quick: GuidedQuickWorkout,
    built: Built<SessionPlan>?,
    profile: Profile?,
    reducedMotion: Boolean,
    hideEnabled: Boolean,
    onOpen: () -> Unit,
    onHide: () -> Unit,
) {
    val plan = built?.value
    val lead = plan?.heroExercise()?.exercise
    TiledCard(lead?.id, lead?.name ?: quick.title, reducedMotion, onOpen.takeIf { plan != null }) {
        Text(quick.title, style = MaterialTheme.typography.titleMedium)
        Text("${plan?.overviewMinutes(LocalRestPreference.current) ?: quick.minutes} min", style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary)
        Text(quick.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (plan != null) {
            val muscles = plan.muscles().primary.joinToString { it.label }
            if (muscles.isNotBlank()) Text(muscles, style = MaterialTheme.typography.labelMedium)
            plan.exercises.maxOfOrNull { (profile ?: Profile()).effortFor(it) }?.let { EffortMeter(it) }
        } else {
            Text(
                when {
                    built == null -> "Preparing your workout…"
                    profile?.health?.requiresCardiovascularClearance() == true -> "Clearance pending"
                    else -> "Needs different equipment or settings"
                },
                style = MaterialTheme.typography.labelLarge,
            )
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (profile != null) {
                val description = tr("Dislike ${quick.title}")
                IconButton(onClick = onHide, enabled = hideEnabled,
                    modifier = Modifier.size(Space.xxl).semantics { contentDescription = description }) {
                    RhythmIcon(RhythmSymbol.THUMB_DOWN, Modifier.size(Space.lg), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.weight(1f))
            if (plan != null) RhythmIcon(RhythmSymbol.NEXT, Modifier.size(Space.lg), tint = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun ExerciseHero(id: String, name: String, reducedMotion: Boolean) {
    val videos by rememberVideoDemoCatalog()
    if (videos?.find(id) != null || CoachCatalog.findExact(id, name) != null) {
        AnimatedCoachCard(exerciseId = id, exerciseName = name, reducedMotion = reducedMotion)
    } else {
        val media by rememberMediaCatalog()
        if (media?.find(id) != null) {
            ExerciseVisual(exerciseId = id, exerciseName = name, autoPlay = !reducedMotion)
        } else if (media != null) {
            Text("Written guide", style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Three facts in a row: the personal prescription when there is one, otherwise what the catalog records. */
@Composable
private fun ExerciseFacts(item: LibrarySheetEntry, rx: Prescription?, profile: Profile) {
    val facts = buildList {
        if (rx != null) {
            add(setsLabel(rx) to "Sets")
            add("${(rx.plannedSeconds() + 59) / 60} min" to "Duration")
            add("${profile.effortFor(rx)}/5" to "Effort")
        } else {
            item.reference?.let {
                add(catalogLabel(it.equipment) to "Equipment")
                add(it.level.replaceFirstChar(Char::uppercase) to "Level")
            }
            catalogEffort(item.id)?.let { add("$it/5" to "Effort") }
        }
    }
    if (facts.isNotEmpty()) {
        if (LocalDensity.current.fontScale > 1.3f) {
            facts.forEach { (value, label) -> StatTile(value, label, Modifier.fillMaxWidth()) }
        } else {
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                facts.forEach { (value, label) -> StatTile(value, label, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
    if (rx != null) {
        Text(loadLabel(rx.load, profile.unit), style = MaterialTheme.typography.titleMedium)
        Text("${rx.restSeconds ?: profile.restSecondsFor(rx)} sec rest between sets", style = MaterialTheme.typography.bodySmall)
        Text("Suggested from your settings", style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ExerciseStarButton(name: String, starred: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val description = tr(if (starred) "Unstar $name" else "Star $name")
    FilledTonalIconToggleButton(checked = starred, enabled = enabled, onCheckedChange = { onClick() },
        modifier = Modifier.size(Space.xxl).semantics { contentDescription = description }) {
        RhythmIcon(RhythmSymbol.STAR)
    }
}
