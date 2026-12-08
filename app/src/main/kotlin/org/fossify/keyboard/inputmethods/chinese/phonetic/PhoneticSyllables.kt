package org.fossify.keyboard.inputmethods.chinese.phonetic

import java.io.InputStream
import kotlin.math.ln

/**
 * The toneless syllables of a romanization such as Pinyin or Jyutping, with how common each is.
 * Splits typed letters into syllables, see [segment].
 */
class PhoneticSyllables(weights: Map<String, Double>) {
    private val logWeights: Map<String, Double> = weights.mapValues { ln(it.value.coerceAtLeast(MIN_WEIGHT)) }
    private val prefixes: Set<String> =
        weights.keys.flatMap { syllable -> (1..syllable.length).map { syllable.take(it) } }.toSet()
    private val maxLength = weights.keys.maxOfOrNull { it.length } ?: 0

    fun isSyllable(text: String): Boolean = text in logWeights

    fun isPrefix(text: String): Boolean = text in prefixes

    /** The syllables that start with [prefix], most common first. */
    fun startingWith(prefix: String): List<String> =
        logWeights.entries.filter { it.key.startsWith(prefix) }.sortedByDescending { it.value }.map { it.key }

    /** A typed syllable: [complete] when it is a whole syllable, otherwise the start of one. */
    data class Segment(val text: String, val complete: Boolean)

    /**
     * Splits [input] into as few syllables as possible, preferring whole syllables and then
     * common ones. Each part between apostrophes is split on its own. Letters that start no
     * syllable become incomplete segments of their own.
     */
    fun segment(input: String): List<Segment> =
        input.split(SEPARATOR).filter { it.isNotEmpty() }.flatMap { segmentPart(it) }

    private fun segmentPart(part: String): List<Segment> {
        val n = part.length
        val costs = DoubleArray(n + 1) { Double.POSITIVE_INFINITY }
        val previous = IntArray(n + 1) { -1 }
        costs[0] = 0.0
        for (start in 0 until n) {
            if (costs[start].isInfinite()) {
                continue
            }

            for (end in start + 1..minOf(n, start + maxLength)) {
                val text = part.substring(start, end)
                val cost = when {
                    isSyllable(text) -> WHOLE_COST - logWeights.getValue(text) * WEIGHT_FACTOR
                    isPrefix(text) -> PARTIAL_COST
                    else -> continue
                }
                if (costs[start] + cost < costs[end]) {
                    costs[end] = costs[start] + cost
                    previous[end] = start
                }
            }

            // A letter that starts no syllable is kept as it is.
            if (previous[start + 1] == -1 && costs[start + 1].isInfinite()) {
                costs[start + 1] = costs[start] + UNKNOWN_COST
                previous[start + 1] = start
            }
        }

        val segments = ArrayList<Segment>()
        var end = n
        while (end > 0) {
            val start = previous[end]
            val text = part.substring(start, end)
            segments.add(Segment(text, isSyllable(text)))
            end = start
        }
        segments.reverse()
        return segments
    }

    companion object {
        const val SEPARATOR = '\''
        private const val MIN_WEIGHT = 1e-12
        private const val WHOLE_COST = 10.0
        private const val PARTIAL_COST = 30.0
        private const val UNKNOWN_COST = 100.0

        // Small enough that a common syllable never outweighs splitting into fewer syllables.
        private const val WEIGHT_FACTOR = 0.1

        fun fromStream(stream: InputStream): PhoneticSyllables = stream.bufferedReader().useLines { lines ->
            PhoneticSyllables(
                lines.mapNotNull { line ->
                    val parts = line.split(' ')
                    parts.getOrNull(1)?.toDoubleOrNull()?.let { parts[0] to it }
                }.toMap()
            )
        }
    }
}
