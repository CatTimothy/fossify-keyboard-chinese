package org.fossify.keyboard.inputmethods.chinese.phonetic

import org.fossify.keyboard.inputmethods.chinese.core.Lexicon
import org.fossify.keyboard.inputmethods.chinese.core.UserSelections
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PhoneticEngineTest {
    private fun engine(region: String, method: String, selections: UserSelections? = null): PhoneticEngine {
        val dir = "src/main/assets/language/chinese/$region/$method"
        val syllables = File("$dir/syllables.txt").inputStream().use { PhoneticSyllables.fromStream(it) }
        val lexicon = Lexicon(File("$dir/lexicon.txt").readBytes())
        return PhoneticEngine(PhoneticLanguageModel(lexicon, syllables), syllables, selections)
    }

    private val pinyin by lazy { engine("zh-Hans", "pinyin") }
    private val taiwanPinyin by lazy { engine("zh-Hant-TW", "pinyin") }
    private val jyutping by lazy { engine("zh-Hant-HK", "jyutping") }

    private fun PhoneticEngine.type(keys: String): PhoneticEngine {
        reset()
        keys.forEach { onKey(it) }
        return this
    }

    @Test
    fun convertsPinyin() {
        assertEquals("你好", pinyin.type("nihao").composingText)
        assertEquals("中国", pinyin.type("zhongguo").composingText)
        assertEquals("中國", taiwanPinyin.type("zhongguo").composingText)
    }

    @Test
    fun convertsJyutping() {
        assertEquals("你好", jyutping.type("neihou").composingText)
    }

    @Test
    fun splitsSyllables() {
        assertEquals("xian", pinyin.type("xian").composingReadings)
        assertEquals("xi an", pinyin.type("xi'an").composingReadings)
        assertEquals("zhong guo", pinyin.type("zhongguo").composingReadings)
    }

    @Test
    fun convertsAbbreviations() {
        assertTrue(pinyin.type("nh").candidates().contains("你好"))
    }

    @Test
    fun picksThePhraseAtTheStart() {
        val engine = pinyin.type("nihaoma")
        assertFalse(engine.selectCandidate("你好"))
        assertTrue(engine.composingText.startsWith("你好"))
        assertEquals("ma", engine.composingReadings)
        assertTrue(engine.selectCandidate(engine.candidates().first()))
    }

    @Test
    fun backspaceUndoesAPick() {
        val engine = pinyin.type("nihaoma")
        engine.selectCandidate("你好")
        repeat(2) { engine.onBackspace() }
        assertEquals("你好", engine.composingText)
        engine.onBackspace()
        assertEquals("ni hao", engine.composingReadings)
        engine.onBackspace()
        assertEquals("ni ha", engine.composingReadings)
    }

    @Test
    fun ignoresOtherKeys() {
        assertFalse(pinyin.type("").isInputKey('1'))
        assertFalse(pinyin.isInputKey('\''))
    }

    @Test
    fun remembersPickedPhrases() {
        val engine = engine("zh-Hans", "pinyin", UserSelections())
        val first = engine.type("shi").composingText
        val other = engine.candidates().first { it != first }
        assertTrue(engine.selectCandidate(other))
        engine.commit()
        assertEquals(other, engine.type("shi").composingText)
    }
}
