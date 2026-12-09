package org.fossify.keyboard.inputmethods.chinese.core

import org.fossify.keyboard.inputmethods.chinese.bopomofo.BopomofoEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class UserSelectionsTest {
    private var now = 0L
    private val day = 24L * 60 * 60 * 1000

    @Test
    fun remembersPicksUntilTheyFade() {
        val selections = UserSelections { now }
        selections.learn("ㄐㄧˋ", "既")
        assertEquals(listOf("既"), selections.preferred("ㄐㄧˋ"))
        selections.learn("ㄐㄧˋ", "記")
        selections.learn("ㄐㄧˋ", "記")
        assertEquals(listOf("記", "既"), selections.preferred("ㄐㄧˋ"))
        now += 60 * day
        assertTrue(selections.preferred("ㄐㄧˋ").isEmpty())
    }

    @Test
    fun survivesSaving() {
        val selections = UserSelections { now }
        selections.learn("ni-hao", "妳好")
        assertTrue(selections.isDirty)
        val restored = UserSelections.load(selections.serialize()) { now }
        assertFalse(selections.isDirty)
        assertEquals(listOf("妳好"), restored.preferred("ni-hao"))
    }

    @Test
    fun learnsNothingWhenNotLearning() {
        val selections = UserSelections { now }
        selections.isLearning = false
        selections.learn("ㄐㄧˋ", "既")
        assertTrue(selections.preferred("ㄐㄧˋ").isEmpty())
        assertFalse(selections.isDirty)
    }

    @Test
    fun bopomofoRanksAPickedCandidateFirstNextTime() {
        val selections = UserSelections { now }
        val engine = BopomofoEngine(realLexicon, selections = selections)
        "ㄐㄧˋ".forEach { engine.onKey(it) }
        val first = engine.composingText
        val other = engine.candidates().first { it != first }
        assertTrue(engine.selectCandidate(other))
        engine.commit()

        "ㄐㄧˋ".forEach { engine.onKey(it) }
        assertEquals(other, engine.composingText)
        assertEquals(other, engine.candidates().first())
        assertNotEquals(first, engine.composingText)
    }
}
