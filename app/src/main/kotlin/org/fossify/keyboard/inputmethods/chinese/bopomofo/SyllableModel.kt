package org.fossify.keyboard.inputmethods.chinese.bopomofo

import java.io.InputStream

/**
 * Predicts which Bopomofo key comes next from how common each syllable is, read from
 * `assets/language/chinese/zh-Hant-TW/bopomofo/syllables.txt` (`<reading> <weight>` per line, see scripts/language/chinese/zh-Hant-TW/build_lexicon.py).
 */
class SyllableModel(weights: Map<String, Double>) {
    private class Syllable(val slots: Array<Char?>, val weight: Double)

    private val syllables = weights.map { (reading, weight) -> Syllable(slotsOf(reading), weight) }
    private val weightsByReading = weights
    private val startProbabilities: Map<Char, Double> = run {
        val totals = HashMap<Char, Double>()
        syllables.forEach { syllable ->
            val first = syllable.slots.firstOrNull { it != null } ?: return@forEach
            totals[first] = (totals[first] ?: 0.0) + syllable.weight
        }
        val sum = totals.values.sum()
        totals.mapValues { it.value / sum }
    }

    /**
     * The probability of each Bopomofo symbol being typed after [reading], the syllable being
     * typed without a tone. A symbol may continue the syllable, give it a tone, or start the next
     * syllable when [reading] is complete with the first tone.
     */
    fun nextSymbolProbabilities(reading: String): Map<Char, Float> {
        if (reading.isEmpty()) {
            return startProbabilities.mapValues { it.value.toFloat() }
        }

        val current = slotsOf(reading)
        val lastSlot = current.indexOfLast { it != null }
        val totals = HashMap<Char, Double>()
        // Syllables that start exactly like what was typed add their weight to their next symbol.
        syllables.filter { syllable -> (0..lastSlot).all { current[it] == syllable.slots[it] } }.forEach { syllable ->
            (lastSlot + 1 until SLOT_COUNT).firstNotNullOfOrNull { syllable.slots[it] }?.let { symbol ->
                totals[symbol] = (totals[symbol] ?: 0.0) + syllable.weight
            }
        }

        // The syllable may also end with the first tone, so the next one starts.
        weightsByReading[reading]?.let { complete ->
            startProbabilities.forEach { (symbol, probability) ->
                totals[symbol] = (totals[symbol] ?: 0.0) + complete * probability
            }
        }

        val sum = totals.values.sum()
        return if (sum == 0.0) emptyMap() else totals.mapValues { (it.value / sum).toFloat() }
    }

    companion object {
        const val ASSET_PATH = "language/chinese/zh-Hant-TW/bopomofo/syllables.txt"
        private const val INITIAL = 0
        private const val MEDIAL = 1
        private const val FINAL = 2
        private const val TONE = 3
        private const val SLOT_COUNT = 4

        fun fromStream(stream: InputStream): SyllableModel = stream.bufferedReader().useLines { lines ->
            SyllableModel(
                lines.mapNotNull { line ->
                    val parts = line.split(' ')
                    parts.getOrNull(1)?.toDoubleOrNull()?.let { parts[0] to it }
                }.toMap()
            )
        }

        /** Splits a reading into its initial, medial, final and tone. */
        private fun slotsOf(reading: String): Array<Char?> {
            val slots = arrayOfNulls<Char>(SLOT_COUNT)
            reading.forEach {
                when (it) {
                    in BopomofoSyllable.INITIALS -> slots[INITIAL] = it
                    in BopomofoSyllable.MEDIALS -> slots[MEDIAL] = it
                    in BopomofoSyllable.FINALS -> slots[FINAL] = it
                    in BopomofoSyllable.TONES -> slots[TONE] = it
                }
            }
            return slots
        }
    }
}
