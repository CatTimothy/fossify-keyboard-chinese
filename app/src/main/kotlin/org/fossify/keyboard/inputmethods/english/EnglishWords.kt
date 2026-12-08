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

    /** Whether [word] is in the dictionary, in any case. */
    fun contains(word: String): Boolean {
        val key = word.lowercase()
        val index = lowerBound(key)
        return index < keys.size && keys[index] == key
    }

    /** How often [word] occurs, or 0 when it is not in the dictionary. */
    fun frequency(word: String): Long {
        val key = word.lowercase()
        val index = lowerBound(key)
        return if (index < keys.size && keys[index] == key) counts[index] else 0L
    }

    /** The most frequent words, for predicting a word before anything has been typed. */
    val mostFrequent: List<String> by lazy {
        counts.indices.sortedByDescending { counts[it] }.take(MAX_SUGGESTIONS).map { words[it] }
    }

    /**
     * Dictionary words that [typed] is likely a misspelling of, best first, in the case it was typed
     * in. Candidates are within one edit for short words and two for longer ones, where swapping two
     * letters and hitting a neighboring key count as cheaper mistakes.
     */
    fun corrections(typed: String, limit: Int = MAX_SUGGESTIONS): List<String> {
        val key = typed.lowercase()
        if (key.length < MIN_CORRECTION_LENGTH || key.any { it !in 'a'..'z' && it != '\'' }) {
            return emptyList()
        }

        val maxCost = if (key.length <= SHORT_WORD_LENGTH) 1f else 2f
        val scored = ArrayList<Pair<Int, Double>>()
        for (i in keys.indices) {
            val candidate = keys[i]
            if (candidate == key || kotlin.math.abs(candidate.length - key.length) > maxCost) {
                continue
            }
            val cost = editCost(key, candidate, maxCost)
            if (cost <= maxCost) {
                scored.add(i to Math.log(counts[i].toDouble() + 1) - cost * COST_WEIGHT)
            }
        }
        return scored.sortedByDescending { it.second }
            .take(limit)
            .map { matchCase(words[it.first], typed) }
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

    /** Damerau–Levenshtein distance with cheaper transpositions and neighboring-key substitutions. */
    private fun editCost(a: String, b: String, maxCost: Float): Float {
        val rows = a.length + 1
        val cols = b.length + 1
        val d = Array(rows) { FloatArray(cols) }
        for (i in 0 until rows) d[i][0] = i.toFloat()
        for (j in 0 until cols) d[0][j] = j.toFloat()
        for (i in 1 until rows) {
            var rowMin = Float.MAX_VALUE
            for (j in 1 until cols) {
                val substitution = when {
                    a[i - 1] == b[j - 1] -> 0f
                    areNeighbors(a[i - 1], b[j - 1]) -> NEIGHBOR_COST
                    else -> 1f
                }
                var cost = minOf(d[i - 1][j] + 1f, d[i][j - 1] + 1f, d[i - 1][j - 1] + substitution)
                val isTransposition = i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]
                if (isTransposition) {
                    cost = minOf(cost, d[i - 2][j - 2] + TRANSPOSITION_COST)
                }
                d[i][j] = cost
                rowMin = minOf(rowMin, cost)
            }
            if (rowMin > maxCost) {
                return rowMin
            }
        }
        return d[a.length][b.length]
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
        private const val MIN_CORRECTION_LENGTH = 2
        private const val SHORT_WORD_LENGTH = 4
        private const val NEIGHBOR_COST = 0.6f
        private const val TRANSPOSITION_COST = 0.6f
        private const val COST_WEIGHT = 3.0

        private val QWERTY_ROWS = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

        /** Whether two letters are next to each other on a QWERTY keyboard. */
        fun areNeighbors(a: Char, b: Char): Boolean {
            val (rowA, colA) = position(a) ?: return false
            val (rowB, colB) = position(b) ?: return false
            return kotlin.math.abs(rowA - rowB) <= 1 && kotlin.math.abs(colA - colB) <= 1
        }

        private fun position(c: Char): Pair<Int, Int>? {
            QWERTY_ROWS.forEachIndexed { row, letters ->
                val col = letters.indexOf(c)
                if (col >= 0) return row to col
            }
            return null
        }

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
