package com.alderrhythm.app.coach

import com.alderrhythm.app.catalog.*
import com.alderrhythm.app.domain.Machine
import com.alderrhythm.app.engine.Gear
import com.alderrhythm.app.engine.movementById
import kotlin.math.abs
import kotlin.math.roundToInt
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CuratedCoachCoverageTest {
    private val catalog by lazy {
        val relative = "src/main/assets/${ReferenceCatalog.ASSET_PATH}"
        ReferenceCatalog.read(listOf(File(relative), File("app", relative)).first(File::isFile).inputStream())
    }
    private val ids: List<String>
        get() = (CuratedExerciseLibrary.guidedIds + CuratedExerciseLibrary.referenceIds +
            CuratedExerciseLibrary.variations.values.flatten()).toList()

    private fun resolve(id: String): CoachRoutine {
        val name = movementById(id)?.exercise?.name ?: requireNotNull(catalog.find(id)) { "Unknown id $id" }.name
        return requireNotNull(CoachCatalog.findExact(id, name)) { "Missing coach demo for $id ($name)" }
    }

    private fun quant(v: Float): Int = (v * 500f).roundToInt()

    @Test
    fun everyCuratedMovementHasAnAnimatedCoach() {
        assertEquals(200, ids.size)
        assertEquals(200, ids.toSet().size)
        val missing = ids.filter { id ->
            val name = movementById(id)?.exercise?.name ?: requireNotNull(catalog.find(id)).name
            CoachCatalog.findExact(id, name) == null
        }
        assertEquals("Missing coach demos: $missing", emptyList<String>(), missing)
        val resolvedIds = ids.map { resolve(it).exerciseId }
        assertEquals("Duplicate resolved routine IDs", 200, resolvedIds.toSet().size)
    }

    @Test
    fun all200HaveVisibleMotionFiniteBoundsAndSmoothLoops() {
        val phases = (0..48).map { it / 48f }
        val completionIds = curatedCompletionRoutines().map { it.exerciseId }.toSet()

        val boundsErrors = mutableListOf<String>()
        val motionErrors = mutableListOf<String>()
        val loopErrors = mutableListOf<String>()

        for (id in ids) {
            val routine = resolve(id)
            val samples = phases.map { CoachCatalog.sample(routine, it).pose }

            for ((idx, pose) in samples.withIndex()) {
                val points = buildList {
                    addAll(pose.allLandmarks())
                    pose.propPoint?.let(::add)
                }
                for (pt in points) {
                    if (!pt.x.isFinite() || !pt.y.isFinite() || pt.x !in 0.01f..0.99f || pt.y !in 0.01f..0.99f) {
                        boundsErrors.add("$id@$idx: $pt")
                        break
                    }
                }
                if (!pose.gripAngleL.isFinite() || !pose.gripAngleR.isFinite() || !pose.chestExpansion.isFinite()) {
                    boundsErrors.add("$id@$idx: non-finite scalar")
                }
            }

            val first = samples.first()
            val maxDisp = samples.maxOf { p ->
                first.allLandmarks().zip(p.allLandmarks()).maxOf { (a, b) -> a.distanceTo(b) }
            }
            val breathDelta = samples.maxOf { it.chestExpansion } - samples.minOf { it.chestExpansion }
            val gripDelta = maxOf(
                samples.maxOf { it.gripAngleL } - samples.minOf { it.gripAngleL },
                samples.maxOf { it.gripAngleR } - samples.minOf { it.gripAngleR },
            )
            if (maxDisp <= 0.012f && breathDelta <= 0.015f && gripDelta <= 45f) {
                motionErrors.add("$id (disp=$maxDisp, breath=$breathDelta, grip=$gripDelta)")
            }

            val end = CoachCatalog.sample(routine, 0.9999f).pose
            val maxLoopGap = first.allLandmarks().zip(end.allLandmarks()).maxOf { (a, b) -> a.distanceTo(b) }
            val propGap = if (first.propPoint != null && end.propPoint != null) {
                first.propPoint.distanceTo(end.propPoint)
            } else 0f
            val gripGap = maxOf(abs(first.gripAngleL - end.gripAngleL), abs(first.gripAngleR - end.gripAngleR))
            if (id in completionIds) {
                val exactEnd = CoachCatalog.sample(routine, 1f).pose
                val exactGap = first.allLandmarks().zip(exactEnd.allLandmarks()).maxOf { (a, b) -> a.distanceTo(b) }
                if (exactGap > 0.002f || propGap > 0.002f || (gripGap > 1f && abs(gripGap - 360f) > 1f)) {
                    loopErrors.add("$id (exactGap=$exactGap, propGap=$propGap, gripGap=$gripGap)")
                }
            } else if (maxLoopGap > 0.01f) {
                loopErrors.add("$id (loopGap=$maxLoopGap)")
            }
        }
        assertTrue("Bounds errors:\n${boundsErrors.joinToString("\n")}", boundsErrors.isEmpty())
        assertTrue("Motion errors:\n${motionErrors.joinToString("\n")}", motionErrors.isEmpty())
        assertTrue("Loop errors:\n${loopErrors.joinToString("\n")}", loopErrors.isEmpty())
    }

    @Test
    fun all200HaveAppropriateEquipmentAndProps() {
        val mismatches = mutableListOf<String>()
        for (id in ids) {
            val routine = resolve(id)
            val guided = movementById(id)
            if (guided != null) {
                when (guided.gear) {
                    Gear.DUMBBELL -> if (routine.equipment !in setOf(CoachEquipment.DUMBBELL_PAIR, CoachEquipment.DUMBBELL_SINGLE)) {
                        mismatches.add("$id expected dumbbell, got ${routine.equipment}")
                    }
                    Gear.KETTLEBELL -> if (routine.equipment != CoachEquipment.KETTLEBELL) {
                        mismatches.add("$id expected kettlebell, got ${routine.equipment}")
                    }
                    Gear.BARBELL -> if (routine.equipment != CoachEquipment.BARBELL) {
                        mismatches.add("$id expected barbell, got ${routine.equipment}")
                    }
                    Gear.BAND -> if (routine.equipment != CoachEquipment.RESISTANCE_BAND) {
                        mismatches.add("$id expected band, got ${routine.equipment}")
                    }
                    else -> Unit
                }
                if (guided.requiresBench && routine.prop != CoachProp.BENCH) {
                    mismatches.add("$id expected BENCH, got ${routine.prop}")
                }
                if (guided.machine == Machine.STATIONARY_BIKE && routine.prop != CoachProp.STATIONARY_BIKE) {
                    mismatches.add("$id expected STATIONARY_BIKE, got ${routine.prop}")
                }
            } else {
                val entry = requireNotNull(catalog.find(id))
                val ok = when (entry.equipment) {
                    "ab roller" -> routine.prop == CoachProp.AB_ROLLER
                    "bands" -> routine.equipment == CoachEquipment.RESISTANCE_BAND
                    "barbell" -> routine.equipment == CoachEquipment.BARBELL
                    "body only" -> routine.equipment == CoachEquipment.NONE
                    "broomstick" -> routine.equipment == CoachEquipment.POLE
                    "dumbbell" -> routine.equipment in setOf(CoachEquipment.DUMBBELL_PAIR, CoachEquipment.DUMBBELL_SINGLE)
                    "e-z curl bar" -> routine.equipment == CoachEquipment.EZ_BAR
                    "elliptical" -> routine.prop == CoachProp.ELLIPTICAL
                    "exercise ball" -> routine.prop == CoachProp.STABILITY_BALL
                    "jump rope" -> routine.equipment == CoachEquipment.JUMP_ROPE
                    "kettlebells" -> routine.equipment in setOf(CoachEquipment.KETTLEBELL, CoachEquipment.KETTLEBELL_PAIR)
                    "medicine ball" -> routine.equipment == CoachEquipment.MEDICINE_BALL
                    "pull-up bar" -> routine.prop == CoachProp.PULL_UP_BAR
                    "rowing machine" -> routine.prop == CoachProp.ROWER
                    "stationary bike" -> routine.prop in setOf(CoachProp.STATIONARY_BIKE, CoachProp.RECUMBENT_BIKE)
                    "treadmill" -> routine.prop == CoachProp.TREADMILL
                    else -> true
                }
                if (!ok) {
                    mismatches.add("$id (catalog=${entry.equipment}) got equip=${routine.equipment} prop=${routine.prop}")
                }
            }
        }
        assertTrue("Equipment/prop mismatches:\n${mismatches.joinToString("\n")}", mismatches.isEmpty())
    }

    @Test
    fun all200HaveUniqueVisualAnimationSignatures() {
        val phases = (0..24).map { it / 24f }
        val bySignature = ids.groupBy { id ->
            val routine = resolve(id)
            val frames = phases.map { p ->
                val pose = CoachCatalog.sample(routine, p).pose
                listOf(
                    pose.allLandmarks().flatMap { listOf(quant(it.x), quant(it.y)) },
                    quant(pose.chestExpansion),
                    quant(pose.gripAngleL),
                    quant(pose.gripAngleR),
                    pose.propPoint?.let { quant(it.x) to quant(it.y) },
                    pose.pedalAngleDeg?.let(::quant),
                )
            }
            listOf(routine.view, routine.prop, routine.equipment, routine.support, routine.bandAnchor, routine.anchorPoint, frames)
        }
        val duplicates = bySignature.values.filter { it.size > 1 }
        assertTrue("Identical visual signatures: $duplicates", duplicates.isEmpty())
    }

    @Test
    fun fixedCompletionRoutinesSatisfyExerciseSpecificChecks() {
        fun sample(id: String, n: Int = 48): Pair<CoachRoutine, List<CoachPose>> {
            val r = resolve(id)
            return r to (0..n).map { CoachCatalog.sample(r, it.toFloat() / n).pose }
        }

        // 1. Dumbbell_Lying_Pronation: prone on bench, stationary elbowL, vertical -> horizontal forward.
        val (pronR, pron) = sample("Dumbbell_Lying_Pronation")
        assertEquals(CoachProp.BENCH, pronR.prop)
        assertTrue("pronation prone torso", pron.all { it.shoulderL.x > it.pelvis.x + 0.15f && abs(it.shoulderL.y - it.pelvis.y) < 0.03f })
        assertTrue("pronation elbow stationary", pron.all { it.elbowL.distanceTo(pron.first().elbowL) < 0.01f })
        assertTrue("pronation starts vertical down", pron.first().handL.y > pron.first().elbowL.y + 0.10f)
        val pronPeak = pron.maxBy { it.handL.x }
        assertTrue("pronation lifts horizontal forward", pronPeak.handL.x > pronPeak.elbowL.x + 0.10f && abs(pronPeak.handL.y - pronPeak.elbowL.y) < 0.02f)

        // 2 & 3. Dumbbell_Lying_Supination & External_Rotation: side-lying on bench, stationary elbow, lifts to vertical, distinct setups.
        val (supR, sup) = sample("Dumbbell_Lying_Supination")
        val (extR, ext) = sample("External_Rotation")
        assertEquals(CoachProp.BENCH, supR.prop)
        assertEquals(CoachProp.BENCH, extR.prop)
        assertNotEquals("External_Rotation must use a distinct view", supR.view, extR.view)
        assertTrue("supination elbow stationary", sup.all { it.elbowL.distanceTo(sup.first().elbowL) < 0.01f })
        assertTrue("ext rotation elbow stationary", ext.all { it.elbowL.distanceTo(ext.first().elbowL) < 0.01f })
        assertTrue("supination lifts to vertical", sup.minBy { it.handL.y }.let { it.handL.y < it.elbowL.y - 0.11f })
        assertTrue("ext rotation lifts to vertical", ext.minBy { it.handL.y }.let { it.handL.y < it.elbowL.y - 0.11f })
        assertTrue("distinct leg posture (bent vs straight knees)", abs(sup.first().ankleL.y - ext.first().ankleL.y) > 0.10f)

        // 4. Chest_And_Front_Of_Shoulder_Stretch: lightweight pole sweeps front -> overhead -> behind head.
        val (poleR, pole) = sample("Chest_And_Front_Of_Shoulder_Stretch")
        assertEquals(CoachEquipment.POLE, poleR.equipment)
        assertTrue("pole starts in front", pole.first().handL.x > pole.first().shoulderL.x)
        assertTrue("pole passes overhead", pole.any { it.handL.y < it.head.y })
        assertTrue("pole reaches behind head", pole.any { it.handL.x < it.shoulderL.x - 0.10f })

        // 5. Worlds_Greatest_Stretch: upright lunge, elbow beside front foot, straight-leg hamstring stretch with lifted toes.
        val (_, wgs) = sample("Worlds_Greatest_Stretch", 60)
        assertTrue("wgs upright low lunge", wgs.any { it.shoulderL.y < it.pelvis.y - 0.18f && it.kneeL.x > it.pelvis.x + 0.10f })
        assertTrue("wgs elbow beside front foot", wgs.any { it.elbowL.y > 0.70f && abs(it.elbowL.x - it.ankleL.x) < 0.06f })
        assertTrue("wgs hamstring straight leg with lifted toes", wgs.any {
            it.pelvis.distanceTo(it.ankleL) > BodyModel.LEG_REACH - 0.015f && it.footL.y < it.ankleL.y - 0.04f
        })

        // 6. Self-guided catalog instructions contain no partner/helper or em dashes.
        listOf("Adductor_Groin", "Lying_Glute", "Medicine_Ball_Chest_Pass").forEach { id ->
            val joined = requireNotNull(catalog.find(id)).steps.joinToString(" ")
            assertFalse("$id mentions partner", "partner" in joined.lowercase())
            assertFalse("$id mentions helper", "helper" in joined.lowercase())
            assertFalse("$id has em dash", '\u2014' in joined)
        }

        // 7. Kettlebell_Windmill: left arm stays overhead without crossing right shoulder; right hand reaches down.
        val (_, wind) = sample("Kettlebell_Windmill")
        assertTrue("windmill bell overhead", wind.all { it.handL.y < it.shoulderL.y - 0.20f })
        assertTrue("windmill no arm crossing", wind.all { it.handL.x < it.shoulderR.x })
        assertTrue("windmill free hand reaches down", wind.maxOf { it.handR.y - it.pelvis.y } > 0.10f)

        // 8. Dumbbell_Flyes & Incline_Dumbbell_Flyes: symmetrical front bench view opening wide left & right.
        val (flatFlyR, flatFly) = sample("Dumbbell_Flyes")
        val (incFlyR, incFly) = sample("Incline_Dumbbell_Flyes")
        val flatSpread = flatFly.maxOf { it.handL.distanceTo(it.handR) } - flatFly.minOf { it.handL.distanceTo(it.handR) }
        val incSpread = incFly.maxOf { it.handL.distanceTo(it.handR) } - incFly.minOf { it.handL.distanceTo(it.handR) }
        assertTrue("flat fly opens wide ($flatSpread)", flatSpread > 0.35f)
        assertTrue("incline fly opens wide ($incSpread)", incSpread > 0.35f)
        assertEquals(CoachView.FRONT, flatFlyR.view)
        assertEquals(CoachView.FRONT, incFlyR.view)
        assertEquals(CoachProp.BENCH, flatFlyR.prop)
        assertEquals(CoachProp.BENCH, incFlyR.prop)
        assertTrue("flat fly hands symmetric", flatFly.all { abs((it.handL.x + it.handR.x) - 1f) < 0.01f && it.handL.x < it.shoulderL.x + 0.05f && it.handR.x > it.shoulderR.x - 0.05f })
        assertTrue("incline fly hands symmetric", incFly.all { abs((it.handL.x + it.handR.x) - 1f) < 0.01f && it.handL.x < it.shoulderL.x + 0.05f && it.handR.x > it.shoulderR.x - 0.05f })
        assertTrue("incline fly distinct from flat fly", incFly.first().pelvis.y > flatFly.first().pelvis.y + 0.01f)

        // 9. Kettlebell_Turkish_Get-Up_Lunge_style: supine -> elbow/hand post -> stand, left hand locked overhead.
        val (_, tgu) = sample("Kettlebell_Turkish_Get-Up_Lunge_style", 60)
        assertTrue("tgu bell locked overhead", tgu.all { it.handL.y < it.shoulderL.y - 0.20f })
        assertTrue("tgu starts supine", tgu.first().shoulderL.y > 0.75f)
        assertTrue("tgu stands tall", tgu.any { it.head.y < 0.25f })

        // 10. Step-up_with_Knee_Raise: planted ankleL stays on step surface, trailing kneeR rises high.
        val (stepR, step) = sample("Step-up_with_Knee_Raise")
        assertEquals(CoachProp.STEP, stepR.prop)
        assertTrue("step foot on top surface", step.all {
            it.ankleL.x in 0.52f..0.72f && it.ankleL.y in 0.70f..0.73f && it.ankleL.distanceTo(step.first().ankleL) < 0.01f
        })
        assertTrue("step knee drive rises", step.any { it.kneeR.y < it.pelvis.y })

        // 11. Ab_Roller: hands stay together on wheel axle at floor height while rolling out and knees planted.
        val (abR, ab) = sample("Ab_Roller")
        assertEquals(CoachProp.AB_ROLLER, abR.prop)
        assertTrue("ab hands together at floor wheel height", ab.all {
            it.handL.distanceTo(it.handR) < 0.03f && it.handL.y in 0.80f..0.835f
        })
        assertTrue("ab wheel rolls out > 0.25", ab.maxOf { it.handL.x } - ab.minOf { it.handL.x } > 0.25f)
        assertTrue("ab knees stay planted", ab.all { it.kneeL.distanceTo(ab.first().kneeL) < 0.015f })

        // 12. Stability ball routines: ball stays resting on floor (center y ≈ 0.765f).
        listOf("Ball_Leg_Curl", "Exercise_Ball_Crunch", "Exercise_Ball_Pull-In", "Physioball_Hip_Bridge").forEach { id ->
            val (r, poses) = sample(id)
            assertEquals(CoachProp.STABILITY_BALL, r.prop)
            assertTrue("$id ball resting on floor", poses.all { requireNotNull(it.propPoint).y in 0.755f..0.775f })
        }
        val (_, blc) = sample("Ball_Leg_Curl")
        assertTrue("ball leg curl moves ball", blc.maxOf { it.propPoint!!.x } - blc.minOf { it.propPoint!!.x } > 0.08f)
        assertTrue("ball leg curl heels on ball", blc.all { abs(it.ankleL.x - it.propPoint!!.x) < 0.04f && it.ankleL.y in 0.65f..0.69f })
        val (_, pullIn) = sample("Exercise_Ball_Pull-In")
        assertTrue("ball pull-in moves ball", pullIn.maxOf { it.propPoint!!.x } - pullIn.minOf { it.propPoint!!.x } > 0.08f)
        assertTrue("ball pull-in ankles on ball", pullIn.all { abs(it.ankleL.x - it.propPoint!!.x) < 0.04f && it.ankleL.y in 0.65f..0.69f })
        val (_, pbhb) = sample("Physioball_Hip_Bridge")
        assertTrue("physioball bridge lifts hips", pbhb.maxOf { it.pelvis.y } - pbhb.minOf { it.pelvis.y } > 0.06f)
        assertTrue("physioball bridge feet flat on floor", pbhb.all { it.ankleL.y > 0.81f })

        // 13. Medicine ball release and reset.
        val (_, pass) = sample("Medicine_Ball_Chest_Pass")
        assertTrue("chest pass separates", pass.maxOf { it.propPoint!!.distanceTo(it.handL) } > 0.10f)
        assertTrue("chest pass returns to hands", pass.first().propPoint!!.distanceTo(pass.first().handL) < 0.04f)
        val (_, slam) = sample("Overhead_Slam")
        assertTrue("slam separates", slam.maxOf { it.propPoint!!.distanceTo(it.handL) } > 0.10f)
        assertTrue("slam hits floor", slam.maxOf { it.propPoint!!.y } >= 0.79f)
        assertTrue("slam returns to hands", slam.first().propPoint!!.distanceTo(slam.first().handL) < 0.04f)

        // 14. Kettlebell_Thruster: pair, squat + overhead press both hands.
        val (thrR, thr) = sample("Kettlebell_Thruster")
        assertEquals(CoachEquipment.KETTLEBELL_PAIR, thrR.equipment)
        assertTrue("thruster squats", thr.maxOf { it.pelvis.y } - thr.minOf { it.pelvis.y } > 0.10f)
        assertTrue("thruster presses both hands overhead", thr.any { it.handL.y < it.head.y && it.handR.y < it.head.y })

        // 15. Standing_Hip_Circles: wall supported, raised knee traces a circle off floor.
        val (hcR, hc) = sample("Standing_Hip_Circles")
        assertEquals(CoachProp.WALL, hcR.prop)
        assertTrue("hip circles knee x span", hc.maxOf { it.kneeL.x } - hc.minOf { it.kneeL.x } > 0.08f)
        assertTrue("hip circles knee y span", hc.maxOf { it.kneeL.y } - hc.minOf { it.kneeL.y } > 0.08f)
        assertTrue("hip circles raised foot off floor", hc.all { it.ankleL.y < 0.80f })

        // 16. Wrist_Circles: arms straight out in T, full wrist rotation.
        val (_, wc) = sample("Wrist_Circles")
        assertTrue("wrist circles T arms", wc.all { abs(it.elbowL.y - it.shoulderL.y) < 0.025f })
        assertTrue("wrist circles full rotation", wc.maxOf { it.gripAngleL } - wc.minOf { it.gripAngleL } >= 270f)

        // 17. Flutter_Kicks: prone on bench alternating legs.
        val (fkR, fk) = sample("Flutter_Kicks")
        assertEquals(CoachProp.BENCH, fkR.prop)
        assertNotNull(fkR.support)
        assertTrue("flutter kicks alternate legs", fk.any { it.ankleL.y < it.ankleR.y - 0.06f } && fk.any { it.ankleR.y < it.ankleL.y - 0.06f })
    }
}
