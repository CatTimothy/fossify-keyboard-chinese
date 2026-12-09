package org.fossify.keyboard.activities

import android.os.Bundle
import org.fossify.commons.dialogs.ConfirmationDialog
import org.fossify.commons.extensions.beVisibleIf
import org.fossify.commons.extensions.getProperPrimaryColor
import org.fossify.commons.extensions.getProperTextColor
import org.fossify.commons.extensions.updateTextColors
import org.fossify.commons.extensions.viewBinding
import org.fossify.commons.helpers.NavigationIcon
import org.fossify.commons.helpers.ensureBackgroundThread
import org.fossify.keyboard.R
import org.fossify.keyboard.adapters.LearnedDataAdapter
import org.fossify.keyboard.adapters.LearnedItem
import org.fossify.keyboard.databinding.ActivityLearnedDataBinding
import org.fossify.keyboard.extensions.getKeyboardLanguageText
import org.fossify.keyboard.extensions.safeStorageContext
import org.fossify.keyboard.inputmethods.chinese.ChineseInputMethods
import org.fossify.keyboard.inputmethods.chinese.core.UserSelections
import org.fossify.keyboard.inputmethods.english.EnglishUserHistory
import java.io.File

/** Shows what the keyboard learned from what the user typed, and lets the user delete it. */
class LearnedDataActivity : SimpleActivity() {
    private val binding by viewBinding(ActivityLearnedDataBinding::inflate)
    private lateinit var adapter: LearnedDataAdapter
    private var chinese: List<Triple<Int, File, UserSelections>> = emptyList()
    private var english: Pair<File, EnglishUserHistory>? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(binding.root)
        binding.apply {
            setupEdgeToEdge(padBottomSystem = listOf(learnedDataList))
            setupMaterialScrollListener(learnedDataList, learnedDataAppbar)
            learnedDataToolbar.setOnMenuItemClickListener { item ->
                if (item.itemId == R.id.remove_all) {
                    confirmDeletion { clearAll() }
                }
                true
            }
        }
        adapter = LearnedDataAdapter(getProperTextColor(), getProperPrimaryColor()) { entry ->
            confirmDeletion {
                entry.delete()
                refresh()
            }
        }
        binding.learnedDataList.adapter = adapter
        load()
    }

    override fun onResume() {
        super.onResume()
        setupTopAppBar(binding.learnedDataAppbar, NavigationIcon.Arrow)
        updateTextColors(binding.learnedDataHolder)
    }

    private fun load() {
        val dir = safeStorageContext.filesDir
        ensureBackgroundThread {
            val loadedChinese = ChineseInputMethods.learningLanguages.map { (id, language) ->
                val file = UserSelections.file(dir, id)
                Triple(language, file, UserSelections.shared(file))
            }.sortedBy { getKeyboardLanguageText(it.first) }
            val englishFile = File(dir, EnglishUserHistory.FILE_NAME)
            val loadedEnglish = englishFile to EnglishUserHistory.shared(englishFile)
            runOnUiThread {
                chinese = loadedChinese
                english = loadedEnglish
                refresh()
            }
        }
    }

    private fun refresh() {
        val items = buildList {
            chinese.forEach { (language, file, selections) ->
                val entries = selections.entries
                if (entries.isNotEmpty()) {
                    add(LearnedItem.Header(getKeyboardLanguageText(language)))
                    entries.forEach { (reading, value) ->
                        add(
                            LearnedItem.Entry(value, reading) {
                                forget(selections, file) { it.forget(reading, value) }
                            }
                        )
                    }
                }
            }
            english?.let { (file, history) -> addEnglish(file, history) }
        }
        adapter.items = items
        binding.learnedDataPlaceholder.beVisibleIf(items.isEmpty())
    }

    private fun MutableList<LearnedItem>.addEnglish(file: File, history: EnglishUserHistory) {
        val words = history.words
        if (words.isNotEmpty()) {
            add(LearnedItem.Header(getString(R.string.learned_english_words)))
            words.forEach { word -> add(LearnedItem.Entry(word, "") { forget(history, file) { it.forgetWord(word) } }) }
        }
        val pairs = history.pairs
        if (pairs.isNotEmpty()) {
            add(LearnedItem.Header(getString(R.string.learned_english_pairs)))
            pairs.forEach { (previous, next, count) ->
                add(
                    LearnedItem.Entry("$previous $next", "×$count") {
                        forget(history, file) { it.forgetPair(previous, next) }
                    }
                )
            }
        }
    }

    private fun forget(selections: UserSelections, file: File, change: (UserSelections) -> Unit) {
        change(selections)
        selections.saveInBackground(file)
    }

    private fun forget(history: EnglishUserHistory, file: File, change: (EnglishUserHistory) -> Unit) {
        change(history)
        val text = history.serialize()
        ensureBackgroundThread { EnglishUserHistory.write(text, file) }
    }

    private fun confirmDeletion(callback: () -> Unit) {
        ConfirmationDialog(this, messageId = R.string.proceed_with_deletion, callback = callback)
    }

    private fun clearAll() {
        chinese.forEach { (_, file, selections) -> forget(selections, file) { it.clear() } }
        english?.let { (file, history) -> forget(history, file) { it.clear() } }
        refresh()
    }
}
