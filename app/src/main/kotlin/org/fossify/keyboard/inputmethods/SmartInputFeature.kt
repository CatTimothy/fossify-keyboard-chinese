package org.fossify.keyboard.inputmethods

import androidx.annotation.StringRes
import org.fossify.keyboard.R
import org.fossify.keyboard.helpers.ENGLISH_LANGUAGES
import org.fossify.keyboard.helpers.SMART_INPUT_AUTOCORRECT_OFF
import org.fossify.keyboard.helpers.SMART_INPUT_LEARNING_OFF
import org.fossify.keyboard.helpers.SMART_INPUT_PREDICTIONS_OFF
import org.fossify.keyboard.inputmethods.chinese.ChineseInputMethods

/**
 * A smart input feature that can be turned on or off per keyboard language. [offKey] is the setting
 * holding the languages it is turned off for, so that it is on for newly added languages.
 */
enum class SmartInputFeature(@StringRes val title: Int, val offKey: String) {
    /** Next English words, and phrases likely to follow committed Chinese text. */
    PREDICTIONS(R.string.predictive_text, SMART_INPUT_PREDICTIONS_OFF) {
        override fun supports(language: Int) =
            language in ENGLISH_LANGUAGES || ChineseInputMethods.forLanguage(language) != null
    },

    /** Correcting misspelled English words when a space or punctuation is typed. */
    AUTOCORRECT(R.string.autocorrect, SMART_INPUT_AUTOCORRECT_OFF) {
        override fun supports(language: Int) = language in ENGLISH_LANGUAGES
    },

    /** Remembering picked Chinese candidates and the English words typed. */
    LEARNING(R.string.personalized_learning, SMART_INPUT_LEARNING_OFF) {
        override fun supports(language: Int) =
            language in ENGLISH_LANGUAGES || ChineseInputMethods.forLanguage(language)?.userDataId != null
    };

    abstract fun supports(language: Int): Boolean
}
