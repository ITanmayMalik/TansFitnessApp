package com.alderrhythm.app.ui

import com.alderrhythm.app.i18n.tr
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.*
import com.alderrhythm.app.engine.*

/** The same overview can be used for upcoming, guided, custom and checked-in prescriptions. */
@Composable
internal fun WorkoutOverviewScreen(
    plan: SessionPlan?,
    profile: Profile,
    reducedMotion: Boolean,
    onBack: () -> Unit,
    onStart: () -> Unit,
    busy: Boolean = false,
    startEnabled: Boolean = true,
    startLabel: String = "Start workout",
    description: String? = null,
) {
    var demoSlot by rememberSaveable(plan) { mutableStateOf<Int?>(null) }
    val restPreference = LocalRestPreference.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Space.md),
        verticalArrangement = Arrangement.spacedBy(Space.md),
    ) {
        SectionBack("Back", onBack)
        if (plan == null) {
            ScreenHeader("Session unavailable", "Return to your plan to choose another session.")
            return@Column
        }
        AppCard {
            plan.heroExercise()?.let { rx ->
                AnimatedCoachThumbnail(rx.exercise.id, rx.exercise.name, reducedMotion,
                    Modifier.fillMaxWidth().height(128.dp), animate = false)
            }
            Text(plan.title, style = MaterialTheme.typography.headlineLarge)
            if (description != null) {
                Text(description, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // A flowing vertical layout leaves room for translated labels and accessibility font sizes.
            Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                StatTile("${plan.overviewMinutes(restPreference)}", "Planned minutes", Modifier.weight(1f))
                StatTile("${plan.exercises.size}", "Exercises", Modifier.weight(1f))
            }
            val effort = plan.exercises.maxOfOrNull { profile.effortFor(it) }
            if (effort != null) EffortMeter(effort)
            if (startEnabled) PrimaryButton(startLabel, onStart, enabled = !busy && plan.exercises.isNotEmpty())
            if (busy) Text("Preparing your workout…")
            if (plan.exercises.isEmpty()) Text("No exercises are available for this session. Review your profile or choose another workout.")
            WorkoutMuscles(plan)
        }
        if (plan.exercises.isEmpty()) return@Column
        GetReadyCard(plan, profile)
        Text("Move within a comfortable range. Stop any movement that causes pain.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        val groups = listOf(
            "Warm-up" to plan.exercises.withIndex().filter { sessionPhase(it.value.exercise) == SessionPhase.WARM_UP },
            "Main rounds" to plan.exercises.withIndex().filter {
                sessionPhase(it.value.exercise) !in setOf(SessionPhase.WARM_UP, SessionPhase.COOL_DOWN)
            },
            "Cool-down" to plan.exercises.withIndex().filter { sessionPhase(it.value.exercise) == SessionPhase.COOL_DOWN },
        )
        groups.filter { it.second.isNotEmpty() }.forEach { (title, movements) ->
            SectionHeader(title)
            movements.forEach { (slot, rx) ->
                val open = demoSlot == slot
                AppCard {
                    // Name and target at a glance; a tap shows the demo and the rest of the detail.
                    Row(
                        Modifier.fillMaxWidth().clickable(role = Role.Button) { demoSlot = if (open) null else slot },
                        horizontalArrangement = Arrangement.spacedBy(Space.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AnimatedCoachThumbnail(rx.exercise.id, rx.exercise.name, reducedMotion, Modifier.size(80.dp), animate = false)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Space.xxs)) {
                            Text("${slot + 1}. ${rx.exercise.name}", style = MaterialTheme.typography.titleMedium)
                            val unit = if (rx.exercise.targetUnit == TargetUnit.SECONDS) "sec" else "reps"
                            Text("${rx.sets} × ${rx.target()} $unit", style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.primary)
                            Text(loadLabel(rx.load, profile.unit), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        val spoken = tr(if (open) "Close demo" else "Play demo")
                        Box(Modifier.semantics { contentDescription = spoken }) {
                            RhythmIcon(if (open) RhythmSymbol.PAUSE else RhythmSymbol.PLAY, Modifier.size(Space.lg),
                                tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                    if (open) {
                        AnimatedCoachCard(rx.exercise.id, rx.exercise.name, reducedMotion, Modifier.fillMaxWidth())
                        EffortMeter(profile.effortFor(rx))
                        if (rx.sets > 1) {
                            Text("${rx.restAfterSet(restPreference)} sec rest between sets",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        if (slot < plan.exercises.lastIndex) {
                            Text("${rx.changeoverSeconds()} sec to the next exercise", style = MaterialTheme.typography.bodySmall)
                        }
                        rx.tempo?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                        val muscles = musclesFor(rx.exercise)
                        if (muscles != null) {
                            Text("Primary: ${muscles.primary.joinToString { it.label }}", style = MaterialTheme.typography.bodySmall)
                            if (muscles.secondary.isNotEmpty()) {
                                Text("Secondary: ${muscles.secondary.joinToString { it.label }}", style = MaterialTheme.typography.bodySmall)
                            }
                        } else {
                            Text(targetMusclesLabel(rx.exercise), style = MaterialTheme.typography.bodySmall)
                        }
                        // Instructions remain available even when a demo is missing or the device is offline.
                        Text(rx.exercise.directions, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

@Composable
internal fun GetReadyCard(plan: SessionPlan, profile: Profile) {
    val preparation = remember(plan, profile.equipment) { plan.getReady(profile.equipment) }
    AppCard {
        SectionHeader("Get ready")
        Text("Set everything out before you start. These are the planned settings; you can adjust during your workout.")
        if (preparation.loads.isEmpty()) Text("No weights or bands needed.")
        preparation.loads.sortedWith(compareBy({ it.kind.ordinal }, { it.grams ?: 0 }, { it.band?.ordinal ?: 0 })).forEach { load ->
            Text(loadLabel(load, profile.unit), style = MaterialTheme.typography.titleMedium)
            if (load.machine == Machine.HOME_GYM) {
                Text("Use the stack label shown, not a pin number. Check the setting before each exercise.",
                    style = MaterialTheme.typography.bodySmall)
            }
        }
        preparation.barGrams?.let { grams ->
            Text("Bar: ${weightText(grams, profile.unit)}")
        }
        preparation.platesByTotal.forEach { (total, plates) ->
            Text("Plates for ${weightText(total, profile.unit)} total", style = MaterialTheme.typography.titleSmall)
            when {
                plates == null -> Text("Your saved plate inventory cannot make this load. Review your equipment before starting.")
                plates.isEmpty() -> Text("Empty bar; no plates needed.")
                else -> plates.forEach { stock ->
                    Text("${stock.quantity} × ${weightText(stock.grams, profile.unit)} plates · ${stock.quantity / 2} on each side")
                }
            }
        }
        preparation.supports.forEach { support ->
            Text(when (support) {
                SupportItem.BENCH -> "Bench"
                SupportItem.CHAIR -> "Stable chair"
                SupportItem.MAT -> "Mat"
                SupportItem.WALL -> "Clear wall space"
                SupportItem.COUNTER -> "Stable counter"
                SupportItem.WIDE_BAR -> "Wide bar attachment"
                SupportItem.SHORT_BAR -> "Short bar attachment"
                SupportItem.V_HANDLE -> "V-handle attachment"
                SupportItem.ROPE -> "Rope attachment"
                SupportItem.PREACHER_PAD -> "Preacher pad"
                SupportItem.EXTENSION_CHAIN -> "Extension chain"
            })
        }
        if (preparation.assumesHomeGymStack) {
            Text("Home gym settings are unconfirmed. Check the actual stack labels in your equipment setup before starting.",
                color = MaterialTheme.colorScheme.error)
        }
        Text("Clear enough space to move safely and keep water within reach.", style = MaterialTheme.typography.bodySmall)
    }
}

private fun weightText(grams: Int, unit: WeightUnit): String =
    java.text.NumberFormat.getNumberInstance().apply { maximumFractionDigits = 2 }
        .format(unit.fromGrams(grams)) + " ${unit.suffix}"
