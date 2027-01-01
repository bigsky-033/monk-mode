package com.bigsky033.monkmode.gymlog.data

import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.addSet
import com.bigsky033.monkmode.gymlog.domain.changeDefaultUnit
import com.bigsky033.monkmode.gymlog.domain.changeNote
import com.bigsky033.monkmode.gymlog.domain.changeType
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.finish
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.removeSet
import com.bigsky033.monkmode.gymlog.domain.reopen
import com.bigsky033.monkmode.gymlog.domain.tick
import java.time.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest

/** Between the end of a Forgotten Workout and its Undo, the user can change its Exercises on their pages. */
class UndoForgottenTest {
    private val database = inMemoryDatabase()
    private val writes = WriteQueue()
    private val clock = TestClock()
    private val workouts = WorkoutStore(database, writes, clock)
    private val catalog = CatalogStore(database, writes)

    private val monday = LocalDate.of(2027, 1, 4)
    private val airSquat = newExercise("에어 스쿼트", ExerciseType.Reps, WeightUnit.Kg)
    private val wallSit = newExercise("월 싯", ExerciseType.Time, WeightUnit.Kg)
    private val shrug = newExercise("덤벨 슈러그", ExerciseType.WeightAndReps, WeightUnit.Kg)

    private val nothingTicked =
        Workout(monday).with(airSquat, 25).with(wallSit, 60).with(shrug, 15)

    /** The first Set of each Exercise has a tick. */
    private val ticked = nothingTicked.entries.zip(listOf(airSquat, wallSit, shrug))
        .fold(nothingTicked) { workout, (entry, exercise) ->
            workout.tick(entry.sets.first().id, exercise)
        }

    @AfterTest
    fun close() = database.close()

    @Test
    fun `all Sets come back after their Exercise got a weight, in the unit that was chosen`() =
        runTest {
            createExercises()
            val forgotten = finish(ticked)

            addWeights()
            workouts.bringBack(forgotten).getOrThrow()

            assertEquals(ticked.withNewUnit(WeightUnit.Lb), saved())
        }

    @Test
    fun `so they do when none has a tick`() = runTest {
        createExercises()
        val forgotten = finish(nothingTicked)

        addWeights()
        workouts.bringBack(forgotten).getOrThrow()

        assertEquals(nothingTicked.withNewUnit(WeightUnit.Lb), saved())
    }

    @Test
    fun `another Default Unit after that changes none of them`() = runTest {
        createExercises()
        val forgotten = finish(ticked)

        addWeights()
        listOf(airSquat, wallSit).forEach { exercise ->
            edit(exercise) { it.changeDefaultUnit(it.columns.first(), WeightUnit.Kg) }
        }
        workouts.bringBack(forgotten).getOrThrow()

        assertEquals(ticked.withNewUnit(WeightUnit.Lb), saved())
    }

    @Test
    fun `they also do when another Exercise was deleted`() = runTest {
        createExercises()
        val forgotten = finish(ticked)

        addWeights()
        val use = catalog.observeUse(shrug.id).first()
        assertEquals(Result.success(true), catalog.delete(shrug.id, confirmed = use))
        workouts.bringBack(forgotten).getOrThrow()

        val others = ticked.copy(entries = ticked.entries.dropLast(1))
        assertEquals(others.withNewUnit(WeightUnit.Lb), saved())
    }

    @Test
    fun `nothing else that changes about an Exercise is in the way`() = runTest {
        createExercises()
        val duplicate = newExercise("슈러그", ExerciseType.WeightAndReps, WeightUnit.Lb)
        catalog.save(duplicate).getOrThrow()
        listOf<suspend () -> Any>(
            { edit(shrug) { it.copy(name = "덤벨 슈러그 2") } },
            { edit(shrug) { it.copy(aliases = listOf("shrug"), tags = setOf("등")) } },
            { edit(shrug) { it.copy(fixedNote = "안장 4칸") } },
            { edit(shrug) { it.copy(hidden = true) } },
            { edit(shrug) { it.changeDefaultUnit(it.columns.first(), WeightUnit.Lb) } },
            { assertEquals(MergeResult.Merged, catalog.merge(duplicate.id, shrug.id).getOrThrow()) }
        ).forEach { change ->
            val forgotten = finish(ticked)

            change()
            workouts.bringBack(forgotten).getOrThrow()

            assertEquals(ticked, saved())
        }
    }

