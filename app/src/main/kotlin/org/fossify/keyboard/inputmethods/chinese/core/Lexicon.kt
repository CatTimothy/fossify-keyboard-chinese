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
 * The phrase lexicon, kept in memory as the raw bytes of `assets/language/chinese/zh-Hant-TW/bopomofo/lexicon.txt`.
 *
 * Each line is `<reading> <value> <score> [<value> <score> ...]` and lines are sorted by
 * the UTF-8 bytes of the reading. See [SortedLines] and scripts/language/chinese/zh-Hant-TW/build_lexicon.py.
 */
class Lexicon(data: ByteArray) : LanguageModel {
    private val lines = SortedLines(data)

    override fun getUnigrams(reading: String): List<Unigram> {
        val fields = lines.fieldsFor(reading) ?: return emptyList()
        val unigrams = ArrayList<Unigram>(fields.size / 2)
        var i = 0
        while (i + 1 < fields.size) {
            fields[i + 1].toDoubleOrNull()?.let { unigrams.add(Unigram(fields[i], it)) }
            i += 2
        }
        return unigrams
    }

    override fun hasUnigrams(reading: String): Boolean = lines.hasKey(reading)

    companion object {
        const val ASSET_PATH = "language/chinese/zh-Hant-TW/bopomofo/lexicon.txt"

        fun fromStream(stream: InputStream): Lexicon = stream.use { Lexicon(it.readBytes()) }
    }
}
