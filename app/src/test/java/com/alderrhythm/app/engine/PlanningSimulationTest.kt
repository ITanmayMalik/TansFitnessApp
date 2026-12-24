package com.alderrhythm.app.engine

import com.alderrhythm.app.data.*
import com.alderrhythm.app.domain.*
import org.junit.Assert.*
import org.junit.Test
import kotlin.random.Random

/** Plays random people through the planner and checks the rules that must hold for all of them. */
class PlanningSimulationTest {
    private val engine = AlderPlanEngine()

    private fun Random.profile(): Profile {
        val weights = listOf(2_000, 4_000, 5_000, 8_000, 12_000, 16_000, 24_000)
        return Profile(
            experience = Experience.entries.random(this), difficulty = nextInt(4), daysPerWeek = nextInt(1, 8),
            minutesPerSession = listOf(10, 20, 25, 30, 45, 60).random(this), workoutStyle = WorkoutStyle.entries.random(this),
            equipmentPreference = EquipmentPreference.entries.random(this),
            equipment = Equipment(
                dumbbells = weights.filter { nextInt(3) == 0 }.map { WeightStock(it, 2) },
                kettlebells = weights.filter { nextInt(5) == 0 }.map { WeightStock(it, 1 + nextInt(2)) },
                bands = BandStrength.entries.filter { nextInt(4) == 0 }.toSet(),
                bench = nextBoolean(),
            ),
            health = HealthFlags(boneDensityConcern = nextInt(6) == 0, pelvicFloorSymptoms = nextInt(6) == 0,
                painfulJoints = Joint.entries.filter { nextInt(20) == 0 }.toSet()),
        )
    }

    private fun plans(profile: Profile, history: List<Workout> = emptyList()) =
        engine.weekly(profile, history).days + guidedQuickWorkouts.mapNotNull { engine.buildGuidedSession(it, profile, history) }

    private fun SessionPlan.ids() = exercises.map { it.exercise.id }

    private fun role(id: String) = requireNotNull(plannableMovementById(id)).role

    /** Disliked exercises may only stay when the workout has nothing else of that kind left to use. */
    private fun unnecessary(before: List<SessionPlan>, after: List<SessionPlan>, disliked: Set<String>): List<String> {
        val known = before.flatMap { it.ids() }.toSet() - disliked
        return after.flatMap { plan -> plan.ids().filter { it in disliked }.filter { id ->
            val same = plan.ids().filter { role(it) == role(id) }
            known.any { role(it) == role(id) && it !in same } || (role(id) != MovementRole.MAIN && same.size > 1)
        }.map { "$it in ${plan.title}: ${plan.ids()}" } }
    }

    private fun less(ids: Collection<String>) =
        ids.associateWith { ExercisePreference(reaction = ExerciseReaction.LESS, reactionOverride = true) }

    @Test fun dislikedExercisesDisappearFromEveryWorkout() {
        val random = Random(7); var tried = 0; var kept = 0; val wrong = mutableListOf<String>()
        repeat(150) {
            val profile = random.profile()
            val before = plans(profile)
            val shown = before.flatMap { it.ids() }.distinct().shuffled(random)
            for (ids in shown.take(6).map(::listOf) + listOf(shown.take(4), shown.take(10))) {
                val after = plans(profile.copy(exercisePreferences = less(ids)))
                tried++
                if (after.any { plan -> plan.ids().any { it in ids } }) kept++
                wrong += unnecessary(before, after, ids.toSet())
                assertEquals("A dislike must not remove a workout", before.map { it.title }, after.map { it.title })
                after.forEachIndexed { i, plan ->
                    fun mains(p: SessionPlan) = p.ids().count { role(it) == MovementRole.MAIN }
                    assertTrue("${plan.title} ${plan.ids()} was ${before[i].ids()}", mains(plan) >= minOf(6, mains(before[i])))
                    assertEquals(plan.ids().size, plan.ids().toSet().size)
                }
            }
        }
        println("FIT dislikes: $tried tried, $kept kept something because nothing else suits, ${wrong.size} wrong")
        wrong.take(12).forEach { println("FIT   $it") }
        assertTrue(wrong.isEmpty())
    }

    @Test fun dislikingAWholeWorkoutReplacesItsExercisesNextTime() {
        val random = Random(11); var total = 0; var replaced = 0; val wrong = mutableListOf<String>()
        repeat(150) {
            val profile = random.profile()
            val before = plans(profile)
            val plan = before.random(random)
            val logs = plan.exercises.mapIndexed { i, rx -> SetLog(i, rx.exercise, rx.load, rx.target(), 5, 2) }
            val history = listOf(Workout("w", 1, plan, CheckIn(), logs, 3, exerciseReaction = ExerciseReaction.LESS, exerciseReactionAt = 3))
            val main = plan.ids().filter { role(it) == MovementRole.MAIN }.toSet()
            val after = plans(profile, history)
            wrong += unnecessary(plans(profile, listOf(history.single().copy(exerciseReaction = null))), after, main)
            val again = after.firstOrNull { it.title == plan.title && it.dayIndex == plan.dayIndex } ?: return@repeat
            total += main.size; replaced += main.count { it !in again.ids() }
        }
        println("FIT whole workout: $replaced of $total exercises replaced, ${wrong.size} wrong"); wrong.take(8).forEach { println("FIT   $it") }
        assertTrue(wrong.isEmpty())
    }