    @Test
    fun `all Sets come back when an earlier version has saved a unit without a weight`() = runTest {
        createExercises()
        val withUnit = ticked.withNewUnit(WeightUnit.Lb)
        // Not through the store, which does not do that any more
        database.workouts().insert(withUnit, clock.millis())
        clock.time = clock.time.plusDays(3)
        val forgotten = workouts.finishForgotten(onScreen = null).getOrThrow()
        assertEquals(listOf(withUnit), forgotten)

        assertEquals(forgotten, workouts.bringBack(forgotten).getOrThrow())

        assertEquals(ticked, saved())
    }

    @Test
    fun `no merge comes in between, also when it is the very next write`() = runTest {
        createExercises()
        val other = newExercise("슈러그", ExerciseType.WeightAndReps, WeightUnit.Kg)
        catalog.save(other).getOrThrow()
        workouts.edit(monday) { ticked }.getOrThrow()
        clock.time = clock.time.plusDays(3)

        val slowDatabase = CompletableDeferred<Unit>()
        launch(start = CoroutineStart.UNDISPATCHED) { writes.run { slowDatabase.await() } }
        val finishing = async(start = CoroutineStart.UNDISPATCHED) {
            workouts.finishForgotten(onScreen = null)
        }
        val merging = async(start = CoroutineStart.UNDISPATCHED) {
            catalog.merge(shrug.id, into = other.id)
        }
        slowDatabase.complete(Unit)

        assertEquals(Result.success(MergeResult.WorkoutNotSaved), merging.await())
        workouts.bringBack(finishing.await().getOrThrow()).getOrThrow()
        assertEquals(ticked, saved())

        workouts.setForUndo(emptyList())
        val merged = catalog.merge(shrug.id, into = other.id)
        assertEquals(Result.success(MergeResult.Merged), merged)
    }

    @Test
    fun `nothing is kept for Undo when its screen has ended meanwhile`() = runTest {
        createExercises()
        val other = newExercise("슈러그", ExerciseType.WeightAndReps, WeightUnit.Kg)
        catalog.save(other).getOrThrow()
        workouts.edit(monday) { nothingTicked }.getOrThrow()
        clock.time = clock.time.plusDays(3)

        endMeanwhile { workouts.finishForgotten(onScreen = null) }

        assertEquals(null, saved())
        val merged = catalog.merge(shrug.id, into = other.id)
        assertEquals(Result.success(MergeResult.Merged), merged)
    }

    @Test
    fun `no merge comes between an Undo that could not be saved and the next one`() = runTest {
        createExercises()
        val other = newExercise("슈러그", ExerciseType.WeightAndReps, WeightUnit.Kg)
        catalog.save(other).getOrThrow()
        val forgotten = finish(ticked)
        refuseWorkouts()

        val slowDatabase = CompletableDeferred<Unit>()
        launch(start = CoroutineStart.UNDISPATCHED) { writes.run { slowDatabase.await() } }
        val undoing = async(start = CoroutineStart.UNDISPATCHED) { workouts.bringBack(forgotten) }
        val merging = async(start = CoroutineStart.UNDISPATCHED) {
            catalog.merge(shrug.id, into = other.id)
        }
        // After the tap, Undo is not offered any more
        workouts.setForUndo(emptyList())
        slowDatabase.complete(Unit)

        assertTrue(undoing.await().isFailure)
        assertEquals(Result.success(MergeResult.WorkoutNotSaved), merging.await())
        execute("DROP TRIGGER refuse")
        workouts.bringBack(forgotten).getOrThrow()
        assertEquals(ticked, saved())
    }

    @Test
    fun `nothing is kept after such an Undo either when its screen has ended`() = runTest {
        createExercises()
        val other = newExercise("슈러그", ExerciseType.WeightAndReps, WeightUnit.Kg)
        catalog.save(other).getOrThrow()
        val forgotten = finish(ticked)
        refuseWorkouts()

        endMeanwhile { workouts.bringBack(forgotten) }

        execute("DROP TRIGGER refuse")
        val merged = catalog.merge(shrug.id, into = other.id)
        assertEquals(Result.success(MergeResult.Merged), merged)
    }

