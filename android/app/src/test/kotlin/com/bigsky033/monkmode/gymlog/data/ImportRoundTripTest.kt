package com.bigsky033.monkmode.gymlog.data

import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.Routine
import com.bigsky033.monkmode.gymlog.domain.RoutineEntry
import com.bigsky033.monkmode.gymlog.domain.ValueType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.WorkoutEntry
import com.bigsky033.monkmode.gymlog.domain.WorkoutSet
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.addAlias
import com.bigsky033.monkmode.gymlog.domain.addSet
import com.bigsky033.monkmode.gymlog.domain.addTag
import com.bigsky033.monkmode.gymlog.domain.canShareWeight
import com.bigsky033.monkmode.gymlog.domain.changeLabel
import com.bigsky033.monkmode.gymlog.domain.changeNote
import com.bigsky033.monkmode.gymlog.domain.changeNoteOfEntry
import com.bigsky033.monkmode.gymlog.domain.changeNoteOfSet
import com.bigsky033.monkmode.gymlog.domain.changeTargetReps
import com.bigsky033.monkmode.gymlog.domain.changeTargetSets
import com.bigsky033.monkmode.gymlog.domain.changeType
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.duplicate
import com.bigsky033.monkmode.gymlog.domain.finish
import com.bigsky033.monkmode.gymlog.domain.markWarmUp
import com.bigsky033.monkmode.gymlog.domain.moveDown
import com.bigsky033.monkmode.gymlog.domain.moveUp
import com.bigsky033.monkmode.gymlog.domain.newExercise
import com.bigsky033.monkmode.gymlog.domain.newRoutine
import com.bigsky033.monkmode.gymlog.domain.newSuperset
import com.bigsky033.monkmode.gymlog.domain.partOf
import com.bigsky033.monkmode.gymlog.domain.removeEntry
import com.bigsky033.monkmode.gymlog.domain.rename
import com.bigsky033.monkmode.gymlog.domain.reopen
import com.bigsky033.monkmode.gymlog.domain.swap
import com.bigsky033.monkmode.gymlog.domain.switchUnit
import com.bigsky033.monkmode.gymlog.domain.tick
import com.bigsky033.monkmode.gymlog.domain.untick
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Whatever the user does, what the app has exported can be imported again, and is the same then. */
@RunWith(RobolectricTestRunner::class)
class ImportRoundTripTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun `everything comes back after the data of the app was cleared`() = runTest {
        val routines = mutableListOf<Routine>()
        val entries = (0 until 25).flatMap { seed ->
            val old = ImportTestPhone(folder.newFolder())
            old.previousData.deleteRecursively()
            RandomUser(old, Random(seed)).train()
            val time = old.clock.time
            val before = old.content()
            val text = old.backup()
            old.close()

            val new = ImportTestPhone(folder.newFolder())
            new.start().import(new.file(text))

            assertEquals(before, new.content(), "Seed $seed")
            new.clock.time = time
            assertEquals(text, new.backup(), "Seed $seed")
            new.close()
            routines += before.routines
            before.workouts.flatMap { it.workout.entries }
        }
        assertHasEverything(entries.flatMap { it.sets })
        assertHasEverything(entries)
        assertHasEverything(routines)
    }

    private suspend fun ImportTestPhone.backup() =
        ByteArrayOutputStream().also { BackupMaker(data, clock).content().writeTo(it) }
            .toByteArray().decodeToString()

    /** Otherwise, the test above would not say much. */
    private fun assertHasEverything(sets: List<WorkoutSet>) {
        val values = sets.flatMap { it.values }
        ValueType.entries.forEach { type -> assertTrue(values.any { it[type] != null }, "$type") }
        val units = values.filter { it.weight != null }.map { it.unit }.toSet()
        assertEquals(WeightUnit.entries.toSet(), units)
        val marks = sets.map { it.performed to it.warmUp }.toSet()
        assertEquals(4, marks.size)
        assertTrue(sets.any { it.label != "" } && sets.any { it.note != "" })
        assertTrue(sets.any { it.values.size > 1 })
    }

    @JvmName("assertEntriesHaveEverything")
    private fun assertHasEverything(entries: List<WorkoutEntry>) {
        val (linked, others) = entries.partition { it.routineId != null }
        listOf(
            linked.count { it.targetSets != null && it.targetReps != "" },
            linked.count { it.targetSets == null && it.targetReps == "" },
            linked.count { it.routineNote != "" && it.note != "" },
            // The Routine was deleted
            others.count { it.targetSets != null }
        ).let { counts -> assertTrue(counts.all { it > 0 }, "$counts") }
    }

    @JvmName("assertRoutinesHaveEverything")
    private fun assertHasEverything(routines: List<Routine>) {
        val entries = routines.flatMap { it.entries }
        listOf<(RoutineEntry) -> Boolean>(
            { it.targetSets == null && it.targetReps != "" },
            { it.targetSets != null && it.targetReps == "" },
            { it.note != "" }
        ).forEach { assertTrue(entries.any(it)) }
        assertTrue(routines.any { it.entries.isEmpty() })
        assertTrue(routines.groupingBy { it.name }.eachCount().any { it.value > 1 })
    }
}

/** Uses the app at random, but only in the ways that the screens allow. */
private class RandomUser(private val phone: ImportTestPhone, private val random: Random) {
    private val texts = listOf(
        "벨트 없이",
        "💪🏽 \"천천히\" \\ 'x' / </b>",
        "둘째 줄\n\r\n\t끝",
        "null",
        "{\"note\": []}",
        "=1+1",
        "\u0000\u0001\u001F\u007F",
        "\u2028\u202E\uFEFF\uFFFD",
        "e\u0301 ㅎㅏㄴ \u1112\u1161\u11AB",
        "길".repeat(5_000)
    )

