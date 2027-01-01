package com.bigsky033.monkmode.gymlog.domain

import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.CharacterCodingException
import java.time.DateTimeException
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.temporal.ChronoUnit
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromStream

/** Why a file cannot be imported. It never says what is in the file. */
enum class BackupProblem {
    /** There is nothing in it. */
    Empty,

    /** It is something else, such as a picture. */
    NotABackup,

    /** It comes from a newer version of the app, and has something that this one would lose. */
    NewerVersion,

    /** It is cut off, or something in it cannot be right. */
    Damaged,

    /** An Exercise Type or a unit that the app does not know. */
    UnknownType,

    /** A Workout or a Routine uses an Exercise that is not in the file. */
    MissingExercise,

    /** Two Exercises have the same name, as their own name or as an Alias. Or two Parts of a Superset have. */
    DuplicateName,

    /** An Exercise, a Part, an Alias, a Tag or a Routine has no name. */
    MissingName,

    /** Two Workouts have the same date. */
    DuplicateDate,

    /** A date or a time that does not exist. */
    WrongDate,

    /** The Values of a Set do not fit to its Exercise. */
    WrongValues,

    /** The Parts of a Superset have different copies of their Shared Weight. */
    DifferentWeights,

    /** A Target has 0 Sets. Without that half, it would have no number at all. */
    NoTargetSets,

    NegativeNumber,

    /** It is larger than any number in the app, or has more decimals. */
    WrongNumber
}

sealed interface DecodedBackup {
    data class Complete(val backup: Backup, val madeAt: OffsetDateTime) : DecodedBackup

    data class Refused(val problem: BackupProblem) : DecodedBackup
}

private class Refusal(val problem: BackupProblem) : Exception()

private fun refuse(problem: BackupProblem): Nothing = throw Refusal(problem)

/** Without the content of the file in its exceptions, so that nothing of it can get into a log of the phone. */
@OptIn(ExperimentalSerializationApi::class)
private val BackupJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    exceptionsWithDebugInfo = false
}

/**
 * Reads what [encodeBackup] has written. The result has everything that is in the file, or says why the file is refused.
 * Nothing is left out or corrected, apart from the link to a Routine that is not in the file.
 *
 * It asks for the file several times with [open], and never has the whole text in memory. When the file cannot be read,
 * it throws what [open] or its stream throws.
 */
@OptIn(ExperimentalSerializationApi::class)
fun decodeBackup(open: () -> InputStream): DecodedBackup = try {
    checkFormat(open)
    open().use(::checkLetters)
    val file = open().use { BackupJson.decodeFromStream<BackupFile>(it) }
    DecodedBackup.Complete(file.toBackup(), time { OffsetDateTime.parse(file.exportedAt) })
} catch (refusal: Refusal) {
    DecodedBackup.Refused(refusal.problem)
} catch (_: IllegalArgumentException) {
    // The text is not complete, a field is missing, or an Exercise cannot exist like this
    DecodedBackup.Refused(BackupProblem.Damaged)
}

/** What stays the same in every version. So this can be read when nothing else can. */
@Serializable
private class FormatInFile(val format: String?, val version: Int?)

@OptIn(ExperimentalSerializationApi::class)
private fun checkFormat(open: () -> InputStream) {
    val file = try {
        open().use { BackupJson.decodeFromStream<FormatInFile>(it) }
    } catch (_: SerializationException) {
        val beginning = open().buffered().use { it.beginning() }
        refuse(
            when {
                beginning.isBlank() -> BackupProblem.Empty
                BACKUP_FORMAT in beginning -> BackupProblem.Damaged
                else -> BackupProblem.NotABackup
            }
        )
    }
    if (file.format != BACKUP_FORMAT) refuse(BackupProblem.NotABackup)
    val version = file.version ?: refuse(BackupProblem.Damaged)
    if (version > BACKUP_VERSION) refuse(BackupProblem.NewerVersion)
    if (version < BACKUP_VERSION) refuse(BackupProblem.Damaged)
}

private fun InputStream.beginning() =
    generateSequence { read().takeIf { it >= 0 } }.take(1_000).joinToString("") { "${it.toChar()}" }

