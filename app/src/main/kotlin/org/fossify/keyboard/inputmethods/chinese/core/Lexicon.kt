package org.fossify.keyboard.inputmethods.chinese.core

import java.io.InputStream

/** A unigram language model: maps a reading such as "ㄋㄧˇ-ㄏㄠˇ" to scored values. */
interface LanguageModel {
    fun getUnigrams(reading: String): List<Unigram>
    fun hasUnigrams(reading: String): Boolean
}

/** A value with a score, usually a log probability. */
data class Unigram(val value: String, val score: Double)

/**
 * A phrase lexicon or code table, kept in memory as the raw bytes of a `lexicon.txt` asset such as
 * `assets/language/chinese/zh-Hant-TW/bopomofo/lexicon.txt`.
 *
 * Each line is `<reading> <value> <score> [<value> <score> ...]` and lines are sorted by
 * the UTF-8 bytes of the reading. See [SortedLines], scripts/language/chinese/zh-Hant-TW/build_lexicon.py and
 * scripts/language/chinese/build_rime.py.
 */
class Lexicon(data: ByteArray) : LanguageModel {
    private val lines = SortedLines(data)

    override fun getUnigrams(reading: String): List<Unigram> {
        val fields = lines.fieldsFor(reading) ?: return emptyList()
        return toUnigrams(fields)
    }

    private fun toUnigrams(fields: List<String>): List<Unigram> {
        val unigrams = ArrayList<Unigram>(fields.size / 2)
        var i = 0
        while (i + 1 < fields.size) {
            fields[i + 1].toDoubleOrNull()?.let { unigrams.add(Unigram(fields[i], it)) }
            i += 2
        }
        return unigrams
    }

    override fun hasUnigrams(reading: String): Boolean = lines.hasKey(reading)

    /** Returns true if any reading or code starts with [prefix]. */
    fun hasPrefix(prefix: String): Boolean = lines.hasPrefix(prefix)

    /** The readings or codes that start with [prefix] with their unigrams, at most [limit] of them. */
    fun unigramsWithPrefix(prefix: String, limit: Int): List<Pair<String, List<Unigram>>> =
        lines.linesWithPrefix(prefix, limit).map { (key, fields) -> key to toUnigrams(fields) }

    companion object {

        fun fromStream(stream: InputStream): Lexicon = stream.use { Lexicon(it.readBytes()) }
    }
}
