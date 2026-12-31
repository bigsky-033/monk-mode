package com.bigsky033.monkmode.gymlog.domain

import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class EncodeBackupTest {
    private val time = OffsetDateTime.parse("2030-05-14T19:32:00+09:00")

    @Test
    fun `numbers are as the user typed them`() {
        val numbers = listOf("62.5", "9", "0", "0.05", "10", "100", "1000", "9999.99")

        val weights = numbers.map {
            encode(PartValues(weight = parseHundredths(it), unit = WeightUnit.Kg))
        }

        assertEquals(numbers, weights.map { it.getValue("weight").jsonPrimitive.content })
        assertEquals(emptyList(), weights.filter { it.getValue("weight").jsonPrimitive.isString })
    }

    @Test
    fun `numbers and times are the same in every language of the phone`() {
        val phone = Locale.getDefault()
        try {
            listOf("ar-EG-u-nu-arab", "de", "fa-u-nu-arabext", "ko").forEach {
                Locale.setDefault(Locale.forLanguageTag(it))

                assertEquals("62.5", encode(PartValues(weight = 6250)).text("weight"), it)
                assertEquals(
                    "2030-05-14T19:32:00+09:00",
                    encode(emptyList()).text("exportedAt"),
                    it
                )
                assertEquals(
                    "gym-log-20300514-193200.json",
                    backupFileName(LocalDateTime.of(2030, 5, 14, 19, 32)),
                    it
                )
            }
        } finally {
            Locale.setDefault(phone)
        }
    }

    @Test
    fun `every type and every unit has its own name in the file`() {
        val names = mapOf(
            ExerciseType.WeightAndReps to "weight_reps",
            ExerciseType.Reps to "reps",
            ExerciseType.WeightAndTime to "weight_time",
            ExerciseType.Time to "time",
            ExerciseType.Cardio to "cardio",
            ExerciseType.Done to "done"
        )
        assertEquals(names, ExerciseType.entries.associateWith { it.nameInFile })
        val units = mapOf(WeightUnit.Kg to "kg", WeightUnit.Lb to "lb")
        assertEquals(units, WeightUnit.entries.associateWith { it.nameInFile })
    }

    @Test
    fun `an empty value is left out, but the unit of an empty weight stays`() {
        assertEquals(setOf("unit"), encode(PartValues(unit = WeightUnit.Lb)).keys)
        assertEquals(emptySet(), encode(PartValues()).keys)
    }

    @Test
    fun `the Original Weight is not in the file`() {
        val values = encode(PartValues(900, WeightUnit.Kg, reps = 12, originalWeight = 2000))

        assertEquals(setOf("weight", "unit", "reps"), values.keys)
    }

    @Test
    fun `every text comes back as it was typed`() {
        val text = "벨트 없이 💪🏽 \"천천히\" \\ 'x'\n둘째 줄\r\n\t<b>&amp;</b> \u0000 \u2028 e\u0301"
        val set = WorkoutSet("s", listOf(PartValues()), label = text, note = text)
        val entry = WorkoutEntry("e", "x", listOf(set), note = text)
        val exercise = Exercise(
            id = "x",
            name = text,
            parts = listOf(partOf(ExerciseType.Done, WeightUnit.Kg)),
            aliases = listOf("다른 $text"),
            tags = setOf(text),
            fixedNote = text
        )

        val file = encode(listOf(exercise), Workout(date, listOf(entry), note = text))

        val inExercise = file.list("exercises").single()
        val inWorkout = file.list("workouts").single()
        val inEntry = inWorkout.list("entries").single()
        val inSet = inEntry.list("sets").single()
        assertEquals(text, inExercise.text("name"))
        assertEquals("다른 $text", inExercise.list("aliases").single().jsonPrimitive.content)
        assertEquals(text, inExercise.list("tags").single().jsonPrimitive.content)
        assertEquals(text, inExercise.text("fixedNote"))
        assertEquals(text, inWorkout.text("note"))
        assertEquals(text, inEntry.text("note"))
        assertEquals(text, inSet.text("label"))
        assertEquals(text, inSet.text("note"))
    }

    @Test
    fun `written piece by piece, the file is the same`() {
        val decoded = decodeBackup { sample.byteInputStream() } as DecodedBackup.Complete
        val file = ByteArrayOutputStream()

        encodeBackup(decoded.backup, decoded.madeAt, file)

        assertEquals(sample, file.toByteArray().decodeToString())
    }

    @Test
    fun `an empty gym log has empty lists`() {
        val file = encode(emptyList())

        assertEquals(
            listOf("exercises", "routines", "workouts"),
            file.jsonObject.filterValues { it is List<*> && it.isEmpty() }.keys.toList()
        )
    }

    private val date = LocalDate.of(2030, 5, 14)

    private fun encode(exercises: List<Exercise>, vararg workouts: Workout): JsonElement {
        val changedAt = Instant.parse("2030-05-14T10:31:40.250Z")
        val backup = Backup(exercises, emptyList(), workouts.map { SavedWorkout(it, changedAt) })
        return Json.parseToJsonElement(encodeBackup(backup, time))
    }

    /** What the file has for the only Part of a Set with these [values]. */
    private fun encode(values: PartValues): JsonObject {
        val entry = WorkoutEntry("e", "x", listOf(WorkoutSet("s", listOf(values))))
        return encode(emptyList(), Workout(date, listOf(entry))).list("workouts").single()
            .list("entries").single().list("sets").single().list("values").single().jsonObject
    }

    private fun JsonElement.list(name: String) = jsonObject.getValue(name).jsonArray

    private fun JsonElement.text(name: String) = jsonObject.getValue(name).jsonPrimitive.content
}
