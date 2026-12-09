package org.fossify.keyboard.inputmethods.chinese.core

import android.util.Log
import org.fossify.commons.helpers.ensureBackgroundThread
import java.io.File
import java.io.IOException
import kotlin.math.pow

/**
 * Remembers which value the user picked for a reading, kept on the device. A pick counts less as
 * it gets older, halving every [HALF_LIFE_MS], and is forgotten once it counts for too little, so
 * a candidate picked once does not stay first forever.
 */
class UserSelections(private val clock: () -> Long = System::currentTimeMillis) {
    private class Pick(var weight: Double, var time: Long)

    /** reading -> value -> pick, least recently picked reading first. */
    private val picks = object : LinkedHashMap<String, HashMap<String, Pick>>(INITIAL_CAPACITY, LOAD_FACTOR, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, HashMap<String, Pick>>?) =
            size > MAX_READINGS
    }

    var isDirty = false
        private set

    /** False to stop learning, e.g. in incognito fields. What was learned is still used. */
    var isLearning = true

    fun learn(reading: String, value: String) {
        if (!isLearning) {
            return
        }
        val now = clock()
        val pick = picks.getOrPut(reading) { HashMap() }.getOrPut(value) { Pick(0.0, now) }
        pick.weight = decayed(pick, now) + 1.0
        pick.time = now
        isDirty = true
    }

    /** The values picked for [reading] that still count, most picked first. */
    fun preferred(reading: String): List<String> {
        val values = picks[reading] ?: return emptyList()
        val now = clock()
        return values.map { (value, pick) -> value to decayed(pick, now) }
            .filter { it.second >= MIN_WEIGHT }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    /** The (reading, value) pairs that still count, by reading. */
    val entries: List<Pair<String, String>>
        get() {
            val now = clock()
            return picks.entries.sortedBy { it.key }.flatMap { (reading, values) ->
                values.filterValues { decayed(it, now) >= MIN_WEIGHT }.keys.sorted().map { reading to it }
            }
        }

    fun forget(reading: String, value: String) {
        val values = picks[reading] ?: return
        values.remove(value)
        if (values.isEmpty()) {
            picks.remove(reading)
        }
        isDirty = true
    }

    fun clear() {
        picks.clear()
        isDirty = true
    }

    /** The picks as text for [load], marking them saved. Call on the thread that changes them. */
    fun serialize(): String {
        isDirty = false
        val now = clock()
        return buildList {
            picks.forEach { (reading, values) ->
                values.forEach { (value, pick) ->
                    if (decayed(pick, now) >= MIN_WEIGHT) {
                        add("$reading\t$value\t${pick.weight}\t${pick.time}")
                    }
                }
            }
        }.joinToString("\n")
    }

    /** Writes the picks to [file] off the main thread, if anything was learned since they were saved. */
    fun saveInBackground(file: File) {
        if (isDirty) {
            val text = serialize()
            ensureBackgroundThread { write(text, file) }
        }
    }

    private fun decayed(pick: Pick, now: Long): Double =
        pick.weight * HALF.pow((now - pick.time).coerceAtLeast(0L).toDouble() / HALF_LIFE_MS)

    companion object {
        private const val MAX_READINGS = 2000
        private const val MIN_WEIGHT = 0.25
        private const val HALF = 0.5
        private const val HALF_LIFE_MS = 14L * 24 * 60 * 60 * 1000
        private const val INITIAL_CAPACITY = 16
        private const val LOAD_FACTOR = 0.75f
        private const val FIELDS = 4
        private const val TAG = "UserSelections"
        private val shared = HashMap<String, UserSelections>()

        /** The file holding the picks of the input method with user data [id]. */
        fun file(filesDir: File, id: String) = File(filesDir, "chinese_selections_$id.txt")

        /** The picks saved in [file], read once and shared by the keyboard and the settings. */
        @Synchronized
        fun shared(file: File): UserSelections = shared.getOrPut(file.path) { read(file) }

        /** Reads the picks saved in [file], or none when it cannot be read. */
        fun read(file: File): UserSelections = try {
            if (file.exists()) load(file.readText()) else UserSelections()
        } catch (e: IOException) {
            Log.e(TAG, "Failed to load the picked candidates", e)
            UserSelections()
        }

        /** Saves [text] from [serialize] to [file], replacing it at once. */
        fun write(text: String, file: File) {
            try {
                val temp = File(file.path + ".tmp")
                temp.writeText(text)
                temp.renameTo(file)
            } catch (e: IOException) {
                Log.e(TAG, "Failed to save the picked candidates", e)
            }
        }

        fun load(text: String, clock: () -> Long = System::currentTimeMillis): UserSelections {
            val selections = UserSelections(clock)
            text.lineSequence().forEach { line ->
                val parts = line.split('\t')
                val weight = parts.getOrNull(2)?.toDoubleOrNull()
                val time = parts.getOrNull(FIELDS - 1)?.toLongOrNull()
                if (parts.size == FIELDS && weight != null && time != null) {
                    selections.picks.getOrPut(parts[0]) { HashMap() }[parts[1]] = Pick(weight, time)
                }
            }
            return selections
        }
    }
}

/**
 * Ranks the values the user picked for a reading above the others, just above the top one, so
 * that they win for that reading without outweighing longer phrases in the walk.
 */
class UserSelectionLanguageModel(
    private val base: LanguageModel,
    private val selections: UserSelections,
) : LanguageModel {
    override fun getUnigrams(reading: String): List<Unigram> {
        val unigrams = base.getUnigrams(reading)
        val preferred = selections.preferred(reading)
        if (preferred.isEmpty() || unigrams.isEmpty()) {
            return unigrams
        }

        val top = unigrams.maxOf { it.score }
        val boosted = preferred.withIndex().associate { (rank, value) ->
            value to top + BOOST * (preferred.size - rank)
        }
        return unigrams.map { unigram -> boosted[unigram.value]?.let { Unigram(unigram.value, it) } ?: unigram }
    }

    override fun hasUnigrams(reading: String): Boolean = base.hasUnigrams(reading)

    companion object {
        private const val BOOST = 0.01
    }
}
