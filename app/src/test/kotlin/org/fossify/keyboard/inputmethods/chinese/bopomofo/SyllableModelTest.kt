package org.fossify.keyboard.inputmethods.chinese.bopomofo

import org.fossify.keyboard.inputmethods.chinese.ChineseInputMethods
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SyllableModelTest {
    private val small = SyllableModel(mapOf("ㄏㄠˇ" to 3.0, "ㄏㄠˋ" to 1.0, "ㄏㄨㄚ" to 4.0, "ㄨ" to 2.0, "ㄨㄛˇ" to 6.0))

    private val real: SyllableModel by lazy {
        File("src/main/assets/${ChineseInputMethods.BOPOMOFO_SYLLABLES_PATH}").inputStream()
            .use { SyllableModel.fromStream(it) }
    }

    @Test
    fun predictsTheNextSymbolOfTheSyllable() {
        val afterH = small.nextSymbolProbabilities("ㄏ")
        assertEquals(setOf('ㄠ', 'ㄨ'), afterH.keys)
        assertEquals(0.5f, afterH.getValue('ㄠ'), 0.001f)

        val afterHao = small.nextSymbolProbabilities("ㄏㄠ")
        assertEquals(0.75f, afterHao.getValue('ˇ'), 0.001f)
        assertEquals(0.25f, afterHao.getValue('ˋ'), 0.001f)
    }

    @Test
    fun aCompleteSyllableMayBeFollowedByTheNextOne() {
        val afterU = small.nextSymbolProbabilities("ㄨ")
        assertTrue(afterU.getValue('ㄛ') > afterU.getValue('ㄏ'))
        assertTrue('ㄏ' in afterU)
        assertEquals(1f, afterU.values.sum(), 0.001f)
    }

    @Test
    fun startsWithInitialsByFrequency() {
        val start = small.nextSymbolProbabilities("")
        assertEquals(setOf('ㄏ', 'ㄨ'), start.keys)
        assertEquals(0.5f, start.getValue('ㄏ'), 0.001f)
    }

    @Test
    fun realSyllables() {
        assertTrue(real.nextSymbolProbabilities("ㄋㄧ").keys.containsAll(listOf('ˇ', 'ㄢ')))
        val afterB = real.nextSymbolProbabilities("ㄅ")
        assertTrue(afterB.getValue('ㄚ') > 100 * (afterB['ㄩ'] ?: 0f))
    }
}
