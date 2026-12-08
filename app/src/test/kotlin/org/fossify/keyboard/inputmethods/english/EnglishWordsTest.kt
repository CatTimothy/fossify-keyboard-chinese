package org.fossify.keyboard.inputmethods.english

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EnglishWordsTest {
    private val small = EnglishWords(
        listOf("the" to 100L, "then" to 20L, "there" to 30L, "they" to 50L, "to" to 80L, "I" to 90L, "it" to 60L)
    )

    private val real: EnglishWords by lazy {
        File("src/main/assets/${EnglishWords.ASSET_PATH}").inputStream().use { EnglishWords.fromStream(it) }
    }

    @Test
    fun suggestsFrequentCompletions() {
        assertEquals(listOf("the", "they", "there", "then"), small.suggest("th"))
        assertEquals(listOf("the", "they"), small.suggest("th", limit = 2))
        assertTrue(small.suggest("").isEmpty())
        assertTrue(small.suggest("x").isEmpty())
    }

    @Test
    fun keepsTheTypedCase() {
        assertEquals(listOf("The", "They", "There", "Then"), small.suggest("Th"))
        assertEquals(listOf("THE", "THEY", "THERE", "THEN"), small.suggest("TH"))
        assertEquals(listOf("I", "it"), small.suggest("i"))
    }

    @Test
    fun nextLetterProbabilities() {
        val next = small.nextLetterProbabilities("th")
        assertEquals(setOf('e'), next.keys)
        assertEquals(1f, next.getValue('e'), 0.001f)

        val afterThe = small.nextLetterProbabilities("the")
        assertEquals(50f / 100f, afterThe.getValue('y'), 0.001f)
        assertTrue(small.nextLetterProbabilities("q").isEmpty())
    }

    @Test
    fun realWordsAreSearchable() {
        assertEquals("the", real.suggest("th").first())
        val afterQ = real.nextLetterProbabilities("q")
        assertEquals('u', afterQ.maxByOrNull { it.value }?.key)
    }

    @Test
    fun correctsCommonTypos() {
        assertEquals("the", real.corrections("teh").first())
        assertEquals("hello", real.corrections("hrllo").first())
        assertEquals("because", real.corrections("becuase").first())
        assertEquals("The", real.corrections("Teh").first())
        assertTrue(real.contains("hello"))
        assertTrue(!real.contains("hrllo"))
    }

    @Test
    fun learnsWhatFollowsAWord() {
        val history = EnglishUserHistory()
        history.addBigram("good", "morning")
        history.addBigram("good", "morning")
        history.addBigram("Good", "night")
        assertEquals(listOf("morning", "night"), history.predict("good", 5))
        val restored = EnglishUserHistory().apply { learnWord("Kitty") }
        assertTrue(restored.isLearned("kitty"))
    }
}
