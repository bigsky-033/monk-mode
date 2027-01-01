package com.bigsky033.monkmode.gymlog.ui

import androidx.room3.executeSQL
import androidx.room3.useWriterConnection
import com.bigsky033.monkmode.gymlog.data.CatalogStore
import com.bigsky033.monkmode.gymlog.data.GymLogData
import com.bigsky033.monkmode.gymlog.data.GymLogDatabase
import com.bigsky033.monkmode.gymlog.data.MergeResult
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.readAsImport
import com.bigsky033.monkmode.gymlog.domain.Backup
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.ExerciseType
import com.bigsky033.monkmode.gymlog.domain.WeightUnit
import com.bigsky033.monkmode.gymlog.domain.changeType
import com.bigsky033.monkmode.gymlog.domain.newExercise
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.launch

/** An entry, and the number that the user has typed there. */
data class Line(val id: String, val exerciseId: String, val number: Int?)

/** What the user can do with a Workout or a Routine in [AnyOrder]. */
interface Editable<T : Any> : OnSlowPhone<T> {
    /** What is there at the beginning. */
    val first: T

    /** What the user begins with after they have deleted it. Null when they cannot delete it on this screen. */
    val new: T?

    /** What the database must not do any more, so that neither a change nor a deletion can be saved. */
    val refused: List<String>

    suspend fun addFirst()
    fun findUnsaved(): T?
    fun findIn(backup: Backup): T?
    fun lines(content: T): List<Line>
    fun type(content: T, line: Line, number: Int): T
    fun add(content: T, exercise: Exercise): T
    fun remove(content: T, line: Line): T
}

/**
 * The user, the database and the screen of a [SlowPhone] go on in an order that [random] chooses. What the user has typed
 * is on screen at every moment, and in every Backup. An import accepts each of them. Whenever nothing is on its way any
 * more, the screen shows what is saved.
 */