/** The JSON reader puts a question mark in the place of a damaged letter, and does not say so. */
private fun checkLetters(file: InputStream) {
    val reader = InputStreamReader(file, Charsets.UTF_8.newDecoder())
    val letters = CharArray(DEFAULT_BUFFER_SIZE)
    try {
        do {
            val count = reader.read(letters)
        } while (count >= 0)
    } catch (_: CharacterCodingException) {
        refuse(BackupProblem.Damaged)
    }
}

private fun BackupFile.toBackup(): Backup {
    val exercises = exercises.map { it.toExercise() }
    if (exercises.map { it.id }.hasRepeated()) refuse(BackupProblem.Damaged)
    val names = exercises.flatMap { it.names }
    if (names.map(::nameKey).hasRepeated()) refuse(BackupProblem.DuplicateName)

    val byId = exercises.associateBy { it.id }
    val routines = routines.map { it.toRoutine(byId.keys) }
    if (routines.map { it.id }.hasRepeated()) refuse(BackupProblem.Damaged)
    val routineIds = routines.map { it.id }.toSet()
    val workouts = workouts.map { it.toWorkout(byId, routineIds) }
    if (workouts.map { it.workout.date }.hasRepeated()) refuse(BackupProblem.DuplicateDate)
    return Backup(exercises, routines, workouts)
}

private fun List<Any>.hasRepeated() = toSet().size < size

private fun ExerciseInFile.toExercise(): Exercise {
    if (parts.isEmpty() || tags.hasRepeated()) refuse(BackupProblem.Damaged)
    // An only Part needs no name
    val partNames = if (parts.size > 1) parts.map { it.name } else emptyList()
    if (!(partNames + name + aliases + tags).all(::isName)) refuse(BackupProblem.MissingName)
    if (repeatedName(partNames) != null) refuse(BackupProblem.DuplicateName)
    return Exercise(
        id = id,
        name = name,
        parts = parts.map { it.toPart() },
        sharedWeight = sharedWeight,
        aliases = aliases,
        tags = tags.toSet(),
        fixedNote = fixedNote,
        hidden = hidden
    )
}

private fun PartInFile.toPart(): Part {
    val type = ExerciseType.entries.find { it.nameInFile == type }
        ?: refuse(BackupProblem.UnknownType)
    val unit = defaultUnit?.let(::unitNamed)
    if (type.hasWeight != (unit != null)) refuse(BackupProblem.Damaged)
    return Part(type, unit, name)
}

private fun unitNamed(name: String) =
    WeightUnit.entries.find { it.nameInFile == name } ?: refuse(BackupProblem.UnknownType)

private fun RoutineInFile.toRoutine(exerciseIds: Set<String>): Routine {
    if (!isName(name)) refuse(BackupProblem.MissingName)
    return Routine(id, name, entries.map { it.toEntry(exerciseIds) })
}

private fun RoutineEntryInFile.toEntry(exerciseIds: Set<String>): RoutineEntry {
    if (exerciseId !in exerciseIds) refuse(BackupProblem.MissingExercise)
    checkTargetSets(targetSets)
    return RoutineEntry(newId(), exerciseId, targetSets, targetReps, note)
}

/** Null when the Target does not say it. */
private fun checkTargetSets(sets: Int?) {
    if (sets == null) return
    if (sets < 0) refuse(BackupProblem.NegativeNumber)
    if (sets == 0) refuse(BackupProblem.NoTargetSets)
    if (sets > MOST_TARGET_SETS) refuse(BackupProblem.WrongNumber)
}

private fun WorkoutInFile.toWorkout(
    exercises: Map<String, Exercise>,
    routineIds: Set<String>
): SavedWorkout {
    val entries = entries.map {
        val exercise = exercises[it.exerciseId] ?: refuse(BackupProblem.MissingExercise)
        it.toEntry(exercise, routineIds)
    }
    // It would look as if all of them were done
    val hasOpenSets = entries.any { entry -> entry.sets.any { !it.performed } }
    if (finished && hasOpenSets) refuse(BackupProblem.Damaged)

    val date = time { LocalDate.parse(date) }
    // The database sorts dates as texts
    if (date.year !in 0..9999) refuse(BackupProblem.WrongDate)
    val changedAt = time {
        // As exact as the database is
        Instant.parse(changedAt).truncatedTo(ChronoUnit.MILLIS).also { it.toEpochMilli() }
    }
    return SavedWorkout(Workout(date, entries, finished, note), changedAt)
}

