package com.alderrhythm.app.engine

import com.alderrhythm.app.domain.*

enum class SupportItem {
    BENCH, CHAIR, MAT, WALL, COUNTER, WIDE_BAR, SHORT_BAR, V_HANDLE, ROPE, PREACHER_PAD, EXTENSION_CHAIN
}

/** Loads keep per-piece grams and count. Machine settings are stack labels in grams,
 * never an inferred physical pin number. Null plates means inventory cannot make that total. */
data class WorkoutPreparation(
    val loads: List<Load>,
    val supports: Set<SupportItem>,
    val barGrams: Int?,
    val platesByTotal: Map<Int, List<WeightStock>?>,
    val assumesHomeGymStack: Boolean,
) {
    val plates: List<WeightStock> get() = platesByTotal.values.filterNotNull().flatten()
        .groupBy { it.grams }.map { (_, sizes) -> sizes.maxBy { it.quantity } }
}

fun SessionPlan.getReady(equipment: Equipment): WorkoutPreparation {
    val loads = exercises.map { it.load }.filter { it.kind != LoadKind.BODYWEIGHT }
        .groupBy { it.copy(pieces = 1) }.values.map { group -> group.maxBy { it.pieces } }
    val totals = loads.filter { it.kind == LoadKind.BARBELL }.mapNotNull { it.grams }
    val supports = buildSet {
        for (rx in exercises) {
            val movement = plannableMovementById(rx.exercise.id)
            if (movement?.requiresBench == true) add(SupportItem.BENCH)
            // Use original catalog instructions even when the displayed directions are translated.
            val cues = (movement?.exercise ?: rx.exercise).directions.lowercase()
            if ("chair" in cues || (movement?.role != MovementRole.MAIN && cues.startsWith("sit "))) add(SupportItem.CHAIR)
            if (" mat " in " $cues " || " mat." in cues || " mat," in cues) add(SupportItem.MAT)
            if ("counter" in cues) add(SupportItem.COUNTER)
            if (rx.load.machine != Machine.HOME_GYM) {
                if ("wall" in cues) add(SupportItem.WALL)
                continue
            }
            if ("wide bar" in cues) add(SupportItem.WIDE_BAR)
            if ("short bar" in cues) add(SupportItem.SHORT_BAR)
            if ("v handle" in cues) add(SupportItem.V_HANDLE)
            if ("rope" in cues) add(SupportItem.ROPE)
            if ("preacher" in rx.exercise.id) add(SupportItem.PREACHER_PAD)
            if ("extension chain" in cues) add(SupportItem.EXTENSION_CHAIN)
        }
    }
    return WorkoutPreparation(loads, supports, equipment.barbellGrams?.takeIf { totals.isNotEmpty() },
        totals.associateWith { equipment.platesFor(it) },
        loads.any { it.machine == Machine.HOME_GYM } && equipment.machineLoads[Machine.HOME_GYM].orEmpty().none { it > 0 })
}

/** Bounded subset sum on one side. Greedy plate selection can strand a valid remainder. */
private fun Equipment.platesFor(total: Int): List<WeightStock>? {
    val bar = barbellGrams ?: return null
    if (bar !in 1..total || total > 500_000 || (total - bar) % 2 != 0) return null
    val side = (total - bar) / 2
    val used = IntArray(side + 1)
    val count = IntArray(side + 1)
    used[0] = -1
    for ((grams, stock) in plates.filter { it.grams in 1..side }.groupBy { it.grams }.toSortedMap(reverseOrder())) {
        var pairs = minOf(stock.sumOf { it.quantity.coerceAtLeast(0).toLong() } / 2, (side / grams).toLong()).toInt()
        var batch = 1
        while (pairs > 0 && used[side] == 0) {
            val n = minOf(batch, pairs)
            for (sum in side downTo grams * n) {
                if (used[sum] == 0 && used[sum - grams * n] != 0) {
                    used[sum] = grams
                    count[sum] = n
                }
            }
            pairs -= n
            batch *= 2
        }
    }
    if (used[side] == 0) return null
    val result = mutableMapOf<Int, Int>()
    var remaining = side
    while (remaining > 0) {
        val size = used[remaining]
        result[size] = result.getOrDefault(size, 0) + 2 * count[remaining]
        remaining -= size * count[remaining]
    }
    return result.map { WeightStock(it.key, it.value) }.sortedByDescending { it.grams }
}
