package org.fossify.keyboard.inputmethods.english

import java.io.InputStream

/**
 * English words with their frequencies, from `assets/language/english/words.txt`. Suggests completions
 * of a typed prefix and how likely each letter is to come next.
 */
class EnglishWords(entries: List<Pair<String, Long>>) {
    private val words: Array<String>
    private val keys: Array<String>
    private val counts: LongArray
    private val nextLetterCache = HashMap<String, Map<Char, Float>>()

    init {
        val sorted = entries.sortedBy { it.first.lowercase() }
        words = Array(sorted.size) { sorted[it].first }
        keys = Array(sorted.size) { sorted[it].first.lowercase() }
        counts = LongArray(sorted.size) { sorted[it].second }
    }

    /** The most frequent words starting with [prefix], in the case it was typed in. */
    fun suggest(prefix: String, limit: Int = MAX_SUGGESTIONS): List<String> {
        if (prefix.isEmpty()) {
            return emptyList()
        }

        val range = rangeOf(prefix.lowercase())
        return range.sortedByDescending { counts[it] }
            .take(limit)
            .map { matchCase(words[it], prefix) }
    }

    /** The probability of each letter following [prefix], from the words starting with it. */
    fun nextLetterProbabilities(prefix: String): Map<Char, Float> {
        val key = prefix.lowercase()
        return nextLetterCache.getOrPut(key) {
            val totals = HashMap<Char, Long>()
            for (i in rangeOf(key)) {
                val next = keys[i].getOrNull(key.length) ?: continue
                if (next in 'a'..'z') {
                    totals[next] = (totals[next] ?: 0L) + counts[i]
                }
            }
            val sum = totals.values.sum().toFloat()
            if (sum == 0f) emptyMap() else totals.mapValues { it.value / sum }
        }.also {
            if (nextLetterCache.size > MAX_CACHED_PREFIXES) {
                nextLetterCache.clear()
            }
        }
    }

    private fun rangeOf(prefix: String): IntRange {
        val start = lowerBound(prefix)
        val end = lowerBound(prefix + Char.MAX_VALUE)
        return start until end
    }

    private fun lowerBound(key: String): Int {
        var low = 0
        var high = keys.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (keys[mid] < key) {
                low = mid + 1
            } else {
                high = mid
            }
        }
        return low
    }

    companion object {
        const val ASSET_PATH = "language/english/words.txt"
        const val MAX_SUGGESTIONS = 10
        private const val MAX_CACHED_PREFIXES = 256

        fun fromStream(stream: InputStream): EnglishWords = stream.bufferedReader().useLines { lines ->
            EnglishWords(
                lines.mapNotNull { line ->
                    val parts = line.split(' ')
                    parts.getOrNull(1)?.toLongOrNull()?.let { parts[0] to it }
                }.toList()
            )
        }

        /** Uppercases [word] like [typed]: all caps for "HEL", a capital first letter for "Hel". */
        fun matchCase(word: String, typed: String): String = when {
            typed.length > 1 && typed.all { !it.isLetter() || it.isUpperCase() } -> word.uppercase()
            typed.first().isUpperCase() -> word.replaceFirstChar { it.uppercaseChar() }
            else -> word
        }
    }
}
