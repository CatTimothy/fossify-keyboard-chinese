package org.fossify.keyboard.inputmethods.chinese.phonetic

import org.fossify.keyboard.inputmethods.chinese.core.ChineseEngine
import org.fossify.keyboard.inputmethods.chinese.core.LanguageModel
import org.fossify.keyboard.inputmethods.chinese.core.ReadingGrid
import org.fossify.keyboard.inputmethods.chinese.core.UserSelectionLanguageModel
import org.fossify.keyboard.inputmethods.chinese.core.UserSelections

/**
 * Converts typed romanization, such as Pinyin or Jyutping without tones, into Chinese text.
 *
 * The typed letters are split into syllables by [PhoneticSyllables] and the syllables are walked
 * in a [ReadingGrid] to find the most likely phrases. Incomplete syllables, e.g. "nh" for 你好,
 * match every syllable they start. Picking a candidate fixes the phrase at the start of the
 * composition, and the rest stays to be converted. Picked phrases are remembered in [selections]
 * and ranked first for their reading next time.
 */
@Suppress("TooManyFunctions") // Implements ChineseEngine.
class PhoneticEngine(
    baseModel: LanguageModel,
    private val syllables: PhoneticSyllables,
    private val selections: UserSelections? = null,
) : ChineseEngine {
    private val languageModel = selections?.let { UserSelectionLanguageModel(baseModel, it) } ?: baseModel
    private val grid = ReadingGrid(languageModel)
    private var walkResult = grid.walk()
    private val overflow = StringBuilder()

    /** The letters that are not picked yet. */
    private val input = StringBuilder()

    /** Phrases picked from the start of the composition, with the letters they were typed as. */
    private val picked = ArrayList<Pair<String, String>>()

    override val isComposing: Boolean
        get() = input.isNotEmpty() || picked.isNotEmpty()

    override val composingText: String
        get() = picked.joinToString("") { it.first } + walkResult.values.joinToString("")

    override val composingReadings: String
        get() = grid.readings.joinToString(" ")

    override fun isInputKey(key: Char): Boolean =
        key in 'a'..'z' || key in 'A'..'Z' || (key == PhoneticSyllables.SEPARATOR && input.isNotEmpty())

    override fun onKey(key: Char): Boolean {
        if (!isInputKey(key)) {
            return false
        }

        if (key == PhoneticSyllables.SEPARATOR && input.last() == PhoneticSyllables.SEPARATOR) {
            return true
        }

        input.append(key.lowercaseChar())
        rebuild()
        while (grid.length > MAX_READINGS && walkResult.nodes.isNotEmpty()) {
            pushOutFirstPhrase()
        }
        return true
    }

    /** Space commits the composition as shown. */
    override fun onSpace(): Boolean = false

    override fun onBackspace(): Boolean {
        if (input.isEmpty()) {
            // Undo the last pick, so its letters can be converted again.
            val (_, letters) = picked.removeLastOrNull() ?: return false
            input.append(letters)
        } else {
            input.deleteCharAt(input.lastIndex)
        }
        rebuild()
        return true
    }

    /** The whole conversion first, then phrases for the start of what is left, longer ones first. */
    override fun candidates(): List<String> {
        val readings = grid.readings
        if (readings.isEmpty()) {
            return emptyList()
        }

        val result = LinkedHashSet<String>()
        if (readings.size > 1) {
            result.add(walkResult.values.joinToString(""))
        }
        for (length in minOf(readings.size, MAX_PHRASE_READINGS) downTo 1) {
            val reading = readings.subList(0, length).joinToString(ReadingGrid.DEFAULT_SEPARATOR)
            languageModel.getUnigrams(reading).forEach { result.add(it.value) }
        }
        return result.toList()
    }

    /**
     * Fixes [value] as the phrase for the start of the composition. Returns true when nothing is
     * left to convert. The whole conversion, as the first candidate, is always complete.
     */
    override fun selectCandidate(value: String): Boolean {
        val readings = grid.readings
        if (readings.isEmpty()) {
            return false
        }

        if (value == walkResult.values.joinToString("")) {
            return true
        }

        for (length in minOf(readings.size, MAX_PHRASE_READINGS) downTo 1) {
            val reading = readings.subList(0, length).joinToString(ReadingGrid.DEFAULT_SEPARATOR)
            if (languageModel.getUnigrams(reading).any { it.value == value }) {
                selections?.learn(reading, value)
                pick(value, length)
                return input.isEmpty()
            }
        }
        return false
    }

    override fun commit(): String {
        val text = composingText
        reset()
        return text
    }

    override fun takeOverflow(): String {
        val text = overflow.toString()
        overflow.clear()
        return text
    }

    override fun reset() {
        input.clear()
        picked.clear()
        overflow.clear()
        rebuild()
    }

    /** Moves the phrase spanning the first [length] readings out of the input into [picked]. */
    private fun pick(value: String, length: Int) {
        val letters = lettersOfReadings(length)
        input.delete(0, letters.length)
        while (input.isNotEmpty() && input[0] == PhoneticSyllables.SEPARATOR) {
            input.deleteCharAt(0)
        }
        picked.add(value to letters)
        rebuild()
    }

    /** The typed letters, apostrophes included, that make up the first [count] readings. */
    private fun lettersOfReadings(count: Int): String {
        var letters = 0
        var position = 0
        while (letters < grid.readings.take(count).sumOf { it.length }) {
            if (input[position] != PhoneticSyllables.SEPARATOR) {
                letters++
            }
            position++
        }
        return input.substring(0, position)
    }

    /** Commits the first phrase of a long composition through [takeOverflow]. */
    private fun pushOutFirstPhrase() {
        val first = walkResult.nodes.first()
        picked.forEach { overflow.append(it.first) }
        picked.clear()
        overflow.append(first.value)
        input.delete(0, lettersOfReadings(first.spanningLength).length)
        rebuild()
    }

    private fun rebuild() {
        grid.clear()
        syllables.segment(input.toString()).forEach { grid.insertReading(it.text) }
        walkResult = grid.walk()
    }

    companion object {
        const val MAX_READINGS = 20
        private const val MAX_PHRASE_READINGS = 6
    }
}