    /** The screen ends while the database has not done yet what it has [asked] for. */
    private suspend fun CoroutineScope.endMeanwhile(asked: suspend () -> Unit) {
        val slowDatabase = CompletableDeferred<Unit>()
        launch(start = CoroutineStart.UNDISPATCHED) { writes.run { slowDatabase.await() } }
        val screen = launch(start = CoroutineStart.UNDISPATCHED) { asked() }
        screen.cancelAndJoin()
        workouts.setForUndo(emptyList())
        slowDatabase.complete(Unit)
        writes.run { }
    }

    @Test
    fun `what the user has entered since then stays, also in a Set that got its weight only now`() =
        runTest {
            createExercises()
            val (squatSet, _, shrugSet) = ticked.entries.map { it.sets.first().id }
            listOf<(Workout) -> Workout?>(
                { it.changeValue(squatSet, shrug.columns.first(), 2_200) },
                { it.changeValue(shrugSet, shrug.columns.last(), 13) },
                { it.changeNote("벨트 없이") },
                { it.removeSet(squatSet) },
                { it.addSet(it.entries.first().id) },
                { it.reopen() },
                { null }
            ).forEach { change ->
                val forgotten = finish(ticked)
                addWeights()
                workouts.edit(monday) { it?.let(change) }.getOrThrow()
                val changed = saved()

                workouts.bringBack(forgotten).getOrThrow()

                assertEquals(changed, saved())
                takeWeightsAway()
            }
        }

    private suspend fun createExercises() =
        listOf(airSquat, wallSit, shrug).forEach { catalog.save(it).getOrThrow() }

    /** Saves the [workout], and finishes it 3 days later. */
    private suspend fun finish(workout: Workout): List<Workout> {
        workouts.edit(monday) { workout }.getOrThrow()
        clock.time = clock.time.plusDays(3)
        val forgotten = workouts.finishForgotten(onScreen = null).getOrThrow()
        assertEquals(listOf(workout), forgotten)
        assertEquals(workout.finish().takeIf { it.finished }, saved())
        return forgotten
    }

    /** What the pages of the two Exercises without a weight offer, also while a Workout uses them. */
    private suspend fun addWeights() {
        edit(airSquat) { it.changeType(ExerciseType.WeightAndReps, WeightUnit.Lb) }
        edit(wallSit) { it.changeType(ExerciseType.WeightAndTime, WeightUnit.Lb) }
    }

    /** Only possible while no Workout uses them, and no Undo. */
    private suspend fun takeWeightsAway() {
        workouts.edit(monday) { null }.getOrThrow()
        workouts.setForUndo(emptyList())
        listOf(airSquat, wallSit).forEach { exercise -> edit(exercise) { exercise } }
    }

    private suspend fun edit(exercise: Exercise, change: (Exercise) -> Exercise) =
        assertEquals(SaveResult.Saved, catalog.edit(exercise.id, change).getOrThrow())

    private suspend fun saved() = workouts.observe(monday).first()

    private suspend fun refuseWorkouts() = execute(
        "CREATE TRIGGER refuse BEFORE INSERT ON workout " +
            "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
    )

    private suspend fun execute(sql: String) = database.useWriterConnection { it.executeSQL(sql) }

    /** With two Sets of the [exercise]. The [number] is its reps or its seconds. */
    private fun Workout.with(exercise: Exercise, number: Int): Workout {
        val workout = add(exercise)
        val entry = workout.entries.last()
        val set = entry.sets.single().id
        return workout.changeValue(set, exercise.columns.last(), number).addSet(entry.id)
    }

    /** With the [unit] where there was none. */
    private fun Workout.withNewUnit(unit: WeightUnit) = copy(
        entries = entries.map { entry ->
            val sets = entry.sets.map { set ->
                set.copy(values = set.values.map { it.copy(unit = it.unit ?: unit) })
            }
            entry.copy(sets = sets)
        }
    )
}
