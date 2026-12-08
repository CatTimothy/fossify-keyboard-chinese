package org.fossify.keyboard.inputmethods.chinese.core

/** What to show above the keys: the typed readings, their conversion and the candidates. */
data class ChineseComposition(
    val readings: String = "",
    val text: String = "",
    val candidates: List<String> = emptyList(),
)
