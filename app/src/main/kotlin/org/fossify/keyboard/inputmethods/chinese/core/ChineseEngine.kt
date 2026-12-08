package org.fossify.keyboard.inputmethods.chinese.core

/**
 * Converts typed keys into Chinese text for one input method. The cursor always stays at the end
 * of the composition, and nothing reaches the editor until [commit] or [takeOverflow].
 */
interface ChineseEngine {
    val isComposing: Boolean

    /** The text to show as composing, e.g. the converted phrases followed by what is being typed. */
    val composingText: String

    /** What was typed, e.g. "ㄋㄧˇ ㄏㄠˇ", "ni hao" or "人弓火". */
    val composingReadings: String

    /** Returns true if [key] is typed into the composition rather than handled by the keyboard. */
    fun isInputKey(key: Char): Boolean

    /** Handles a key for which [isInputKey] is true. Returns false if it was ignored. */
    fun onKey(key: Char): Boolean

    /** Handles the space key while composing. Returns false if the caller should commit instead. */
    fun onSpace(): Boolean

    /** Deletes the last typed key. Returns false when there is nothing left to delete. */
    fun onBackspace(): Boolean

    /** Candidates to pick from for the current composition. */
    fun candidates(): List<String>

    /**
     * Applies a picked candidate. Returns true if the composition should then be committed as
     * shown by [composingText].
     */
    fun selectCandidate(value: String): Boolean

    /** Returns the composing text and clears the composition. */
    fun commit(): String

    /** Returns and clears text that has to be committed after the last key, if any. */
    fun takeOverflow(): String

    fun reset()

    /** How likely each key is to be typed next, or null to leave the keys as they are. */
    fun keyProbabilities(): Map<Char, Float>? = null
}
