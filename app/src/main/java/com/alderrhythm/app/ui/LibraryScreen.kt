package com.alderrhythm.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.catalog.CuratedExerciseLibrary
import com.alderrhythm.app.catalog.LibrarySection
import com.alderrhythm.app.catalog.ReferenceCatalog
import com.alderrhythm.app.catalog.ReferenceExercise
import com.alderrhythm.app.coach.CoachCatalog
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.requiresCardiovascularClearance
import com.alderrhythm.app.engine.preferenceFor
import com.alderrhythm.app.engine.exercisePreferenceId
import com.alderrhythm.app.engine.withWorkoutExerciseReactions
import com.alderrhythm.app.engine.AlderPlanEngine
import com.alderrhythm.app.engine.GuidedQuickWorkout
import com.alderrhythm.app.engine.HomeTraining
import com.alderrhythm.app.engine.guidedQuickWorkouts
import com.alderrhythm.app.engine.movements
import com.alderrhythm.app.engine.plannableMovementById
import com.alderrhythm.app.engine.targetMusclesLabel
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private data class LibrarySheetEntry(
    val id: String,
    val name: String,
    val subtitle: String,
    val cues: List<String>,
    val reference: Boolean = false,
)

/** Null when no session suits the profile. */
private class BuiltSession(val plan: SessionPlan?)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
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
    var tab by rememberSaveable { mutableIntStateOf(0) } // 0 = Guided Workouts, 1 = Animated Exercises
    var selectedCategory by rememberSaveable { mutableStateOf("All") }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedFocus by rememberSaveable { mutableStateOf<String?>(null) }
    var librarySection by rememberSaveable { mutableStateOf(LibrarySection.EXERCISES) }
    var routinePreview by remember { mutableStateOf<GuidedQuickWorkout?>(null) }
    var inspected by remember { mutableStateOf<LibrarySheetEntry?>(null) }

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

    // Building a session is too slow to do while a card scrolls into view, so they are made ahead in the background.
    val builtSessions = remember(profile, history) { ConcurrentHashMap<String, BuiltSession>() }
    fun sessionFor(quick: GuidedQuickWorkout): SessionPlan? = builtSessions.getOrPut(quick.id) {
        BuiltSession(engine.buildGuidedSession(quick, profile ?: Profile(), history))
    }.plan
    LaunchedEffect(builtSessions) {
        withContext(Dispatchers.Default) {
            guidedQuickWorkouts.forEach {
                ensureActive()
                sessionFor(it)
            }
        }
    }

    val filteredCurated = remember(searchTerms, selectedFocus, homeMovements, planningProfile, tab, librarySection) {
        homeMovements.filter { m ->
            val focusMatch = selectedFocus == null || m.exercise.focus.name == selectedFocus
            val textMatch = matchesQuery(m.exercise.id, m.exercise.name, targetMusclesLabel(m.exercise)) && matchesSection(m.exercise.id)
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

    routinePreview?.let { quick ->
        val plan = remember(quick, builtSessions) { sessionFor(quick) }
        if (plan != null) ModalBottomSheet(onDismissRequest = { routinePreview = null }) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(quick.title, style = MaterialTheme.typography.headlineSmall)
                plan.exercises.forEach { rx ->
                    Text(rx.exercise.name, style = MaterialTheme.typography.titleMedium)
                    val units = if (rx.exercise.targetUnit == TargetUnit.SECONDS) "sec" else "reps"
                    Text("${rx.sets} × ${rx.target()} $units · ${loadLabel(rx.load, profile?.unit ?: WeightUnit.LB)}",
                        style = MaterialTheme.typography.bodySmall)
                }
                Button(
                    onClick = { routinePreview = null; onStartGuided(plan) },
                    enabled = !hasActiveDraft,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Start workout") }
            }
        }
    }

    if (inspected != null) {
        val item = inspected!!
        val detailScroll = key(item.id) { rememberScrollState() }
        ModalBottomSheet(
            onDismissRequest = { inspected = null },
            // Opens in full so the demo and its controls are never cut off.
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
        ) {
            Column(
                Modifier.fillMaxWidth().verticalScroll(detailScroll).padding(horizontal = 20.dp).padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(item.subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Text(item.name, style = MaterialTheme.typography.headlineMedium)
                if (CoachCatalog.findExact(item.id, item.name) != null) {
                    AnimatedCoachCard(
                        exerciseId = item.id,
                        exerciseName = item.name,
                        reducedMotion = reducedMotion,
                    )
                } else {
                    val media by rememberMediaCatalog()
                    if (media?.find(item.id) != null) {
                        ExerciseVisual(exerciseId = item.id, exerciseName = item.name,
                            autoPlay = !reducedMotion)
                    } else if (item.reference && media != null) {
                        Text("Written guide", style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                ExercisePreferenceControls(
                    planningProfile.preferenceFor(item.id),
                    onStar = { changeStar(item.id) },
                    onReaction = { changeReaction(item.id, it) },
                    enabled = !busy && profile != null,
                )
                if (item.reference && item.id !in CuratedExerciseLibrary.referenceIds) {
                    Text("This variation stays available here and can be saved to Starred.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (item.reference && plannableMovementById(exercisePreferenceId(item.id)) == null) {
                    Text("Reference favorite. This exercise is available to browse; generated plans use the guided exercise collection.",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val variants = CuratedExerciseLibrary.variations[item.id].orEmpty().mapNotNull(catalog::find)
                if (variants.isNotEmpty()) {
                    Text("Variations", style = MaterialTheme.typography.titleMedium)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        variants.forEach { variant ->
                            OutlinedButton(onClick = {
                                inspected = LibrarySheetEntry(variant.id, variant.name,
                                    variant.primaryMuscles.joinToString(" · "), variant.steps, reference = true)
                            }) { Text(variant.name) }
                        }
                    }
                }
                Text("Quick form cues", style = MaterialTheme.typography.titleMedium)
                item.cues.forEach { cue ->
                    Text("• $cue", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(
                    onClick = { inspected = null },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                ) { Text("Close") }
            }
        }
    }

    LazyColumn(
        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(contentType = "header") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Workouts", style = MaterialTheme.typography.headlineLarge)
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
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    cats.forEach { cat ->
                        SelectionChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
            items(guidedList, key = GuidedQuickWorkout::id, contentType = { "guided" }) { quick ->
                val builtPlan = remember(quick, builtSessions) { sessionFor(quick) }
                val lead = builtPlan?.exercises?.firstOrNull { com.alderrhythm.app.engine.sessionPhase(it.exercise) == SessionPhase.STRENGTH }?.exercise ?: builtPlan?.exercises?.firstOrNull()?.exercise
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                    shadowElevation = 2.dp,
                ) {
                    Row(
                        Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (lead != null) {
                            AnimatedCoachThumbnail(
                                exerciseId = lead.id,
                                exerciseName = lead.name,
                                reducedMotion = reducedMotion,
                                modifier = Modifier.size(84.dp),
                            )
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(
                                "${quick.category.uppercase()} · ${quick.minutes} MIN",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(quick.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                quick.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (lead != null) {
                                Text("Main exercise: ${lead.name}", style = MaterialTheme.typography.labelMedium)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (builtPlan != null) TextButton(
                                    onClick = { routinePreview = quick }, modifier = Modifier.heightIn(min = 48.dp),
                                ) { Text("View exercises") }
                                Spacer(Modifier.weight(1f))
                                if (profile != null) IconButton(onClick = { onHideWorkout(quick, true) }, enabled = !busy,
                                    modifier = Modifier.size(48.dp).semantics { contentDescription = "Dislike ${quick.title}" }) {
                                    RhythmIcon(RhythmSymbol.THUMB_DOWN, Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Button(
                                onClick = { builtPlan?.let(onStartGuided) },
                                enabled = builtPlan != null && !hasActiveDraft,
                                shape = RoundedCornerShape(999.dp),
                                modifier = Modifier.heightIn(min = 48.dp),
                                contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                            ) {
                                val label = when {
                                    hasActiveDraft -> "Workout active"
                                    profile?.health?.requiresCardiovascularClearance() == true -> "Clearance pending"
                                    builtPlan == null -> "Needs different equipment or settings"
                                    else -> "Start now"
                                }
                                Text(label, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
            if (hiddenList.isNotEmpty()) {
                item(key = "hidden-title", contentType = "hidden-title") {
                    Text("Hidden workouts", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
                }
                items(hiddenList, key = { "hidden-${it.id}" }, contentType = { "hidden" }) { quick ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(quick.title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        TextButton(onClick = { onHideWorkout(quick, false) }, enabled = !busy,
                            modifier = Modifier.heightIn(min = 48.dp)) { Text("Show again") }
                    }
                }
            }
        } else {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("${CuratedExerciseLibrary.size} carefully selected exercises", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                            SelectionChip(
                                selected = selectedFocus == key,
                                onClick = { selectedFocus = key },
                                label = { Text(title) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }

                }
            }

            if (tab != 2 && filteredCurated.isEmpty() && filteredExtended.isEmpty()) item {
                Text("No matches. Try another section, muscle group, or search.",
                    Modifier.padding(vertical = 18.dp), style = MaterialTheme.typography.bodyMedium)
            }
            if (tab == 2 && filteredCurated.isEmpty() && filteredExtended.isEmpty()) item {
                Text("Star exercises to keep them here. Your weekly plan favors suitable favorites alongside other movements.",
                    Modifier.padding(vertical = 18.dp), style = MaterialTheme.typography.bodyMedium)
            }
            items(filteredCurated, key = { "curated-${it.exercise.id}" }, contentType = { "curated" }) { m ->
                val routine = remember(m.exercise.id) { requireNotNull(CoachCatalog.find(m.exercise.id)) }
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp))
                        .clickable {
                            inspected = LibrarySheetEntry(
                                id = m.exercise.id,
                                name = m.exercise.name,
                                subtitle = targetMusclesLabel(m.exercise),
                                cues = routine.formChecklist.take(3),
                            )
                        },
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
                            exerciseId = m.exercise.id,
                            exerciseName = m.exercise.name,
                            reducedMotion = reducedMotion,
                            animate = true,
                            modifier = Modifier.size(66.dp),
                        )
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(m.exercise.name, style = MaterialTheme.typography.titleMedium)
                            Text(
                                targetMusclesLabel(m.exercise),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                "• ${routine.formChecklist.firstOrNull().orEmpty()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        ExerciseStarButton(
                            m.exercise.name, planningProfile.preferenceFor(m.exercise.id).starred,
                            enabled = !busy && profile != null,
                            onClick = { changeStar(m.exercise.id) },
                        )
                    }
                }
            }

            run {
                items(filteredExtended, key = { "ext-${it.id}" }, contentType = { "extended" }) { ex ->
                    val shortMuscle = ex.primaryMuscles.firstOrNull()?.replaceFirstChar { c -> c.uppercase() } ?: ex.category.replaceFirstChar { c -> c.uppercase() }
                    val bullets = ex.steps
                    val hasDemo = CoachCatalog.findExact(ex.id, ex.name) != null
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(20.dp))
                            .clickable {
                                inspected = LibrarySheetEntry(
                                    id = ex.id,
                                    name = ex.name,
                                    subtitle = "$shortMuscle · ${ex.equipment.replaceFirstChar { c -> c.uppercase() }}",
                                    cues = bullets,
                                    reference = true,
                                )
                            },
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        shadowElevation = 1.dp,
                    ) {
                        Row(
                            Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (hasDemo) {
                                AnimatedCoachThumbnail(
                                    exerciseId = ex.id,
                                    exerciseName = ex.name,
                                    reducedMotion = reducedMotion,
                                    animate = false,
                                    modifier = Modifier.size(62.dp),
                                )
                            }
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(ex.name, style = MaterialTheme.typography.titleMedium)
                                if (ex.id !in CuratedExerciseLibrary.referenceIds) Text("Saved variation",
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    shortMuscle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                if (bullets.isNotEmpty()) Text(
                                    bullets.first(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            ExerciseStarButton(
                                ex.name, planningProfile.preferenceFor(ex.id).starred,
                                enabled = !busy && profile != null,
                                onClick = { changeStar(ex.id) },
                            )
                        }
                    }
                }
            }
        }
        item(contentType = "spacer") { Spacer(Modifier.height(10.dp)) }
    }
}


@Composable
private fun ExerciseStarButton(name: String, starred: Boolean, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalIconToggleButton(checked = starred, enabled = enabled, onCheckedChange = { onClick() },
        modifier = Modifier.size(48.dp).semantics {
            contentDescription = if (starred) "Unstar $name" else "Star $name"
        }) {
        RhythmIcon(RhythmSymbol.STAR)
    }
}
