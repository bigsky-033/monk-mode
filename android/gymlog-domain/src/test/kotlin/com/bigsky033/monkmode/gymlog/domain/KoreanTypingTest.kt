package com.bigsky033.monkmode.gymlog.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KoreanTypingTest {
    @Test
    fun `finds a name after each key on the keyboard with a key for each letter`() {
        mapOf(
            "레그프레스" to "ㄹ 레 렉 레그 레긒 레그프 레그플 레그프레 레그프렛 레그프레스",
            "스쿼트" to "ㅅ 스 슼 스쿠 스쿼 스퀕 스쿼트",
            "힙쓰러스트" to "ㅎ 히 힙 힙ㅆ 힙쓰 힙쓸 힙쓰러 힙쓰럿 힙쓰러스 힙쓰러슽 힙쓰러스트",
            "팔굽혀펴기" to "ㅍ 파 팔 팕 팔구 팔굽 팔굽ㅎ 팔굽혀 팔굽혚 팔굽혀펴 팔굽혀펵 팔굽혀펴기",
            "앉았다" to "ㅇ 아 안 앉 앉ㅇ 앉아 앉았 앉았ㄷ 앉았다",
            "외발뛰기" to "ㅇ 오 외 욉 외바 외발 외발ㄸ 외발뚜 외발뛰 외발뛱 외발뛰기",
            "의자" to "ㅇ 으 의 읮 의자"
        ).forEach { (name, steps) -> assertFoundAtEach(steps, name) }
    }

    @Test
    fun `finds a name after each tap on the keypad`() {
        mapOf(
            "레그프레스" to "ㄴ ㄹ ㄹㆍ 러 레 렉 레그 레급 레긒 레그프 레그픈 레그플 레그프ㄹㆍ 레그프러 레그프레 레그프렛 레그프레스",
            "스쿼트" to "ㅅ 스 슥 슼 스크 스쿠 스큐 스쿼 스퀃 스퀕 스쿼트",
            "앉았다" to "ㅇ 이 아 안 앉 앉ㅇ 앉이 앉아 앉앗 앉앟 앉았 앉았ㄷ 앉았디 앉았다",
            "의자" to "ㅇ 으 의 읮 의지 의자",
            "벤치" to "ㅂ ㅂㆍ 버 베 벤 벥 벤ㅊ 벤치",
            "교차" to "ㄱ ㄱㆍ ㄱ： ㄱᆢ 교 굦 굧 교치 교차",
            "뛰기" to "ㄷ ㅌ ㄸ 뜨 뚜 뛰 뛱 뛰기"
        ).forEach { (name, steps) -> assertFoundAtEach(steps, name) }
    }

    @Test
    fun `finds each consonant from the ones before it on the same key of the keypad`() {
        assertFoundOnlyOnTheWay("ㄱ ㅋ ㄲ", "ㄴ ㄹ", "ㄷ ㅌ ㄸ", "ㅂ ㅍ ㅃ", "ㅅ ㅎ ㅆ", "ㅈ ㅊ ㅉ", "ㅇ ㅁ")
    }

    @Test
    fun `finds each vowel from the ones that the keypad makes on the way to it`() {
        assertFoundOnlyOnTheWay(
            "ㅇ 이 아 애",
            "ㅇ 이 아 야 얘",
            "ㅇ ㅇㆍ 어 에",
            "ㅇ ㅇㆍ ㅇ： 여 예",
            "ㅇ ㅇㆍ 오 외 와 왜",
            "ㅇ ㅇㆍ ㅇ： 요",
            "ㅇ 으 우 유 워 웨",
            "ㅇ 으 우 위",
            "ㅇ 으 의"
        )
    }

    @Test
    fun `each last consonant can be the first one of the next syllable`() {
        (
            "각-가가 갂-가까 갃-각사 간-가나 갅-간자 갆-간하 갇-가다 갈-가라 갉-갈가 갊-갈마 갋-갈바 갌-갈사 갍-갈타 갎-갈파 " +
                "갏-갈하 감-가마 갑-가바 값-갑사 갓-가사 갔-가싸 강-가아 갖-가자 갗-가차 갘-가카 같-가타 갚-가파 갛-가하"
            ).split(' ').map { it.split('-') }.forEach { (text, name) ->
            assertTrue(isFound(text, name), "$text in $name")
            assertFalse(isFound(text, "가"), "$text in 가")
        }
    }

    @Test
    fun `only the last syllable can be half typed`() {
        assertFalse(isFound("렉프", "레그프레스"))
        assertFalse(isFound("레그브레", "레그프레스"))
        assertFalse(isFound("각가", "가까"))
    }

    @Test
    fun `a half typed syllable is the start of a syllable`() {
        assertTrue(isFound("ㅍ", "레그프레스"))
        assertFalse(isFound("ㄱ", "렉"))
        assertFalse(isFound("ㅂ", "업"))
    }

    @Test
    fun `finds nothing with another letter`() {
        listOf("렘", "레고", "레그ㅎ", "레극", "프렌").forEach {
            assertFalse(isFound(it, "레그프레스"), it)
        }
    }

    private fun assertFoundAtEach(steps: String, name: String) = steps.split(' ').forEach {
        assertTrue(isFound(it, name), "$it in $name")
    }

    /** Each of [ways] is typed from left to right. So a text finds itself and what is right of it, and nothing else. */
    private fun assertFoundOnlyOnTheWay(vararg ways: String) {
        val steps = ways.map { it.split(' ') }
        val all = steps.flatten().distinct()
        all.forEach { text ->
            val expected = steps.flatMap { way -> way.dropWhile { it != text } }.distinct()
            assertEquals(expected.toSet(), all.filter { isFound(text, it) }.toSet(), text)
        }
    }

    private fun isFound(text: String, name: String) =
        nameKey(name).containsTyped(typingSteps(nameKey(text)))
}