class AnyOrder<T : Any>(
    private val random: Random,
    private val database: GymLogDatabase,
    editable: (GymLogDatabase, WriteQueue) -> Editable<T>
) {
    private val writes = WriteQueue()
    private val catalog = CatalogStore(database, writes)
    private val data = GymLogData(database, writes, TestClock())
    private val content = editable(database, writes)
    private val phone = SlowPhone(writes, content)
    private val shown get() = phone.shown

    /** What the user has made of it, however much of that is still on its way. Null after they have deleted it. */
    private var expected: List<Line>? = content.lines(content.first)

    /** What Undo brings back. Null when there is nothing to undo. */
    private var undo: Pair<T, List<Line>?>? = null
    private var following: Job? = null
    private var moving: Job? = null
    private var lastNumber = 0
    private var isLoaded = false
    private var isRefusing = false

    /** Whether an import has replaced the gym log. */
    private var isReplaced = false

    /** Whether [squat] was merged into [legExtension]. */
    private var isMerged = false

    /** Whether [benchPress] was deleted. */
    private var isDeleted = false

    suspend fun run() {
        // In a queue of its own, because the stores of this one belong to the gym log that comes now
        replaceGymLog(WriteQueue())
        content.addFirst()
        onScreen { shown.load() }
        following = onScreen { shown.follow() }
        repeat(3) {
            repeat(25) { step() }
            rest()
            // Every save() and every load() has ended
            val waiting = phone.screen.coroutineContext.job.children.toList()
            assertEquals(listOfNotNull(following), waiting)
            checkSaved()
        }
        repeat(10) { step() }
        if (random.nextBoolean()) endScreen() else import()
    }

    private suspend fun step() {
        when (random.nextInt(28)) {
            in 0..1 -> type()
            2 -> add()
            3 -> remove()
            4 -> undo()
            5 -> onScreen { shown.save() }
            in 6..7 -> move()
            in 8..9 -> onScreen { shown.load() }
            in 10..12 -> if (isRefusing) accept() else refuse()
            13 -> merge()
            14 -> delete()
            15 -> takeWeightAway()
            in 16..17 -> backUp()
            else -> goOn()
        }
        check()
    }

    private fun onScreen(block: suspend CoroutineScope.() -> Unit) =
        phone.screen.launch(start = CoroutineStart.UNDISPATCHED, block = block)

    /** The database or the screen does something. Returns whether there was anything to do. */
    private suspend fun goOn(): Boolean {
        val possible = buildList<suspend () -> Unit> {
            if (phone.turns.isNotEmpty()) add { phone.takeTurn() }
            if (phone.hasNews) add { phone.tellNews() }
            if (phone.work.isNotEmpty()) add { phone.work.removeAt(nextWork()).run() }
        }
        possible.randomOrNull(random)?.invoke()
        return possible.isNotEmpty()
    }

    /** Most often the newest work, so that an older one can stall for long. */
    private fun nextWork() = phone.work.size.let {
        if (random.nextInt(4) == 0) random.nextInt(it) else it - 1
    }

    /** Goes on until nothing is on its way any more. */
    private suspend fun rest() {
        repeat(1000) {
            if (!goOn()) return
            check()
        }
        error("It never ends")
    }

    private fun check() {
        val now = shown.now
        if (now != null) isLoaded = true
        if (!isLoaded) return
        // The screen may hear of the deletion later
        val lines = now?.let(content::lines)
            ?.filterNot { isDeleted && it.exerciseId == benchPress.id }
        assertEquals(expected?.map { it.id to it.number }, lines?.map { it.id to it.number })
        checkUnsaved()
    }

    /** Whatever is not saved yet counts as unsaved. Only what the user has deleted does not. */
    private fun checkUnsaved() {
        if (isReplaced || expected == null || content.findUnsaved() != null) return
        val saved = phone.inDatabase?.let(content::lines)
        assertEquals(expected?.map { it.id to it.number }, saved?.map { it.id to it.number })
    }

    /** Only when nothing is on its way any more. */
    private suspend fun checkSaved() {
        assertTrue(isLoaded)
        if (writes.failure.value == null) {
            checkShown()
            // Nothing is left to do for another save()
            onScreen { shown.save() }
            assertTrue(phone.turns.isEmpty())
        }
        if (!saveAgain()) {
            assertTrue(isRefusing)
            assertNotNull(writes.failure.value)
            val unsaved = content.findUnsaved()
            if (isMerged) {
                // It has the other Exercise already, and the screen only after it is saved
                assertEquals(expected, unsaved?.let(content::lines))
            } else {
                assertEquals(shown.now, unsaved)
            }
            accept()
            assertTrue(saveAgain())
        }
        checkShown()
        writes.failure.value?.let(writes::clear)
    }

    private suspend fun checkShown() {
        assertEquals(expected, shown.now?.let(content::lines))
        assertEquals(content.read(), shown.now)
        assertNull(content.findUnsaved())
    }

    private suspend fun saveAgain(): Boolean {
        var isSaved = false
        onScreen { isSaved = shown.save() }
        rest()
        return isSaved
    }

    /**
     * To another date, and back at once to type something. The Workout is saved first, but nobody waits for that any more
     * when the user moves again. What the screen has asked for before can still have its answer later.
     */
    private fun move() {
        moving?.cancel()
        moving = onScreen {
            if (!shown.save()) return@onScreen
            val next = phone.OnScreen().apply { load() }
            // On the other date, nothing could have changed meanwhile
            if (!shown.save() || next.now != shown.now) return@onScreen
            following?.cancel()
            phone.shown = next
            undo = null
            following = onScreen { next.follow() }
            type()
        }
    }

    private fun type() {
        val line = shown.now?.let(content::lines)?.randomOrNull(random) ?: return add()
        val number = ++lastNumber
        shown.change { content.type(it, line, number) }
        expected = expected?.map { if (it.id == line.id) it.copy(number = number) else it }
        undo = null
    }

    private fun add() {
        if (!isLoaded) return
        val before = shown.now ?: content.new ?: return
        // The merged and the deleted one can be in the list for a moment
        shown.replace(content.add(before, exercises.random(random)))
        val added = shown.now?.let(content::lines).orEmpty() - content.lines(before).toSet()
        expected = expected.orEmpty() + added
        if (isMerged) giveMergedToOther()
        if (isDeleted) leaveOutDeleted()
        undo = null
    }

    private fun remove() {
        val before = shown.now ?: return
        val linesBefore = expected
        val line = content.lines(before).randomOrNull(random)
        if (content.new != null && random.nextInt(4) == 0) {
            shown.replace(null)
            expected = null
        } else if (line != null) {
            shown.change { content.remove(it, line) }
            expected = expected?.filter { it.id != line.id }
        }
        undo = before to linesBefore
    }

    private fun undo() {
        val (before, linesBefore) = undo ?: return
        undo = null
        shown.replace(before)
        expected = linesBefore
        if (isMerged) giveMergedToOther()
        if (isDeleted) leaveOutDeleted()
    }

    private suspend fun refuse() {
        content.refused.forEachIndexed { number, write ->
            execute(
                "CREATE TRIGGER refuse$number BEFORE $write " +
                    "BEGIN SELECT RAISE(ABORT, 'Refused by the test'); END"
            )
        }
        isRefusing = true
    }

    private suspend fun accept() {
        content.refused.indices.forEach { execute("DROP TRIGGER IF EXISTS refuse$it") }
        isRefusing = false
    }

    private suspend fun execute(sql: String) = database.useWriterConnection { it.executeSQL(sql) }

    /** It is refused as long as a change with [squat] is not saved. */
    private fun merge() {
        if (isMerged) return
        phone.ask({ catalog.merge(from = squat.id, into = legExtension.id) }) { result ->
            if (result.getOrNull() == MergeResult.Merged) {
                isMerged = true
                giveMergedToOther()
            }
        }
    }

    /** The list still has [hipThrust] with its weight then. It is refused as long as a Workout uses it. */
    private fun takeWeightAway() {
        var earlier: Throwable? = null
        phone.ask({
            catalog.edit(hipThrust.id) {
                earlier = writes.failure.value
                it.changeType(ExerciseType.Reps, WeightUnit.Kg)
            }
        }) { result ->
            // Then nothing is lost that the user has typed
            if (earlier == null) result.exceptionOrNull()?.let(writes::clear)
        }
    }

    private fun backUp() = phone.ask({ data.readAsImport() }) { backup ->
        // What the user has deleted can still be there until that is saved
        val lines = expected
        if (!isReplaced && lines != null) {
            val inFile = content.findIn(backup)?.let(content::lines).orEmpty()
            // A Backup has no IDs of entries
            assertEquals(
                lines.map { it.exerciseId to it.number },
                inFile.map { it.exerciseId to it.number }
            )
        }
    }

    private fun giveMergedToOther() {
        expected = expected?.map {
            if (it.exerciseId == squat.id) it.copy(exerciseId = legExtension.id) else it
        }
    }

    /** It is refused when there is something else to delete by then. */
    private suspend fun delete() {
        if (isDeleted) return
        val use = catalog.observeUse(benchPress.id).first()
        phone.ask({ catalog.delete(benchPress.id, confirmed = use) }) { result ->
            if (result.getOrNull() == true) {
                isDeleted = true
                leaveOutDeleted()
            }
        }
    }

    private fun leaveOutDeleted() {
        expected = expected?.filter { it.exerciseId != benchPress.id }
    }

    /** The last changes come right before the end of the screen, and right after it. */
    private suspend fun endScreen() {
        accept()
        if (random.nextBoolean()) type()
        phone.screen.cancel()
        type()
        rest()
        assertEquals(expected, content.read()?.let(content::lines))
    }

    /** The user goes on for a moment, but nothing of that comes into the new gym log. */
    private suspend fun import() {
        phone.ask({ replaceGymLog(writes) }) { isReplaced = true }
        repeat(10) { step() }
        rest()
        assertNull(content.read())
    }

    /** By one that has only the [exercises]. */
    private suspend fun replaceGymLog(writes: WriteQueue) {
        val new = Backup(exercises, routines = emptyList(), workouts = emptyList())
        // Otherwise it would be refused, too
        GymLogData(database, writes, TestClock()).replaceAll(new) { _, _ -> accept() }
    }

    companion object {
        val squat = newExercise("백 스쿼트", ExerciseType.WeightAndReps, WeightUnit.Kg)
        val benchPress = newExercise("벤치프레스", ExerciseType.WeightAndReps, WeightUnit.Kg)
        private val legExtension =
            newExercise("레그 익스텐션", ExerciseType.WeightAndReps, WeightUnit.Kg)
        private val hipThrust =
            newExercise("힙 쓰러스트", ExerciseType.WeightAndReps, WeightUnit.Kg)
        private val exercises = listOf(squat, benchPress, legExtension, hipThrust)
    }
}
