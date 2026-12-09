package org.fossify.keyboard.inputmethods.chinese.bopomofo

import org.fossify.keyboard.inputmethods.chinese.core.ChineseEngine
import org.fossify.keyboard.inputmethods.chinese.core.LanguageModel
import org.fossify.keyboard.inputmethods.chinese.core.ReadingGrid
import org.fossify.keyboard.inputmethods.chinese.core.UserSelectionLanguageModel
import org.fossify.keyboard.inputmethods.chinese.core.UserSelections

/**
 * Converts typed Bopomofo into Chinese text.
 *
 * Symbols are collected into a [BopomofoSyllable]. A tone key (or [onSpace] for the first tone)
 * completes the syllable and adds its reading to a [ReadingGrid], which is then walked to find the
 * most likely phrases. The cursor always stays at the end of the composition. Picked candidates
 * are remembered in [selections] and ranked first for their reading next time.
 */
@Suppress("TooManyFunctions") // Implements ChineseEngine.
class BopomofoEngine(
    baseModel: LanguageModel,
    private val syllableModel: SyllableModel? = null,
    private val selections: UserSelections? = null,
) : ChineseEngine {
    private val languageModel = selections?.let { UserSelectionLanguageModel(baseModel, it) } ?: baseModel
    private val grid = ReadingGrid(languageModel)
    private val syllable = BopomofoSyllable()
    private var walkResult = grid.walk()
    private val overflow = StringBuilder()

    override val isComposing: Boolean
        get() = !syllable.isEmpty || grid.length > 0

    /** The text to show as composing: the converted phrases followed by the syllable being typed. */
    override val composingText: String
        get() = walkResult.values.joinToString("") + syllable.reading

    /** The syllable being typed, without a tone, e.g. "ㄏㄠ". */
    val typingReading: String
        get() = syllable.reading

    /** The readings of the composition separated by spaces, e.g. "ㄋㄧˇ ㄏㄠˇ", then the syllable being typed. */
    override val composingReadings: String
        get() = (grid.readings + syllable.reading).filter { it.isNotEmpty() }.joinToString(" ")

    /**
     * Handles a Bopomofo symbol. Returns false if [symbol] is not one, so the caller can handle it.
     * When the syllable is complete but no phrase has that reading, the tone is dropped so that the
     * user can fix the syllable.
     */
    override fun isInputKey(key: Char): Boolean = BopomofoSyllable.isBopomofo(key)

    override fun keyProbabilities(): Map<Char, Float>? =
        syllableModel?.nextSymbolProbabilities(typingReading)?.takeIf { it.isNotEmpty() }

    override fun onKey(key: Char): Boolean = onSymbol(key)

    private fun onSymbol(symbol: Char): Boolean {
        if (!BopomofoSyllable.isBopomofo(symbol)) {
            return false
        }

        // A symbol that cannot continue the syllable finishes it with the first tone if that is
        // a valid reading, so e.g. ㄨㄨ types two syllables. Otherwise it replaces its slot.
        if (syllable.isFollowedBy(symbol) && languageModel.hasUnigrams(syllable.reading)) {
            completeSyllable()
        }

        if (!syllable.add(symbol)) {
            return false
        }

        if (syllable.hasTone) {
            completeSyllable()
        }
        return true
    }

    /**
     * Handles the space key. With a syllable being typed it adds the first tone and returns true.
     * Otherwise it returns false and the caller should commit the composition.
     */
    override fun onSpace(): Boolean {
        if (syllable.isEmpty) {
            return false
        }

        completeSyllable()
        return true
    }

    /**
     * Deletes the last Bopomofo symbol. A converted syllable is turned back into its symbols first,
     * so e.g. 你好 becomes 你ㄏㄠ. Returns false when there is nothing left to delete, so the caller
     * deletes committed text.
     */
    override fun onBackspace(): Boolean {
        if (syllable.isEmpty) {
            val reading = grid.readings.lastOrNull() ?: return false
            grid.cursor = grid.length
            grid.deleteReadingBeforeCursor()
            walkResult = grid.walk()
            syllable.setReading(reading)
        }
        syllable.backspace()
        return true
    }

    /** Candidates for the last reading, longer phrases first. Empty while a syllable is being typed. */
    override fun candidates(): List<String> {
        if (!syllable.isEmpty || grid.length == 0) {
            return emptyList()
        }
        return grid.candidatesAt(grid.cursor).map { it.value }.distinct()
    }

    override fun selectCandidate(value: String): Boolean {
        val candidate = grid.candidatesAt(grid.cursor).firstOrNull { it.value == value } ?: return false
        if (!grid.overrideCandidate(grid.cursor, candidate)) {
            return false
        }

        selections?.learn(candidate.reading, candidate.value)
        walkResult = grid.walk()
        return true
    }

    /** Returns the composing text and clears the composition. */
    override fun commit(): String {
        val text = composingText
        reset()
        return text
    }

    /**
     * Returns and clears text that was pushed out of the front of a long composition. The caller should
     * commit it after each key.
     */
    override fun takeOverflow(): String {
        val text = overflow.toString()
        overflow.clear()
        return text
    }

    override fun reset() {
        syllable.clear()
        grid.clear()
        walkResult = grid.walk()
        overflow.clear()
    }

    private fun completeSyllable() {
        val reading = syllable.reading
        if (!languageModel.hasUnigrams(reading) || !grid.insertReading(reading)) {
            syllable.removeTone()
            return
        }

        syllable.clear()
        walkResult = grid.walk()

        // Keep the composition short enough for the walk to stay fast.
        while (grid.length > MAX_READINGS && walkResult.nodes.isNotEmpty()) {
            commitFirstPhrase()
        }
    }

    /** Pushes the first phrase of the walk out through [takeOverflow]. */
    private fun commitFirstPhrase() {
        val first = walkResult.nodes.firstOrNull() ?: return
        overflow.append(first.value)
        val cursorAfter = grid.cursor - first.spanningLength
        grid.cursor = first.spanningLength
        repeat(first.spanningLength) { grid.deleteReadingBeforeCursor() }
        grid.cursor = cursorAfter
        walkResult = grid.walk()
    }

    companion object {
        const val MAX_READINGS = 20
    }
}