    suspend fun train() {
        val exercises = List(10) { exercise(it) }
        exercises.forEach { phone.catalog.save(it).getOrThrow() }
        repeat(random.nextInt(1, 5)) { phone.changeRoutines(exercises) }
        repeat(8) { day ->
            phone.clock.time =
                LocalDateTime.of(2030, 5, 1 + day, 19, 0, 0, random.nextInt(1_000_000_000))
            val workout = workout(phone.clock.time.toLocalDate(), exercises)
            phone.workouts.edit(workout.date) { workout }.getOrThrow()
            if (random.nextInt(4) == 0) phone.changeRoutines(exercises)
        }
        exercises.filter {
            it.parts.singleOrNull()?.type == ExerciseType.Reps
        }.forEach { exercise ->
            phone.catalog.edit(exercise.id) {
                it.changeType(ExerciseType.WeightAndReps, WeightUnit.entries.random(random))
            }.getOrThrow()
        }
        val onScreen = workout(phone.clock.time.toLocalDate(), exercises)
        if (random.nextBoolean()) phone.workouts.setUnsaved(onScreen)
        phone.routines.observeAll().first().filter { random.nextInt(4) == 0 }
            .forEach { phone.routines.delete(it.id).getOrThrow() }
    }

    private fun text() = texts.random(random)

    /** Makes a new Routine or a copy, and changes something about the others. */
    private suspend fun ImportTestPhone.changeRoutines(exercises: List<Exercise>) {
        val all = routines.observeAll().first()
        val original = all.randomOrNull(random).takeIf { random.nextBoolean() }
        val new = original?.duplicate(original.name) ?: newRoutine(text() + ".")
        routines.add(new, below = original?.id).getOrThrow()
        routines.move(
            (all + new).random(random).id,
            places = listOf(-1, 1).random(random)
        ).getOrThrow()
        if (random.nextInt(4) > 0) {
            val changed = (0 until 20).fold(new) { routine, _ -> routine.change(exercises) }
            routines.edit(new.id) { changed }.getOrThrow()
            if (random.nextBoolean()) routines.setUnsaved(changed.change(exercises))
        }
    }

    private fun Routine.change(exercises: List<Exercise>): Routine {
        val entry = entries.randomOrNull(random)?.id.orEmpty()
        return when (random.nextInt(8)) {
            0 -> rename("${text()}!")
            1 -> moveUp(entry)
            2 -> moveDown(entry)
            3 -> removeEntry(entry)
            4 -> changeTargetSets(entry, (1..99).random(random).takeIf { random.nextBoolean() })
            5 -> changeTargetReps(entry, listOf("", "8–12", text()).random(random))
            6 -> changeNoteOfEntry(entry, text())
            else -> add(exercises.random(random))
        }
    }

    private fun exercise(number: Int): Exercise {
        val unit = WeightUnit.entries.random(random)
        val types = List(random.nextInt(1, 4)) { ExerciseType.entries.random(random) }
        val name = "$number ${text()}"
        val new = if (types.size == 1) {
            newExercise(name, types.single(), unit)
        } else {
            val parts = types.mapIndexed { index, type -> partOf(type, unit, "$index ${text()}") }
            newSuperset(name, parts, canShareWeight(types) && random.nextBoolean())
        }
        return new.copy(fixedNote = text().trim(), hidden = random.nextBoolean())
            .let { if (random.nextBoolean()) it.addAlias("Alias $number ${text()}") else it }
            .let { if (random.nextBoolean()) it.addTag("b ${text()}").addTag("A") else it }
    }

    private suspend fun workout(date: LocalDate, exercises: List<Exercise>): Workout {
        val byId = exercises.associateBy { it.id }
        val routines = phone.routines.observeAll().first().filter { random.nextInt(3) == 0 }
            .fold(Workout(date)) { workout, it -> workout.add(it, exercises) }
        val start = List(random.nextInt(4)) { exercises.random(random) }
            .fold(routines) { workout, it -> workout.add(it) }
        val end = (0 until 60).fold(start) { workout, _ -> workout.change(byId) }
        return when (random.nextInt(4)) {
            0 -> end
            1 -> end.finish().reopen()
            else -> end.finish()
        }
    }

    private fun Workout.change(exercises: Map<String, Exercise>): Workout {
        val entry = entries.randomOrNull(random) ?: return changeNote(text())
        val exercise = exercises.getValue(entry.exerciseId)
        val set = entry.sets.random(random)
        val column = exercise.columns.randomOrNull(random)
        return when (random.nextInt(13)) {
            0 -> changeNote(text())
            1 -> changeNoteOfEntry(entry.id, text())
            2 -> changeNoteOfSet(set.id, text())
            3 -> changeLabel(set.id, text(), used = emptyList())
            4 -> addSet(entry.id)
            5 -> markWarmUp(set.id, random.nextBoolean())
            6 -> moveUp(entry.id)
            7 -> untick(set.id)
            8 -> if (column?.type == ValueType.Weight) switchUnit(entry.id, column) else this
            9 -> tick(set.id, exercise)
            10 -> swap(entry.id, exercises.values.random(random))
            else -> column?.let { changeValue(set.id, it, it.type.random()) } ?: this
        }
    }

    /** What the user types, and what the app makes of it. */
    private fun ValueType.random(): Int? {
        val text = when (random.nextInt(5)) {
            0 -> ""
            1 -> "9999"
            else -> "${random.nextInt(200)}.${random.nextInt(100)}"
        }
        return if (accepts(text)) parse(text) else parse(text.substringBefore('.'))
    }
}
