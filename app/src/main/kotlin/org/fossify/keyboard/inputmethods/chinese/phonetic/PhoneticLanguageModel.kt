package org.fossify.keyboard.inputmethods.chinese.phonetic

import org.fossify.keyboard.inputmethods.chinese.core.LanguageModel
import org.fossify.keyboard.inputmethods.chinese.core.Lexicon
import org.fossify.keyboard.inputmethods.chinese.core.Unigram

/**
 * Looks up readings such as "ni-hao" in a [Lexicon], and also readings with incomplete
 * syllables such as "ni-h" or "n-h", which match every reading whose syllables start with them.
 * A single syllable that matches nothing is kept as its letters, so that the reading grid can
 * always be walked.
 */
class PhoneticLanguageModel(
    private val lexicon: Lexicon,
    private val syllables: PhoneticSyllables,
    /** Returns the readings that a syllable may also be typed for, e.g. "zi" for "zhi". */
    private val alternatives: (String) -> List<String> = { emptyList() },
) : LanguageModel {
    private val cache = object : LinkedHashMap<String, List<Unigram>>(CACHE_SIZE, LOAD_FACTOR, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Unigram>>?) = size > CACHE_SIZE
    }

    override fun getUnigrams(reading: String): List<Unigram> = cache.getOrPut(reading) { lookUp(reading) }

    override fun hasUnigrams(reading: String): Boolean = getUnigrams(reading).isNotEmpty()

    private fun lookUp(reading: String): List<Unigram> {
        val parts = reading.split(SEPARATOR)
        val best = LinkedHashMap<String, Double>()
        fun add(unigrams: List<Unigram>, penalty: Double) {
            for (unigram in unigrams) {
                val score = unigram.score - penalty
                if (score > (best[unigram.value] ?: Double.NEGATIVE_INFINITY)) {
                    best[unigram.value] = score
                }
            }
        }

        for (variant in variants(parts)) {
            val penalty = if (variant == parts) 0.0 else ALTERNATIVE_PENALTY
            if (variant.all { syllables.isSyllable(it) }) {
                add(lexicon.getUnigrams(variant.joinToString(SEPARATOR)), penalty)
            } else {
                add(prefixMatches(variant), penalty + PARTIAL_PENALTY)
            }
        }

        if (best.isEmpty() && parts.size == 1) {
            return listOf(Unigram(reading, UNKNOWN_SCORE))
        }
        return best.entries.sortedByDescending { it.value }.map { Unigram(it.key, it.value) }
    }

    /** Every combination of the syllables and their alternatives, the typed one first. */
    private fun variants(parts: List<String>): List<List<String>> {
        var result = listOf(emptyList<String>())
        for (part in parts) {
            val options = listOf(part) + alternatives(part)
            result = result.flatMap { prefix -> options.map { prefix + it } }
            if (result.size > MAX_VARIANTS) {
                result = result.take(MAX_VARIANTS)
            }
        }
        return result
    }

    /**
     * Readings with as many syllables as [parts], each starting with its part. Incomplete parts
     * before the last are expanded into the syllables they start, so the lexicon can be searched
     * by the prefix up to the last part.
     */
    private fun prefixMatches(parts: List<String>): List<Unigram> {
        var heads = listOf(emptyList<String>())
        for (part in parts.dropLast(1)) {
            val options = if (syllables.isSyllable(part)) listOf(part) else syllables.startingWith(part)
            heads = heads.flatMap { head -> options.map { head + it } }.take(MAX_EXPANSIONS)
        }

        val matches = ArrayList<Unigram>()
        for (head in heads) {
            val prefix = (head + parts.last()).joinToString(SEPARATOR)
            for ((key, unigrams) in lexicon.unigramsWithPrefix(prefix, MAX_PREFIX_LINES / heads.size + 1)) {
                val keyParts = key.split(SEPARATOR)
                if (keyParts.size == parts.size && keyParts.last().startsWith(parts.last())) {
                    matches.addAll(unigrams)
                }
            }
        }
        return matches
    }

    private companion object {
        const val SEPARATOR = "-"
        const val CACHE_SIZE = 256
        const val LOAD_FACTOR = 0.75f
        const val MAX_VARIANTS = 16
        const val MAX_PREFIX_LINES = 3000
        const val MAX_EXPANSIONS = 120
        const val PARTIAL_PENALTY = 1.0
        const val ALTERNATIVE_PENALTY = 0.5
        const val UNKNOWN_SCORE = -20.0
    }
}