    @Test fun everyExerciseHasThreeToFiveAlternatives() {
        val random = Random(21); val counts = sortedMapOf<Int, Int>(); val short = mutableMapOf<String, Int>(); val other = mutableMapOf<String, Int>()
        repeat(200) {
            val profile = random.profile()
            plans(profile).shuffled(random).take(8).forEach { plan ->
                val workout = Workout("w", 1, plan, CheckIn())
                plan.exercises.forEachIndexed { slot, rx ->
                    val n = engine.alternatives(profile, workout, slot, emptyList()).size
                    counts.merge(n, 1, Int::plus)
                    // With two or more sore joints there may be nothing else that is safe.
                    if (profile.health.painfulJoints.size <= 1) assertTrue("${profile.health} ${rx.exercise.id} $n", n in 3..5)
                    if (n < 3) short.merge("${rx.exercise.focus}/${role(rx.exercise.id)}", 1, Int::plus)
                    if (engine.alternatives(profile, workout, slot, emptyList()).any { it.exercise.focus != rx.exercise.focus })
                        other.merge("${rx.exercise.focus} ${rx.exercise.id}", 1, Int::plus)
                }
            }
        }
        println("FIT   needed another area: ${other.values.sum()} ${other.toList().sortedByDescending { it.second }.take(14)}")
        println("FIT alternatives per exercise: $counts"); println("FIT   too few: ${short.toList().sortedByDescending { it.second }}")
        assertTrue(counts.keys.max() <= 5 && short.values.sum() < 20)
    }

    @Test fun swappingAgainAndAgainNeverRepeatsAnExercise() {
        val random = Random(33); var swaps = 0
        repeat(60) {
            val profile = random.profile()
            var workout = Workout("w", 1, plans(profile).random(random), CheckIn())
            if (workout.plan.exercises.size < 4) return@repeat
            // The first two exercises are done, so they may never be offered anywhere else.
            val done = workout.plan.ids().take(2)
            workout = workout.copy(sets = workout.plan.exercises.take(2).mapIndexed { i, rx -> SetLog(i, rx.exercise, rx.load, rx.target(), 5, 2) })
            repeat(25) {
                val slot = random.nextInt(2, workout.plan.exercises.size)
                val options = engine.alternatives(profile, workout, slot, emptyList())
                assertTrue(options.size <= 5 && (options.size >= 3 || profile.health.painfulJoints.size > 1))
                assertTrue(options.none { it.exercise.id in workout.plan.ids() || it.exercise.id in done })
                workout = workout.copy(plan = workout.plan.copy(exercises = workout.plan.exercises.toMutableList().apply { options.randomOrNull(random)?.let { set(slot, it) } }))
                assertEquals(workout.plan.ids().size, workout.plan.ids().toSet().size); swaps++
            }
        }
        println("FIT repeated swapping: $swaps swaps, 0 repeats")
    }

    @Test fun swapsRespectBonesPelvicFloorAndSoreDays() {
        val random = Random(44); var checked = 0
        repeat(150) {
            val base = random.profile()
            val profile = base.copy(personal = base.personal.copy(bodyWeightGrams = listOf(null, 60_000, 80_000).random(random)))
            val plan = plans(profile).random(random)
            for (checkIn in listOf(CheckIn(), CheckIn(jointPain = Severity.MODERATE))) plan.exercises.indices.forEach { slot ->
                for (rx in engine.alternatives(profile, Workout("w", 1, plan, checkIn), slot, emptyList())) {
                    val movement = plannableMovementById(rx.exercise.id)!!; val id = rx.exercise.id; checked++
                    assertTrue(id, movement.joints.none { it in profile.health.painfulJoints })
                    if (profile.health.boneDensityConcern) assertTrue(id, !movement.spinalBending && id !in setOf("Bent_Over_Two-Dumbbell_Row", "Tricep_Dumbbell_Kickback", "One-Arm_Kettlebell_Row"))
                    if (profile.health.pelvicFloorSymptoms) assertTrue(id, !movement.impact && !(movement.spinalBending && rx.exercise.focus == Focus.CORE))
                    if (checkIn.jointPain == Severity.MODERATE) assertFalse(id, movement.impact)
                    if (id == "Dumbbell_Lunges") assertTrue("${rx.load}", rx.load.grams!! <= 16_000)
                    if (id == "Kettlebell_Overhead_Triceps_Extension") assertTrue("${rx.load}", rx.load.grams!! <= 12_000)
                }
            }
        }
        println("FIT safety: $checked suggestions checked")
    }

