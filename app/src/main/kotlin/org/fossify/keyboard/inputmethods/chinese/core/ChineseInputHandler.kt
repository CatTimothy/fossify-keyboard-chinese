package org.fossify.keyboard.inputmethods.chinese.core

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.inputmethod.InputConnection
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.keyboard.extensions.safeStorageContext
import org.fossify.keyboard.helpers.MyKeyboard
import java.io.File
import java.io.IOException

/**
 * Connects the [ChineseEngine] of the active [ChineseInputSpec] to the input connection. The
 * composition is not sent to the editor until it is committed: it is reported through
 * [showComposition] to be shown above the keys. After a commit, the candidates are predictions of
 * what may follow, from [AssociatedPhrases]. Picked candidates are kept in [UserSelections], saved
 * on the device, unless [isLearningAllowed] is false.
 */
class ChineseInputHandler(
    private val showComposition: (ChineseComposition) -> Unit,
    private val setKeyProbabilities: (Map<Int, Float>?) -> Unit = {},
) {
    private var engine: ChineseEngine? = null
    private var associatedPhrases: AssociatedPhrases? = null
    private var selections: UserSelections? = null
    private var selectionsFile: File? = null

    /** The input method whose data is loaded or being loaded. */
    private var activeSpec: ChineseInputSpec? = null

    /** How far the cursor may move while predictions are shown, or -1 when none are. */
    private var predictionCursorAdvance = NO_PREDICTIONS

    /** False for fields where conversion should not happen, such as passwords. */
    var isEnabledForField = true
        set(value) {
            field = value
            setKeyProbabilities(keyProbabilities)
        }

    /** False for fields that ask not to learn from what is typed, such as incognito tabs. */
    var isLearningAllowed = true
        set(value) {
            field = value
            selections?.isLearning = value
        }

    /** False to not suggest what may follow committed text. */
    var predictionsEnabled = true

    val isComposing: Boolean
        get() = engine?.isComposing == true

    val isActive: Boolean
        get() = activeSpec != null

    /**
     * Loads the data of [spec] in the background, or frees it when [spec] is null. The previous
     * input method is dropped, so call [finishComposing] first to keep what was typed.
     */
    fun setInputMethod(context: Context, spec: ChineseInputSpec?) {
        if (spec == activeSpec) {
            return
        }

        selectionsFile?.let { selections?.saveInBackground(it) }
        activeSpec = spec
        engine = null
        associatedPhrases = null
        selections = null
        clearCandidates()
        spec ?: return

        val assets = context.applicationContext.assets
        val file = spec.userDataId?.let { UserSelections.file(context.safeStorageContext.filesDir, it) }
        selectionsFile = file
        ensureBackgroundThread {
            val loadedSelections = file?.let { UserSelections.shared(it) } ?: UserSelections()
            loadedSelections.isLearning = false // Until it is handed over on the main thread.
            val loadedEngine = try {
                spec.createEngine(assets, loadedSelections)
            } catch (e: IOException) {
                Log.e(TAG, "Failed to load ${spec.name}", e)
                null
            }

            val associated = try {
                AssociatedPhrases.fromStream(assets.open(spec.associatedPhrasesPath))
            } catch (e: IOException) {
                Log.e(TAG, "Failed to load the associated phrases of ${spec.name}", e)
                null
            }

            Handler(Looper.getMainLooper()).post {
                if (loadedEngine != null && activeSpec == spec) {
                    engine = loadedEngine
                    associatedPhrases = associated
                    selections = loadedSelections.also { it.isLearning = isLearningAllowed }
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
            code > 0 && engine.isInputKey(symbol) -> {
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
            } else {
                updateComposition(engine, inputConnection)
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
        selectionsFile?.let { selections?.saveInBackground(it) }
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

    private fun updateComposition(engine: ChineseEngine, inputConnection: InputConnection) {
        val overflow = engine.takeOverflow()
        if (overflow.isNotEmpty()) {
            inputConnection.commitText(overflow, 1)
        }
        show(ChineseComposition(engine.composingReadings, engine.composingText, engine.candidates()))
    }

    private fun commit(engine: ChineseEngine, inputConnection: InputConnection, predict: Boolean = true) {
        val text = engine.commit()
        inputConnection.commitText(text, 1)
        if (predict) {
            showPredictions(text)
        } else {
            clearCandidates()
        }
    }

    private fun showPredictions(committedText: String) {
        val predictions = associatedPhrases?.takeIf { predictionsEnabled }?.predict(committedText).orEmpty()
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
            return engine.keyProbabilities()?.mapKeys { it.key.code }
        }

    private fun show(composition: ChineseComposition) {
        showComposition(composition)
        setKeyProbabilities(keyProbabilities)
    }

    companion object {
        private const val TAG = "ChineseInputHandler"
        private const val NO_PREDICTIONS = -1
    }
}
