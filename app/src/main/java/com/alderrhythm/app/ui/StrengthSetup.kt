package com.alderrhythm.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.alderrhythm.app.domain.Profile
import com.alderrhythm.app.domain.StrengthEntry
import com.alderrhythm.app.domain.StrengthProfile
import com.alderrhythm.app.domain.WeightUnit
import com.alderrhythm.app.engine.MAX_STRENGTH_ENTRY_GRAMS
import com.alderrhythm.app.engine.MAX_STRENGTH_ENTRY_REPS
import com.alderrhythm.app.engine.strengthSetupLifts
import com.alderrhythm.app.engine.withReports
import kotlin.math.abs
import kotlin.math.roundToLong

internal enum class StrengthMode(val label: String) {
    KNOWN("Yes, I know my 1RM"),
    WORKING("I know what I normally lift for reps"),
    SKIP("Skip / Not sure yet"),
}

@Stable
internal class StrengthSetupDraft(profile: Profile) {
    private val originalReports = profile.strength.reported
    var mode by mutableStateOf(when {
        profile.strength.reported.values.any { it.reps != null } -> StrengthMode.WORKING
        profile.strength.reported.isNotEmpty() -> StrengthMode.KNOWN
        else -> StrengthMode.SKIP
    })
    var unit by mutableStateOf(profile.unit)
        private set
    var bodyWeight by mutableStateOf(profile.personal.bodyWeightGrams?.let { formatWeight(unit.fromGrams(it)) }.orEmpty())
    val known = mutableStateListOf<String>()
    val working = mutableStateListOf<String>()
    val reps = mutableStateListOf<String>()
    init {
        strengthSetupLifts.forEach { lift ->
            val entry = profile.strength.reported[lift.id]
            val text = entry?.let { formatWeight(unit.fromGrams(it.totalGrams) / lift.pieces) }.orEmpty()
            known += text.takeIf { entry?.reps == null }.orEmpty()
            working += text.takeIf { entry?.reps != null }.orEmpty()
            reps += entry?.reps?.toString().orEmpty()
        }
    }

    fun selectUnit(newUnit: WeightUnit) {
        if (unit == newUnit) return
        fun convert(text: String) = parseWeightNumber(text)?.let {
            formatWeight(it * unit.gramsPerUnit / newUnit.gramsPerUnit)
        } ?: text
        bodyWeight = convert(bodyWeight)
        for (index in known.indices) {
            known[index] = convert(known[index])
            working[index] = convert(working[index])
        }
        unit = newUnit
    }

    fun bodyWeightGrams(): Int? = weightGrams(bodyWeight, 1)?.takeIf { it in 25_000..400_000 }

    fun valid(includeBodyWeight: Boolean): Boolean {
        if (includeBodyWeight && bodyWeight.isNotBlank() && bodyWeightGrams() == null) return false
        return strengthSetupLifts.indices.none(::invalidLift)
    }

    fun invalidLift(index: Int): Boolean = when (mode) {
        StrengthMode.SKIP -> false
        StrengthMode.KNOWN -> known[index].isNotBlank() && entry(index) == null
        StrengthMode.WORKING -> (working[index].isNotBlank() || reps[index].isNotBlank()) && entry(index) == null
    }

    fun strengthProfile(original: StrengthProfile): StrengthProfile {
        val reports = when (mode) {
            StrengthMode.SKIP -> emptyMap()
            else -> {
                val current = strengthSetupLifts.mapIndexedNotNull { index, lift ->
                    entry(index)?.let { lift.id to it }
                }.toMap()
                val otherMode = original.reported.filterValues { (it.reps == null) != (mode == StrengthMode.KNOWN) }
                otherMode + current
            }
        }
        return original.withReports(reports)
    }

    private fun entry(index: Int): StrengthEntry? {
        val text = if (mode == StrengthMode.KNOWN) known[index] else working[index]
        val lift = strengthSetupLifts[index]
        val grams = weightGrams(text, lift.pieces) ?: return null
        val completed = if (mode == StrengthMode.KNOWN) null
            else reps[index].toIntOrNull()?.takeIf { it in 1..MAX_STRENGTH_ENTRY_REPS } ?: return null
        val prior = originalReports[lift.id]
        val roundingTolerance = unit.gramsPerUnit * lift.pieces / 200.0 + 0.5
        if (prior != null && prior.reps == completed && abs(prior.totalGrams - grams) <= roundingTolerance) return prior
        return StrengthEntry(grams, completed)
    }