    @Test fun swapsNeverRepeatAnExerciseAlreadyInTheWorkout() {
        val random = Random(8); var all = 0; var repeated = 0
        repeat(80) {
            val profile = random.profile()
            plans(profile).take(5).forEach { plan ->
                val workout = Workout("w", 1, plan, CheckIn())
                plan.exercises.indices.forEach { slot -> engine.alternatives(profile, workout, slot, emptyList()).forEach {
                    all++; if (it.exercise.id in plan.ids()) repeated++
                } }
            }
        }
        println("FIT swaps: $repeated of $all suggestions were already in the workout")
        assertEquals(0, repeated)
    }

    @Test fun dislikingAFinishedWorkoutCoversEveryExerciseDone() {
        val random = Random(9); var done = 0; var missed = mutableSetOf<String>()
        repeat(150) {
            val profile = random.profile()
            plans(profile).take(6).forEach { plan ->
                val main = plan.exercises.withIndex().filter { plannableMovementById(it.value.exercise.id)!!.role == MovementRole.MAIN }
                val workout = Workout("w", 1, plan, CheckIn(), main.map { (i, rx) -> SetLog(i, rx.exercise, rx.load, rx.target(), 5, 2) }, 3,
                    exerciseReaction = ExerciseReaction.LESS, exerciseReactionAt = 3)
                done += main.size; missed += main.map { it.value.exercise.id } - workout.ratedExerciseIds()
            }
        }
        println("FIT votes: $done exercises rated, ignored: $missed")
        assertTrue(missed.isEmpty())
    }

    @Test fun dislikingMidWorkoutSwapsOnlyExercisesNotStarted() {
        val random = Random(12); var swapped = 0; var kept = 0
        repeat(150) {
            val profile = random.profile()
            val plan = plans(profile).random(random)
            val slot = plan.exercises.indices.random(random)
            val rx = plan.exercises[slot]
            val disliking = profile.copy(exercisePreferences = less(listOf(rx.exercise.id)))
            val draft = Workout("w", 1, plan, CheckIn())
            val after = draft.replacingDisliked(rx.exercise.id, disliking, emptyList(), engine)
            if (after == draft) kept++ else {
                swapped++
                assertFalse(rx.exercise.id in after.plan.ids())
                assertEquals(plan.exercises.size, after.plan.ids().toSet().size)
                val new = after.plan.exercises[slot]
                assertEquals(role(rx.exercise.id), role(new.exercise.id))
                assertTrue("$rx -> $new", new.exercise.focus == Focus.CARDIO || new.exercise.targetUnit == TargetUnit.REPS || new.target() <= 90)
                assertEquals(plan.exercises.filterIndexed { i, _ -> i != slot }, after.plan.exercises.filterIndexed { i, _ -> i != slot })
            }
            val started = draft.copy(sets = listOf(SetLog(slot, rx.exercise, rx.load, rx.target(), 5, 2)))
            assertEquals(started, started.replacingDisliked(rx.exercise.id, disliking, emptyList(), engine))
        }
        println("FIT mid-workout: $swapped swapped, $kept had nothing suitable to swap to")
        assertTrue(swapped > kept)
    }

    @Test fun hiddenWorkoutsAreSavedAndCanComeBack() {
        val hidden = Profile().withWorkoutHidden("chest", true)
        val restored = decodeBackup(encodeBackup(FitnessBackup(1, hidden, emptyList(), 60))).profile!!
        assertEquals(setOf("chest"), restored.hiddenWorkouts)
        assertEquals(hidden.trainingInputs(), Profile().trainingInputs())
        assertTrue(restored.withWorkoutHidden("chest", false).hiddenWorkouts.isEmpty())
    }

    @Test fun likedExercisesShowUpMoreOften() {
        val random = Random(13); var before = 0; var after = 0; var worse = 0
        repeat(150) {
            val profile = random.profile().copy(daysPerWeek = 7)
            val plain = plans(profile)
            val id = plain.flatMap { it.ids() }.filter { role(it) == MovementRole.MAIN }.distinct().random(random)
            val liked = plans(profile.copy(exercisePreferences = mapOf(id to ExercisePreference(reaction = ExerciseReaction.MORE))))
            val a = plain.count { id in it.ids() }; val b = liked.count { id in it.ids() }
            before += a; after += b; if (b < a) worse++
        }
        println("FIT likes: shown $before times before, $after after, $worse shown less")
        assertTrue(after > before && worse == 0)
    }

