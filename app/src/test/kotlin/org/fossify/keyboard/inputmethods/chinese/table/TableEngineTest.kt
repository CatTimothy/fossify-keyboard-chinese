package org.fossify.keyboard.inputmethods.chinese.table

import org.fossify.keyboard.inputmethods.chinese.core.Lexicon
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class TableEngineTest {
    private fun table(region: String, method: String) =
        Lexicon(File("src/main/assets/language/chinese/$region/$method/lexicon.txt").readBytes())

    private val cangjie by lazy {
        TableEngine(table("zh-Hant-TW", "cangjie"), TableEngine.CANGJIE_KEYS, TableEngine.CANGJIE_MAX_CODE_LENGTH)
    }
    private val stroke by lazy {
        TableEngine(
            table("zh-Hans", "stroke"),
            TableEngine.STROKE_KEYS,
            TableEngine.STROKE_MAX_CODE_LENGTH,
            TableEngine.STROKE_WILDCARD,
        )
    }

    private fun TableEngine.type(keys: String): TableEngine {
        reset()
        keys.forEach { onKey(it) }
        return this
    }

    @Test
    fun looksUpCangjie() {
        val engine = cangjie.type("onf")
        assertEquals("你", engine.composingText)
        assertEquals("人弓火", engine.composingReadings)
        assertEquals("你", engine.commit())
        assertFalse(engine.isComposing)
    }

    @Test
    fun looksUpCangjiePhrases() {
        // Phrase codes as Rime's encoder makes them, including stems with tail anchors (過 ybb'r).
        assertEquals("中國", cangjie.type("lwim").commit())
        assertEquals("我們", cangjie.type("hioan").commit())
        assertTrue(cangjie.type("ybhs").candidates().contains("過戶"))
        assertEquals("我", cangjie.type("hqi").composingText)
    }

    @Test
    fun limitsCangjieToFiveKeys() {
        assertFalse(cangjie.type("abcde").onKey('a'))
    }

    @Test
    fun suggestsLongerCodes() {
        assertTrue(cangjie.type("on").candidates().contains("你"))
    }

    @Test
    fun looksUpStrokes() {
        assertEquals("们", stroke.type("psnsz").candidates().first())
    }

    @Test
    fun matchesTheWildcard() {
        assertTrue(stroke.type("ps*sz").candidates().contains("们"))
    }

    @Test
    fun picksACandidate() {
        val engine = cangjie.type("a")
        assertTrue(engine.selectCandidate("曰"))
        assertEquals("曰", engine.commit())
    }

    @Test
    fun spaceCommitsOnlyWithCandidates() {
        assertFalse(cangjie.type("onf").onSpace())
    }
}
