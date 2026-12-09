package org.fossify.keyboard.inputmethods.english

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.inputmethod.InputConnection
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.keyboard.extensions.safeStorageContext
import java.io.File
import java.io.IOException

/**
 * Suggests completions or corrections of the word before the cursor and, right after a word, the
 * words likely to follow it, through [showSuggestions]. Corrects a misspelled word when a space or
 * punctuation is typed after it, which a backspace right after undoes. Reports how likely each
 * letter key is to be typed next through [setKeyProbabilities], keyed by key code.
 */
@Suppress("TooManyFunctions")
class EnglishInputHandler(
    private val showSuggestions: (List<String>) -> Unit,
    private val setKeyProbabilities: (Map<Int, Float>?) -> Unit,
) {
    private var words: EnglishWords? = null
    private var history: EnglishUserHistory? = null
    private var historyFile: File? = null
    private var isLanguageActive = false
    private var isLoading = false
    private var currentPrefix = ""
    private var lastCorrection: Correction? = null

    /** False for fields where suggestions should not be shown, such as passwords. */
    var isEnabledForField = true
    var autocorrectEnabled = true
    var predictionsEnabled = true

    /** False for fields that ask not to learn from what is typed, such as incognito tabs. */
    var isLearningAllowed = true

    private class Correction(val original: String, val corrected: String, val separator: String)

    fun setLanguageActive(context: Context, active: Boolean) {
        isLanguageActive = active
        if (!active) {
            saveHistory()
            words = null
            history = null
            clear()
            return
        }

        if (words != null || isLoading) {
            return
        }

        isLoading = true
        val assets = context.applicationContext.assets
        val file = File(context.safeStorageContext.filesDir, EnglishUserHistory.FILE_NAME)
        historyFile = file
        ensureBackgroundThread {
            val loaded = try {
                EnglishWords.fromStream(assets.open(EnglishWords.ASSET_PATH))
            } catch (e: IOException) {
                Log.e(TAG, "Failed to load the English words", e)
                null
            }
            val loadedHistory = EnglishUserHistory.shared(file)

            Handler(Looper.getMainLooper()).post {
                isLoading = false
                if (loaded != null && isLanguageActive) {
                    words = loaded
                    history = loadedHistory
                }
            }
        }
    }

    /** Writes what was learned to the device, off the main thread. */
    fun saveHistory() {
        val history = history?.takeIf { it.isDirty } ?: return
        val file = historyFile ?: return
        val text = history.serialize()
        ensureBackgroundThread { EnglishUserHistory.write(text, file) }
    }

    /** Updates suggestions and key probabilities for the text around the cursor. */
    fun update(inputConnection: InputConnection?, hasSelection: Boolean) {
        val words = words?.takeIf { isEnabledForField && !hasSelection }
        if (words == null || inputConnection == null) {
            clear()
            return
        }

        // No suggestions in the middle of a word.
        val after = inputConnection.getTextAfterCursor(1, 0)
        if (after != null && after.isNotEmpty() && after[0].isWordChar()) {
            clear()
            return
        }

        val before = inputConnection.getTextBeforeCursor(CONTEXT_LENGTH, 0)?.toString().orEmpty()
        currentPrefix = before.takeLastWhile { it.isWordChar() }
        if (currentPrefix.isEmpty()) {
            showSuggestions(if (predictionsEnabled) predictNext(words, before) else emptyList())
            setKeyProbabilities(null)
            return
        }

        val learned = history?.completions(currentPrefix).orEmpty().map { EnglishWords.matchCase(it, currentPrefix) }
        var suggestions = (learned + words.suggest(currentPrefix)).distinct().filter { it != currentPrefix }
        if (!isKnown(words, currentPrefix)) {
            val corrections = words.corrections(currentPrefix, limit = MAX_CORRECTIONS)
            suggestions = (corrections + suggestions).distinct()
        }
        showSuggestions(suggestions.take(EnglishWords.MAX_SUGGESTIONS))
        setKeyProbabilities(
            words.nextLetterProbabilities(currentPrefix)
                .takeIf { it.isNotEmpty() }
                ?.mapKeys { it.key.code }
        )
    }

    /**
     * Called before [separator] (a space or punctuation) is typed. Learns the finished word and
     * returns true when it replaced a misspelled one and typed the separator itself.
     */
    fun onSeparator(separator: String, inputConnection: InputConnection?): Boolean {
        val words = words?.takeIf { isEnabledForField } ?: return false
        inputConnection ?: return false
        lastCorrection = null
        val after = inputConnection.getTextAfterCursor(1, 0)
        if (after != null && after.isNotEmpty() && after[0].isWordChar()) {
            return false
        }

        val before = inputConnection.getTextBeforeCursor(CONTEXT_LENGTH, 0)?.toString().orEmpty()
        val word = before.takeLastWhile { it.isWordChar() }
        if (word.isEmpty()) {
            return false
        }

        val correction = if (autocorrectEnabled && shouldCorrect(words, word, before)) {
            words.corrections(word, limit = 1).firstOrNull()
        } else {
            null
        }
        learn(before.dropLast(word.length), correction ?: word)
        if (correction == null) {
            return false
        }

        inputConnection.beginBatchEdit()
        inputConnection.deleteSurroundingText(word.length, 0)
        inputConnection.commitText(correction + separator, 1)
        inputConnection.endBatchEdit()
        lastCorrection = Correction(word, correction, separator)
        return true
    }

    /** Undoes the correction just made when backspace is pressed right after it. */
    fun onDelete(inputConnection: InputConnection?): Boolean {
        val correction = lastCorrection ?: return false
        lastCorrection = null
        inputConnection ?: return false
        val typed = correction.corrected + correction.separator
        val before = inputConnection.getTextBeforeCursor(typed.length, 0)?.toString()
        if (before != typed) {
            return false
        }

        inputConnection.beginBatchEdit()
        inputConnection.deleteSurroundingText(typed.length, 0)
        inputConnection.commitText(correction.original, 1)
        inputConnection.endBatchEdit()
        // The user meant this word, so stop correcting it.
        history?.takeIf { isLearningAllowed }?.learnWord(correction.original)
        return true
    }

    /** Forgets the last correction, once anything else than a backspace was typed. */
    fun onOtherKey() {
        lastCorrection = null
    }

    /** Replaces the word being typed with [word] and adds a space. */
    fun selectSuggestion(word: String, inputConnection: InputConnection?) {
        inputConnection ?: return
        lastCorrection = null
        val before = inputConnection.getTextBeforeCursor(CONTEXT_LENGTH, 0)?.toString().orEmpty()
        learn(before.dropLast(currentPrefix.length), word)
        inputConnection.beginBatchEdit()
        inputConnection.deleteSurroundingText(currentPrefix.length, 0)
        inputConnection.commitText("$word ", 1)
        inputConnection.endBatchEdit()
    }

    fun clear() {
        currentPrefix = ""
        showSuggestions(emptyList())
        setKeyProbabilities(null)
    }

    private fun predictNext(words: EnglishWords, before: String): List<String> {
        val trimmed = before.trimEnd()
        // Only right after a space, not on an empty line or after a line break.
        if (trimmed.isEmpty() || !before.endsWith(' ')) {
            return emptyList()
        }

        val sentenceStart = trimmed.last() in SENTENCE_ENDS
        val previous = trimmed.takeLastWhile { it.isWordChar() }
        val learned = if (previous.isNotEmpty() && !sentenceStart) {
            history?.predict(previous, EnglishWords.MAX_SUGGESTIONS).orEmpty()
        } else {
            emptyList()
        }
        val predictions = (learned + words.mostFrequent).distinct().take(EnglishWords.MAX_SUGGESTIONS)
        return if (sentenceStart) predictions.map { w -> w.replaceFirstChar { it.uppercaseChar() } } else predictions
    }

    private fun learn(textBeforeWord: String, word: String) {
        val history = history?.takeIf { isLearningAllowed } ?: return
        val previous = textBeforeWord.trimEnd(' ').takeLastWhile { it.isWordChar() }
        // Only learn word pairs inside a sentence, separated by a single space.
        val endsWithOneSpace = textBeforeWord.endsWith(' ') && !textBeforeWord.dropLast(1).endsWith(' ')
        if (previous.isNotEmpty() && endsWithOneSpace) {
            history.addBigram(previous, word)
        }
    }

    private fun isKnown(words: EnglishWords, word: String) = words.contains(word) || history?.isLearned(word) == true

    private fun shouldCorrect(words: EnglishWords, word: String, before: String): Boolean {
        if (isKnown(words, word)) {
            return false
        }
        // Leave names, acronyms and words glued to symbols such as "@user" or "#tag" alone.
        if (word.drop(1).any { it.isUpperCase() }) {
            return false
        }
        val charBefore = before.getOrNull(before.length - word.length - 1)
        return charBefore == null || charBefore.isWhitespace() || charBefore in "\"'(“‘"
    }

    private fun Char.isWordChar() = isLetter() || this == '\''

    companion object {
        private const val TAG = "EnglishInputHandler"
        private const val CONTEXT_LENGTH = 64
        private const val MAX_CORRECTIONS = 3
        private const val SENTENCE_ENDS = ".!?"

        /** The characters that end a word and trigger autocorrection. */
        const val SEPARATORS = " .,!?;:"
    }
}
