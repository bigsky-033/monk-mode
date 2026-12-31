package com.bigsky033.monkmode.gymlog.ui

import com.bigsky033.monkmode.gymlog.data.GymLogDatabase
import com.bigsky033.monkmode.gymlog.data.TestClock
import com.bigsky033.monkmode.gymlog.data.WorkoutStore
import com.bigsky033.monkmode.gymlog.data.WriteQueue
import com.bigsky033.monkmode.gymlog.data.inMemoryDatabase
import com.bigsky033.monkmode.gymlog.domain.Exercise
import com.bigsky033.monkmode.gymlog.domain.Workout
import com.bigsky033.monkmode.gymlog.domain.add
import com.bigsky033.monkmode.gymlog.domain.changeValue
import com.bigsky033.monkmode.gymlog.domain.columns
import com.bigsky033.monkmode.gymlog.domain.removeEntry
import java.time.LocalDate
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class AnyOrderTest {
    private val database = inMemoryDatabase()

    @AfterTest
    fun close() = database.close()

    @Test
    fun `a Workout loses nothing, and ends as it is saved`() = inManyOrders(::WorkoutOnSlowPhone)

    /** Always the same ones, so that a failure comes back. */
    private fun <T : Any> inManyOrders(editable: (GymLogDatabase, WriteQueue) -> Editable<T>) =
        runBlocking {
            repeat(100) { seed ->
                runCatching { AnyOrder(Random(seed), database, editable).run() }
                    .onFailure { throw AssertionError("With the seed $seed: ${it.message}", it) }
            }
        }
}

private class WorkoutOnSlowPhone(database: GymLogDatabase, private val writes: WriteQueue) :
    Editable<Workout> {
    private val workouts = WorkoutStore(database, writes, TestClock())
    private val monday = LocalDate.of(2027, 1, 4)
    private val reps = AnyOrder.squat.columns.last()

    override val first = Workout(monday).add(AnyOrder.squat).add(AnyOrder.benchPress)
    override val new = Workout(monday)
    override val refused = listOf("INSERT ON workout", "DELETE ON workout")

    override suspend fun addFirst() {
        workouts.edit(monday) { first }.getOrThrow()
    }

    override suspend fun edit(change: (Workout?) -> Workout?) = workouts.edit(monday, change)

    override suspend fun read() = workouts.observe(monday).first()

    override fun setUnsaved(content: Workout?) = workouts.setUnsaved(content)

    override fun findUnsaved() = writes.unsaved.value.onScreen

    override fun withoutDeletedExercises(content: Workout) =
        workouts.withoutDeletedExercises(content)

    override fun lines(content: Workout) = content.entries.map {
        Line(it.id, it.exerciseId, it.sets.single().values.single().reps)
    }

    override fun type(content: Workout, line: Line, number: Int): Workout {
        val set = content.entries.single { it.id == line.id }.sets.single()
        return content.changeValue(set.id, reps, number)
    }

    override fun add(content: Workout, exercise: Exercise) = content.add(exercise)

    override fun remove(content: Workout, line: Line) = content.removeEntry(line.id)
}
