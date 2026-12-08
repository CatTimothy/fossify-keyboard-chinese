package org.fossify.keyboard.inputmethods.english

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.inputmethod.InputConnection
import org.fossify.commons.helpers.ensureBackgroundThread
import java.io.IOException

/**
 * Suggests completions of the word before the cursor through [showSuggestions] and reports how
 * likely each letter key is to be typed next through [setKeyProbabilities], keyed by key code.
 */
class EnglishInputHandler(
    private val showSuggestions: (List<String>) -> Unit,
    private val setKeyProbabilities: (Map<Int, Float>?) -> Unit,
) {
    private var words: EnglishWords? = null
    private var isLanguageActive = false
    private var isLoading = false
    private var currentPrefix = ""

    /** False for fields where suggestions should not be shown, such as passwords. */
    var isEnabledForField = true

    fun setLanguageActive(context: Context, active: Boolean) {
        isLanguageActive = active
        if (!active) {
            words = null
            clear()
            return
        }

        if (words != null || isLoading) {
            return
        }

        isLoading = true
        val assets = context.applicationContext.assets
        ensureBackgroundThread {
            val loaded = try {
                EnglishWords.fromStream(assets.open(EnglishWords.ASSET_PATH))
            } catch (e: IOException) {
                Log.e(TAG, "Failed to load the English words", e)
                null
            }

            Handler(Looper.getMainLooper()).post {
                isLoading = false
                if (loaded != null && isLanguageActive) {
                    words = loaded
                }
            }
        }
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

        val before = inputConnection.getTextBeforeCursor(MAX_WORD_LENGTH, 0)?.toString().orEmpty()
        currentPrefix = before.takeLastWhile { it.isWordChar() }
        showSuggestions(words.suggest(currentPrefix).filter { it != currentPrefix })
        setKeyProbabilities(
            words.nextLetterProbabilities(currentPrefix)
                .takeIf { it.isNotEmpty() }
                ?.mapKeys { it.key.code }
        )
    }

    /** Replaces the word being typed with [word] and adds a space. */
    fun selectSuggestion(word: String, inputConnection: InputConnection?) {
        inputConnection ?: return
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

    private fun Char.isWordChar() = isLetter() || this == '\''

    companion object {
        private const val TAG = "EnglishInputHandler"
        private const val MAX_WORD_LENGTH = 48
    }
}
