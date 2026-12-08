package org.fossify.keyboard.inputmethods.english

import java.io.File
import java.io.IOException

/**
 * What the user has typed, kept on the device: which words follow which, to predict the next word,
 * and words missing from the dictionary that the user kept, so they are not corrected again.
 */
class EnglishUserHistory {
    private val bigrams = HashMap<String, HashMap<String, Int>>()
    private val learnedWords = HashMap<String, String>()
    var isDirty = false
        private set

    /** Records that [next] was typed after [previous]. */
    fun addBigram(previous: String, next: String) {
        val followers = bigrams.getOrPut(previous.lowercase()) { HashMap() }
        val key = next.lowercase()
        followers[key] = (followers[key] ?: 0) + 1
        isDirty = true
        if (bigrams.size > MAX_PREVIOUS_WORDS) {
            prune()
        }
    }

    /** The words seen after [previous], most frequent first. */
    fun predict(previous: String, limit: Int): List<String> {
        val followers = bigrams[previous.lowercase()] ?: return emptyList()
        return followers.entries.sortedByDescending { it.value }.take(limit).map { learnedWords[it.key] ?: it.key }
    }

    fun learnWord(word: String) {
        learnedWords[word.lowercase()] = word
        isDirty = true
    }

    fun isLearned(word: String) = word.lowercase() in learnedWords

    /** Learned words starting with [prefix]. */
    fun completions(prefix: String): List<String> {
        val key = prefix.lowercase()
        return learnedWords.filterKeys { it.startsWith(key) && it != key }.values.toList()
    }

    /** The history as text for [write], marking it saved. Call on the thread that changes it. */
    fun serialize(): String {
        isDirty = false
        return buildList {
            learnedWords.values.forEach { add("w\t$it") }
            bigrams.forEach { (previous, followers) ->
                followers.forEach { (next, count) -> add("b\t$previous\t$next\t$count") }
            }
        }.joinToString("\n")
    }

    private fun prune() {
        // Drop the words that were seen least often after them.
        val keep = bigrams.entries
            .sortedByDescending { it.value.values.sum() }
            .take(MAX_PREVIOUS_WORDS * KEEP_NUMERATOR / KEEP_DENOMINATOR)
            .map { it.key }.toSet()
        bigrams.keys.retainAll(keep)
    }

    companion object {
        const val FILE_NAME = "english_user_history.txt"
        private const val MAX_PREVIOUS_WORDS = 5000
        private const val KEEP_NUMERATOR = 3
        private const val KEEP_DENOMINATOR = 4
        private const val WORD_FIELDS = 2
        private const val BIGRAM_FIELDS = 4

        fun write(text: String, file: File) {
            try {
                val temp = File(file.path + ".tmp")
                temp.writeText(text)
                temp.renameTo(file)
            } catch (_: IOException) {
            }
        }

        fun load(file: File): EnglishUserHistory {
            val history = EnglishUserHistory()
            if (!file.exists()) {
                return history
            }
            try {
                file.forEachLine { line ->
                    val parts = line.split('\t')
                    when {
                        parts[0] == "w" && parts.size == WORD_FIELDS -> history.learnedWords[parts[1].lowercase()] = parts[1]
                        parts[0] == "b" && parts.size == BIGRAM_FIELDS -> parts[BIGRAM_FIELDS - 1].toIntOrNull()?.let {
                            history.bigrams.getOrPut(parts[1]) { HashMap() }[parts[2]] = it
                        }
                    }
                }
            } catch (_: IOException) {
            }
            return history
        }
    }
}