    private fun weightGrams(raw: String, pieces: Int): Int? {
        val value = parseWeightNumber(raw) ?: return null
        val grams = value * unit.gramsPerUnit * pieces
        if (grams < 1 || grams > MAX_STRENGTH_ENTRY_GRAMS) return null
        return grams.roundToLong().toInt()
    }

    companion object {
        fun saver(profile: Profile) = listSaver<StrengthSetupDraft, String>(
            save = { listOf(it.mode.name, it.unit.name, it.bodyWeight) + it.known + it.working + it.reps },
            restore = { data ->
                StrengthSetupDraft(profile).apply {
                    mode = StrengthMode.valueOf(data[0])
                    unit = WeightUnit.valueOf(data[1])
                    bodyWeight = data[2]
                    val count = strengthSetupLifts.size
                    for (i in 0 until count) {
                        known[i] = data[i + 3]
                        working[i] = data[i + 3 + count]
                        reps[i] = data[i + 3 + count * 2]
                    }
                }
            },
        )
    }
}

@Composable
internal fun rememberStrengthSetup(profile: Profile): StrengthSetupDraft =
    rememberSaveable(profile.strength.reported, saver = StrengthSetupDraft.saver(profile)) { StrengthSetupDraft(profile) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StrengthSetupFields(draft: StrengthSetupDraft, includeBodyWeight: Boolean) {
    Text("For example, use a bench press, squat, deadlift or overhead press you already know.",
        style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StrengthMode.entries.forEach { mode ->
            SelectionChip(
                selected = draft.mode == mode, onClick = { draft.mode = mode },
                label = { Text(mode.label) }, modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
    if (includeBodyWeight || draft.mode != StrengthMode.SKIP) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            WeightUnit.entries.forEach { unit ->
                SelectionChip(
                    selected = draft.unit == unit, onClick = { draft.selectUnit(unit) },
                    label = { Text(unit.suffix) }, modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
    }
    if (includeBodyWeight) {
        OutlinedTextField(
            value = draft.bodyWeight, onValueChange = { draft.bodyWeight = weightInput(it) },
            label = { Text("Body weight (${draft.unit.suffix}, optional)") },
            isError = draft.bodyWeight.isNotBlank() && draft.bodyWeightGrams() == null,
            modifier = Modifier.fillMaxWidth(), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        )
    }
    if (draft.mode == StrengthMode.SKIP) {
        Text("Use a conservative starting weight. Logged sets can refine the estimate.",
            style = MaterialTheme.typography.bodyMedium)
        return
    }

    Text(
        if (draft.mode == StrengthMode.KNOWN) "Enter a max you already know. Leave other lifts blank."
        else "Enter a weight you already lift and your usual reps with it. Leave unfamiliar lifts blank.",
        style = MaterialTheme.typography.bodyMedium,
    )
    val workingMode = draft.mode == StrengthMode.WORKING
    var selectedLift by rememberSaveable { androidx.compose.runtime.mutableIntStateOf(0) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        strengthSetupLifts.forEachIndexed { index, lift ->
            SelectionChip(selected = selectedLift == index, onClick = { selectedLift = index }, label = { Text(lift.label) })
        }
    }
    strengthSetupLifts.forEachIndexed { index, lift ->
        if (index != selectedLift) return@forEachIndexed
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(lift.label, style = MaterialTheme.typography.titleSmall)
            val weights = if (workingMode) draft.working else draft.known
            val amountLabel = when {
                lift.pieces == 2 -> "Weight per dumbbell"
                workingMode -> "Working weight"
                else -> "Known max"
            }
            OutlinedTextField(
                value = weights[index], onValueChange = { weights[index] = weightInput(it) },
                label = { Text("$amountLabel (${draft.unit.suffix})") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                isError = draft.invalidLift(index),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            if (workingMode) OutlinedTextField(
                value = draft.reps[index], onValueChange = { draft.reps[index] = it.filter(Char::isDigit).take(2) },
                label = { Text("Reps (1 to $MAX_STRENGTH_ENTRY_REPS)") },
                modifier = Modifier.fillMaxWidth(), singleLine = true,
                isError = draft.invalidLift(index),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
    }
}

private fun parseWeightNumber(value: String): Double? =
    value.replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

private fun formatWeight(value: Double): String {
    val hundredths = (value * 100).roundToLong()
    return (hundredths / 100.0).toString().removeSuffix(".0")
}

private fun weightInput(raw: String): String = raw.filter { it.isDigit() || it == '.' || it == ',' }.take(8)
