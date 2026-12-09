package org.fossify.keyboard.inputmethods.chinese.core

import android.content.res.AssetManager

/**
 * A Chinese input method: how to load its engine from the assets and where its associated
 * phrases are. Specs are compared by identity, so keep one instance per input method.
 */
class ChineseInputSpec(
    val name: String,
    val associatedPhrasesPath: String,
    /** Names the file the user's picks are kept in, or null when the engine does not learn them. */
    val userDataId: String? = null,
    /** Loads the data and creates the engine, learning picks in the given selections. Called on a background thread. */
    val createEngine: (AssetManager, UserSelections) -> ChineseEngine,
)