    @Test fun sideRaisesStartLighterThanPresses() {
        val random = Random(15); var seen = 0
        repeat(300) {
            val profile = random.profile()
            for (rx in plans(profile).flatMap { it.exercises }) if (rx.exercise.id in setOf("dumbbell-lateral-raise", "dumbbell-reverse-fly")) {
                val limit = when (profile.experience) { Experience.NEW -> 2_500; Experience.RETURNING -> 4_000; Experience.REGULAR -> 8_750 }
                seen++; assertTrue("${profile.experience} ${rx.load}", rx.load.grams!! <= limit)
            }
        }
        assertTrue(seen > 50)
    }

    /** Eight weeks of training: random check-ins, efforts, difficulty answers and votes, saved and loaded as the app does. */
    @Test fun eightWeeksOfTrainingStaySafeOwnedAndValid() {
        val random = Random(14); var workouts = 0; var heavier = 0
        repeat(30) { person ->
            var profile = random.profile().let { it.copy(daysPerWeek = it.daysPerWeek.coerceAtMost(4)) }
            val history = mutableListOf<Workout>()
            repeat(8 * profile.daysPerWeek) { n ->
                val checkIn = CheckIn(sleep = if (random.nextInt(8) == 0) Severity.MODERATE else Severity.NONE)
                val quick = guidedQuickWorkouts.random(random).takeIf { random.nextInt(4) == 0 }
                val plan = quick?.let { engine.buildGuidedSession(it, profile, history) }
                    ?: engine.session(profile, n % profile.daysPerWeek, checkIn, history) ?: return@repeat
                val label = "person $person workout $n ${plan.title}"
                val ids = plan.ids()
                assertEquals(label, ids.size, ids.toSet().size)
                for (rx in plan.exercises) {
                    val movement = plannableMovementById(rx.exercise.id)!!
                    assertTrue(label, movement.joints.none { it in profile.health.painfulJoints })
                    assertTrue(label, !movement.requiresBench || profile.equipment.bench)
                    assertTrue(label, !(movement.spinalBending && profile.health.boneDensityConcern))
                    assertTrue(label, rx.load in rx.loadOptions && rx.sets in 1..12 && rx.minimum <= rx.maximum)
                    val owned = when (rx.load.kind) {
                        LoadKind.DUMBBELL -> profile.equipment.dumbbells.map { it.grams }
                        LoadKind.KETTLEBELL -> profile.equipment.kettlebells.map { it.grams }
                        else -> null
                    }
                    if (owned != null) assertTrue("$label ${rx.load}", rx.load.grams in owned)
                    val last = history.flatMap { it.sets }.lastOrNull { it.exercise.id == rx.exercise.id }?.load?.grams
                    if (last != null && (rx.load.grams ?: 0) > last) heavier++
                }
                val at = (n + 1) * 100_000L
                val logs = plan.exercises.flatMapIndexed { i, rx ->
                    List(if (random.nextInt(10) == 0) 0 else rx.sets) { SetLog(i, rx.exercise, rx.load, rx.target(), random.nextInt(4, 8), at + 1) }
                }
                val vote = listOf(null, null, null, ExerciseReaction.LESS, ExerciseReaction.MORE).random(random)
                val workout = Workout("w$n", at, plan, checkIn, logs, at + 2, feedback = listOf(-1, 0, 0, 1).random(random),
                    exerciseReaction = vote, exerciseReactionAt = vote?.let { at + 2 })
                if (workout.hasTrainingSets()) profile = profile.afterLoggedEffort(workout).afterTrainingFeedback(workout.feedback!!)
                history += workout; workouts++
            }
            val backup = FitnessBackup(1, profile, history, 60)
            assertEquals(backup, decodeBackup(encodeBackup(backup)))
        }
        println("FIT eight weeks: $workouts workouts, weight went up $heavier times")
        assertTrue(heavier > 0)
    }

    @Test fun feedbackMovesDifficultyTheRightWay() {
        val random = Random(10); val bad = mutableListOf<String>()
        repeat(150) {
            val profile = random.profile()
            val plan = plans(profile).first()
            fun work(p: Profile) = plans(p).filter { !it.lighter }.map { it.averageDifficulty(p) }.average()
            var easy = profile; var hard = profile
            repeat(3) { easy = easy.afterTrainingFeedback(-1); hard = hard.afterTrainingFeedback(1) }
            if (work(easy) < work(profile) - 0.15) bad += "easier after 'too easy': ${work(profile)} -> ${work(easy)}"
            if (work(hard) > work(profile) + 0.15) bad += "harder after 'too hard': ${work(profile)} -> ${work(hard)}"
            assertTrue(plan.exercises.isNotEmpty())
        }
        println("FIT feedback: ${bad.size} of 300 went the wrong way"); bad.take(6).forEach { println("FIT   $it") }
        assertTrue(bad.isEmpty())
    }
}