private fun <T> time(parse: () -> T): T = try {
    parse()
} catch (_: DateTimeException) {
    refuse(BackupProblem.WrongDate)
} catch (_: ArithmeticException) {
    // Too far away to be stored
    refuse(BackupProblem.WrongDate)
}

private fun EntryInFile.toEntry(exercise: Exercise, routineIds: Set<String>): WorkoutEntry {
    if (sets.isEmpty()) refuse(BackupProblem.Damaged)
    checkTargetSets(targetSets)
    return WorkoutEntry(
        id = newId(),
        exerciseId = exercise.id,
        sets = sets.map { it.toSet(exercise) },
        note = note,
        // The same as when a Routine is deleted. The Workout stays as it was, only without the link.
        routineId = routineId?.takeIf { it in routineIds },
        targetSets = targetSets,
        targetReps = targetReps,
        routineNote = routineNote
    )
}

private fun SetInFile.toSet(exercise: Exercise): WorkoutSet {
    if (values.size != exercise.parts.size) refuse(BackupProblem.WrongValues)
    val values = values.zip(exercise.parts) { values, part -> values.toValues(part) }
    val set = WorkoutSet(newId(), values, performed, warmUp, label, note)
    if (performed && !set.hasRequiredValues(exercise.parts)) refuse(BackupProblem.WrongValues)
    if (exercise.sharedWeight) {
        val weights = values.zip(exercise.parts).filter { (_, part) -> part.type.hasWeight }
            .map { (it) -> it.weight to it.unit }
        if (weights.distinct().size > 1) refuse(BackupProblem.DifferentWeights)
    }
    return set
}

private fun ValuesInFile.toValues(part: Part): PartValues {
    val values = PartValues(
        weight = weight?.hundredths(),
        unit = unit?.let(::unitNamed),
        reps = reps,
        seconds = seconds,
        speed = speed?.hundredths(),
        incline = incline?.hundredths()
    )
    val numbers = ValueType.entries.mapNotNull { values[it] }
    if (numbers.any { it < 0 }) refuse(BackupProblem.NegativeNumber)

    // Any other one would be in the database, but never on a screen
    val unit = values.unit.takeIf { part.type.hasWeight }
    val shown = part.type.values.fold(PartValues(unit = unit)) { shown, type ->
        shown.change(type, values[type])
    }
    if (shown != values) refuse(BackupProblem.WrongValues)
    if (part.type.values.any { (values[it] ?: 0) > it.largest(unit) }) {
        refuse(BackupProblem.WrongNumber)
    }
    // Nobody knows which unit a weight was in. Without a weight, it only matters for the one that comes next.
    if (unit == null && values.weight != null) refuse(BackupProblem.WrongValues)
    return values.copy(unit = unit ?: part.defaultUnit)
}

/** Exactly as it is in the file, or not at all. */
private fun JsonPrimitive.hundredths(): Int {
    // Reading a number with a million digits would take forever
    val number = content.takeIf { it.length <= 20 }?.toBigDecimalOrNull()
        ?: refuse(BackupProblem.WrongNumber)
    if (number.signum() < 0) refuse(BackupProblem.NegativeNumber)
    // First, because one such as 1e999999999 would become very long
    if (number > 100_000.toBigDecimal()) refuse(BackupProblem.WrongNumber)
    return try {
        number.movePointRight(2).intValueExact()
    } catch (_: ArithmeticException) {
        refuse(BackupProblem.WrongNumber)
    }
}

/**
 * The largest number that the app can have. The user can type up to four digits. Only a weight can become larger, when
 * its unit is switched, but switching back leads to no more than this.
 */
internal fun ValueType.largest(unit: WeightUnit?): Int = when (this) {
    ValueType.Weight -> if (unit == WeightUnit.Lb) 22_046_00 else 10_000_00
    ValueType.Reps, ValueType.Seconds -> 9_999
    ValueType.Minutes -> 9_999 * 60 + 54
    ValueType.Speed, ValueType.Incline -> 9_999_99
}
