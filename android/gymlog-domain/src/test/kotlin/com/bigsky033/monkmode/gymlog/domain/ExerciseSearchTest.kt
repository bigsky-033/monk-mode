package com.bigsky033.monkmode.gymlog.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ExerciseSearchTest {
    @Test
    fun `finds a name typed with other spaces or in another case`() {
        val catalog = catalogOf("레그프레스", "Leg Press")

        assertEquals(listOf("레그프레스"), catalog.search("레그 프레스").names)
        assertEquals(listOf("Leg Press"), catalog.search("legpress").names)
    }

    @Test
    fun `finds a part of a name`() {
        val catalog = catalogOf("Leg Press", "Leg Curl", "Bench Press")

        assertEquals(listOf("Bench Press", "Leg Press"), catalog.search("press").names)
    }

    @Test
    fun `finds everything without a text`() {
        val catalog = catalogOf("Leg Press", "Plank")

        assertEquals(listOf("Leg Press", "Plank"), catalog.search(" ").names)
    }

    @Test
    fun `sorts alphabetically, without looking at spaces and case, and English before Korean`() {
        val catalog = catalogOf("풀업", "plank", "Leg Press", "레그 프레스", "legcurl", "Pull-up", "레그컬")

        assertEquals(
            listOf("legcurl", "Leg Press", "plank", "Pull-up", "레그컬", "레그 프레스", "풀업"),
            catalog.search("").names
        )
    }

    @Test
    fun `recently used Exercises come first, and the others follow alphabetically`() {
        val catalog = catalogOf("Bench Press", "Plank", "Leg Press", "Leg Curl", "Shoulder Press")
        val recentIds = listOf("Shoulder Press", "Plank", "Leg Press")
            .map { name -> catalog.single { it.name == name }.id }

        assertEquals(
            listOf("Shoulder Press", "Plank", "Leg Press", "Bench Press", "Leg Curl"),
            catalog.search("", recentIds).names
        )
        assertEquals(
            listOf("Shoulder Press", "Leg Press", "Bench Press"),
            catalog.search("press", recentIds).names
        )
    }

    @Test
    fun `an Exercise with exactly the typed name comes first, also before recently used ones`() {
        val catalog = catalogOf("Hack Squat", "Squat", "Air Squat")
        val recentIds = listOf(catalog.first().id)

        assertEquals(listOf("Squat", "Air Squat", "Hack Squat"), catalog.search("squat").names)
        assertEquals(
            listOf("Squat", "Hack Squat", "Air Squat"),
            catalog.search("squat", recentIds).names
        )
    }

    @Test
    fun `finds a name while its next syllable is half typed`() {
        val catalog = catalogOf("레그프레스", "레터럴 레이즈", "스쿼트")

        listOf("렉", "레ㄱ", "레그ㅍ", "레급", "레긒").forEach {
            assertEquals(listOf("레그프레스"), catalog.search(it).names, it)
        }
    }

    @Test
    fun `lists the exact name, then names with the text, then half typed ones`() {
        val catalog = catalogOf(
            "로워 백 익스텐션",
            "바벨 로우",
            "덤벨 로우",
            "로우",
            "로우 풀리",
            "레그프레스",
            "파워 렉 풀",
            "풀업"
        )

        assertEquals(
            listOf("로우", "덤벨 로우", "로우 풀리", "바벨 로우", "로워 백 익스텐션"),
            catalog.search("로우").names
        )
        assertEquals(listOf("파워 렉 풀", "레그프레스"), catalog.search("렉").names)
    }

    @Test
    fun `lists recently used names with the text first, and later recently used half typed ones`() {
        val catalog = catalogOf(
            "로워 백 익스텐션",
            "로워 트위스트",
            "로우",
            "덤벨 로우",
            "로우 풀리",
            "바벨 로우"
        )
        val recentIds = listOf("로워 트위스트", "바벨 로우", "로우 풀리")
            .map { name -> catalog.single { it.name == name }.id }

        assertEquals(
            listOf("로우", "바벨 로우", "로우 풀리", "덤벨 로우", "로워 트위스트", "로워 백 익스텐션"),
            catalog.search("로우", recentIds).names
        )
    }

    @Test
    fun `a half typed name is still a different name`() {
        val catalog = catalogOf("레그")

        assertEquals("렉", catalog.search("렉").newName)
        assertEquals("레ㄱ", catalog.search("레ㄱ").newName)
        assertNull(catalog.search("레그").newName)
        assertEquals("레그", catalogOf("렉").search("레그").newName)
    }

    @Test
    fun `finds an Exercise by an Alias, and lists it once`() {
        val catalog = listOf(exercise("바벨 RDL", "바벨 루마니안 데드", "RDL"), exercise("데드리프트"))

        listOf("바벨 루마니안 데드", "루마니안데드", "바벨", "rdl", "루마닝").forEach {
            assertEquals(listOf("바벨 RDL"), catalog.search(it).names, it)
        }
    }

    @Test
    fun `an old name finds nothing, unless it was added as an Alias`() {
        val renamed = exercise("바벨 루마니안 데드").rename("바벨 RDL")

        assertEquals(emptyList(), listOf(renamed).search("루마니안").names)
        assertEquals("바벨 루마니안 데드", listOf(renamed).search("바벨 루마니안 데드").newName)

        val withAlias = renamed.addAlias("바벨 루마니안 데드")
        assertEquals(listOf("바벨 RDL"), listOf(withAlias).search("루마니안").names)
        assertNull(listOf(withAlias).search("바벨루마니안데드").newName)
    }

    @Test
    fun `an Alias counts as much as a name for the order`() {
        val exact = exercise("Zercher", "squat")
        val inAlias = exercise("Air", "air squat")
        val inName = exercise("Hack squat")
        val alsoInAlias = exercise("Bench", "squatting")
        val catalog = listOf(alsoInAlias, inName, exact, inAlias)

        assertEquals(
            listOf("Zercher", "Air", "Bench", "Hack squat"),
            catalog.search("squat").names
        )
        assertEquals(
            listOf("Zercher", "Hack squat", "Air", "Bench"),
            catalog.search("squat", listOf(inName.id, exact.id)).names
        )
    }

    @Test
    fun `a half typed Alias comes below a name with the text`() {
        val catalog = listOf(exercise("가나다", "레그프레스"), exercise("파워 렉 풀"))

        assertEquals(listOf("파워 렉 풀", "가나다"), catalog.search("렉").names)
    }

    @Test
    fun `a hidden Exercise is not found, but its name can be typed for a new one`() {
        val (press, curl) = catalogOf("Leg Press", "Leg Curl")
        val catalog = listOf(press.copy(hidden = true), curl)

        assertEquals(listOf("Leg Curl"), catalog.search("").names)
        assertEquals(listOf("Leg Curl"), catalog.search("leg").names)
        assertEquals("Leg Press", catalog.search("Leg Press").newName)
    }

    @Test
    fun `offers the typed name when no Exercise has exactly this name`() {
        val catalog = catalogOf("Leg Press Machine")

        assertEquals("Leg Press", catalog.search(" Leg Press ").newName)
    }

    @Test
    fun `offers no new name when an Exercise has it, also in another spelling`() {
        assertNull(catalogOf("레그프레스").search("레그 프레스").newName)
    }

    @Test
    fun `offers no new name without a text`() {
        assertNull(catalogOf().search("").newName)
        assertNull(catalogOf().search("  ").newName)
    }

    private fun catalogOf(vararg names: String) = names.map {
        newExercise(it, ExerciseType.Reps, WeightUnit.Kg)
    }

    private val ExerciseSearch.names get() = found.map { it.name }

    private fun exercise(name: String, vararg aliases: String) =
        newExercise(name, ExerciseType.WeightAndReps, WeightUnit.Kg)
            .copy(aliases = aliases.toList())
}
