package org.fossify.keyboard.inputmethods.chinese.table

import org.fossify.keyboard.inputmethods.chinese.core.ChineseEngine
import org.fossify.keyboard.inputmethods.chinese.core.Lexicon
import org.fossify.keyboard.inputmethods.chinese.core.Unigram

/**
 * Looks up characters by their code in a table, as in Cangjie or stroke input.
 *
 * Candidates are the characters with exactly the typed code, then those whose code starts with
 * it, each group most common first. A [wildcard] key matches any one code key. Space or picking a
 * candidate commits it.
 */
@Suppress("TooManyFunctions") // Implements ChineseEngine.
class TableEngine(
    private val table: Lexicon,
    /** The code keys and how to show each of them, e.g. 'a' to '日'. */
    private val keyLabels: Map<Char, Char>,
    private val maxCodeLength: Int,
    private val wildcard: Char? = null,
) : ChineseEngine {
    private val code = StringBuilder()
    private var cachedCode: String? = null
    private var cachedCandidates: List<String> = emptyList()
    private var picked: String? = null

    override val isComposing: Boolean
        get() = code.isNotEmpty()

    override val composingText: String
        get() = picked ?: candidates().firstOrNull().orEmpty()

    override val composingReadings: String
        get() = code.map { keyLabels[it] ?: it }.joinToString("")

    override fun isInputKey(key: Char): Boolean = key in keyLabels || (key == wildcard && code.isNotEmpty())

    override fun onKey(key: Char): Boolean {
        if (!isInputKey(key) || code.length >= maxCodeLength) {
            return false
        }

        code.append(key)
        return true
    }

    /** With candidates, space commits the first one. Without, the code is kept to be fixed. */
    override fun onSpace(): Boolean = candidates().isEmpty()

    override fun onBackspace(): Boolean {
        if (code.isEmpty()) {
            return false
        }

        code.deleteCharAt(code.lastIndex)
        return true
    }

    override fun candidates(): List<String> {
        val current = code.toString()
        if (current.isEmpty()) {
            return emptyList()
        }

        if (current != cachedCode) {
            cachedCode = current
            cachedCandidates = lookUp(current)
        }
        return cachedCandidates
    }

    override fun selectCandidate(value: String): Boolean {
        if (value !in candidates()) {
            return false
        }

        picked = value
        return true
    }

    override fun commit(): String {
        val text = composingText
        reset()
        return text
    }

    override fun takeOverflow(): String = ""

    override fun reset() {
        code.clear()
        picked = null
    }

    private fun lookUp(code: String): List<String> {
        val wildcardAt = wildcard?.let { code.indexOf(it) } ?: -1
        val prefix = if (wildcardAt >= 0) code.substring(0, wildcardAt) else code
        val pattern = wildcardPattern(code)

        val exact = ArrayList<Unigram>()
        val longer = ArrayList<Unigram>()
        for ((key, unigrams) in table.unigramsWithPrefix(prefix, MAX_PREFIX_LINES)) {
            if (pattern.matches(key)) {
                exact.addAll(unigrams)
            } else if (key.length > code.length && pattern.matches(key.take(code.length))) {
                longer.addAll(unigrams)
            }
        }

        val ranked = exact.sortedByDescending { it.score } + longer.sortedByDescending { it.score }
        return ranked.map { it.value }.distinct().take(maxOf(exact.size, MAX_CANDIDATES))
    }

    private fun wildcardPattern(code: String): Regex =
        Regex(code.map { if (it == wildcard) "." else Regex.escape(it.toString()) }.joinToString(""))

    companion object {
        private const val MAX_PREFIX_LINES = 4000
        private const val MAX_CANDIDATES = 100

        /** Cangjie radicals of the keys a to y. */
        val CANGJIE_KEYS: Map<Char, Char> = "日月金木水火土竹戈十大中一弓人心手口尸廿山女田難卜"
            .mapIndexed { index, radical -> 'a' + index to radical }.toMap()

        /** The five stroke keys: horizontal, vertical, left falling, dot and turning. */
        val STROKE_KEYS: Map<Char, Char> = mapOf('h' to '一', 's' to '丨', 'p' to '丿', 'n' to '丶', 'z' to '乛')

        const val STROKE_WILDCARD = '*'
        const val CANGJIE_MAX_CODE_LENGTH = 5
        const val STROKE_MAX_CODE_LENGTH = 40
    }
}
