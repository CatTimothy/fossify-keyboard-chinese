package org.fossify.keyboard.inputmethods.chinese.bopomofo

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.inputmethod.InputConnection
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.keyboard.helpers.MyKeyboard
import org.fossify.keyboard.inputmethods.chinese.core.AssociatedPhrases
import org.fossify.keyboard.inputmethods.chinese.core.ChineseComposition
import org.fossify.keyboard.inputmethods.chinese.core.Lexicon
import java.io.IOException

/**
 * Connects [BopomofoEngine] to the input connection. The composition is not sent to the editor
 * until it is committed: it is reported through [showComposition] to be shown above the keys.
 * After a commit, the candidates are predictions of what may follow, from [AssociatedPhrases].
 */
class BopomofoInputHandler(
    private val showComposition: (ChineseComposition) -> Unit,
    private val setKeyProbabilities: (Map<Int, Float>?) -> Unit = {},
) {
    private var engine: BopomofoEngine? = null
    private var associatedPhrases: AssociatedPhrases? = null
    private var syllableModel: SyllableModel? = null

    /** How far the cursor may move while predictions are shown, or -1 when none are. */
    private var predictionCursorAdvance = NO_PREDICTIONS
    private var isLanguageActive = false
    private var isLoading = false

    /** False for fields where conversion should not happen, such as passwords. */
    var isEnabledForField = true
        set(value) {
            field = value
            setKeyProbabilities(keyProbabilities)
        }

    val isComposing: Boolean
        get() = engine?.isComposing == true

    /** Loads the lexicon in the background when Bopomofo becomes active and frees it when it is not. */
    fun setLanguageActive(context: Context, active: Boolean) {
        isLanguageActive = active
        if (!active) {
            engine = null
            associatedPhrases = null
            syllableModel = null
            clearCandidates()
            return
        }

        if (engine != null || isLoading) {
            return
        }

        isLoading = true
        val assets = context.applicationContext.assets
        ensureBackgroundThread {
            val lexicon = try {
                Lexicon.fromStream(assets.open(Lexicon.ASSET_PATH))
            } catch (e: IOException) {
                Log.e(TAG, "Failed to load the Bopomofo lexicon", e)
                null
            }

            val associated = try {
                AssociatedPhrases.fromStream(assets.open(AssociatedPhrases.ASSET_PATH))
            } catch (e: IOException) {
                Log.e(TAG, "Failed to load the Bopomofo associated phrases", e)
                null
            }

            val syllables = try {
                SyllableModel.fromStream(assets.open(SyllableModel.ASSET_PATH))
            } catch (e: IOException) {
                Log.e(TAG, "Failed to load the Bopomofo syllables", e)
                null
            }

            Handler(Looper.getMainLooper()).post {
                isLoading = false
                if (lexicon != null && isLanguageActive) {
                    engine = BopomofoEngine(lexicon)
                    associatedPhrases = associated
                    syllableModel = syllables
                    setKeyProbabilities(keyProbabilities)
                }
            }
        }
    }

    /**
     * Returns true if the key was handled. Other keys first commit the composition and are then
     * handled as usual, so that e.g. punctuation lands after the converted text.
     */
    fun handleKey(code: Int, inputConnection: InputConnection): Boolean {
        val engine = engine?.takeIf { isEnabledForField } ?: return false
        val symbol = code.toChar()
        when {
            code > 0 && BopomofoSyllable.isBopomofo(symbol) -> {
                predictionCursorAdvance = NO_PREDICTIONS
                engine.onKey(symbol)
                updateComposition(engine, inputConnection)
            }

            !engine.isComposing -> {
                if (predictionCursorAdvance != NO_PREDICTIONS) {
                    clearCandidates()
                }
                return false
            }

            code == MyKeyboard.KEYCODE_DELETE -> {
                engine.onBackspace()
                updateComposition(engine, inputConnection)
            }

            code == MyKeyboard.KEYCODE_SPACE -> {
                if (engine.onSpace()) {
                    updateComposition(engine, inputConnection)
                } else {
                    commit(engine, inputConnection)
                }
            }

            code == MyKeyboard.KEYCODE_ENTER -> commit(engine, inputConnection)

            else -> {
                commit(engine, inputConnection, predict = false)
                return false
            }
        }
        return true
    }

    /**
     * Commits the composition when its converted text is picked. A picked candidate is applied
     * first, and a picked prediction is committed on its own.
     */
    fun selectCandidate(candidate: String, inputConnection: InputConnection?) {
        val engine = engine ?: return
        inputConnection ?: return
        if (engine.isComposing) {
            if (candidate == engine.composingText || engine.selectCandidate(candidate)) {
                commit(engine, inputConnection)
            }
        } else if (predictionCursorAdvance != NO_PREDICTIONS) {
            inputConnection.commitText(candidate, 1)
            showPredictions(candidate)
        }
    }

    /** Commits the composition as it is shown, or drops it when there is no [inputConnection]. */
    fun finishComposing(inputConnection: InputConnection?) {
        engine?.let {
            if (it.isComposing && inputConnection != null) {
                inputConnection.commitText(it.commit(), 1)
            }
            it.reset()
        }
        clearCandidates()
    }

    /**
     * Hides predictions unless the cursor only moved over the text that was just committed. A
     * composition stays as it is and is committed wherever the cursor is then.
     */
    fun onSelectionChanged(oldSelStart: Int, newSelStart: Int, newSelEnd: Int) {
        if (!isComposing && predictionCursorAdvance != NO_PREDICTIONS) {
            val advance = newSelStart - oldSelStart
            if (newSelStart != newSelEnd || advance !in 0..predictionCursorAdvance) {
                clearCandidates()
            }
        }
    }

    private fun updateComposition(engine: BopomofoEngine, inputConnection: InputConnection) {
        val overflow = engine.takeOverflow()
        if (overflow.isNotEmpty()) {
            inputConnection.commitText(overflow, 1)
        }
        show(ChineseComposition(engine.composingReadings, engine.composingText, engine.candidates()))
    }

    private fun commit(engine: BopomofoEngine, inputConnection: InputConnection, predict: Boolean = true) {
        val text = engine.commit()
        inputConnection.commitText(text, 1)
        if (predict) {
            showPredictions(text)
        } else {
            clearCandidates()
        }
    }

    private fun showPredictions(committedText: String) {
        val predictions = associatedPhrases?.predict(committedText).orEmpty()
        if (predictions.isEmpty()) {
            clearCandidates()
        } else {
            predictionCursorAdvance = committedText.length
            show(ChineseComposition(candidates = predictions))
        }
    }

    private fun clearCandidates() {
        predictionCursorAdvance = NO_PREDICTIONS
        show(ChineseComposition())
    }

    /** How likely each key is to be typed next, so that likely keys are easier to hit. */
    private val keyProbabilities: Map<Int, Float>?
        get() {
            val engine = engine?.takeIf { isEnabledForField } ?: return null
            val probabilities = syllableModel?.nextSymbolProbabilities(engine.typingReading)
            return probabilities?.takeIf { it.isNotEmpty() }?.mapKeys { it.key.code }
        }

    private fun show(composition: ChineseComposition) {
        showComposition(composition)
        setKeyProbabilities(keyProbabilities)
    }

    companion object {
        private const val TAG = "BopomofoInputHandler"
        private const val NO_PREDICTIONS = -1
    }
}
