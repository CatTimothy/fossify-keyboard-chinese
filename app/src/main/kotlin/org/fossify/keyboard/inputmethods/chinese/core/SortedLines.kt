package org.fossify.keyboard.inputmethods.chinese.core

/**
 * UTF-8 text whose lines are sorted by the bytes of their first space separated field, the key.
 *
 * Lookups binary search over the line offsets and only decode the line that matches, so large
 * assets can stay in memory as raw bytes.
 */
class SortedLines(private val data: ByteArray) {
    private val lineStarts: IntArray = indexLines(data)

    /** Returns the fields after the key on the line for [key], or null if there is none. */
    fun fieldsFor(key: String): List<String>? {
        val line = findLine(key)
        if (line < 0) {
            return null
        }

        val start = lineStarts[line]
        val end = lineEnd(start)
        return String(data, start, end - start, Charsets.UTF_8).split(' ').drop(1)
    }

    fun hasKey(key: String): Boolean = findLine(key) >= 0

    /** Returns true if any key starts with [prefix]. */
    fun hasPrefix(prefix: String): Boolean {
        val bytes = prefix.toByteArray(Charsets.UTF_8)
        val line = firstLineNotBefore(bytes)
        return line < lineStarts.size && startsWith(lineStarts[line], bytes)
    }

    /**
     * Returns the keys that start with [prefix] and the fields after them, in key order, at most
     * [limit] lines.
     */
    fun linesWithPrefix(prefix: String, limit: Int): List<Pair<String, List<String>>> {
        val bytes = prefix.toByteArray(Charsets.UTF_8)
        val result = ArrayList<Pair<String, List<String>>>()
        var line = firstLineNotBefore(bytes)
        while (line < lineStarts.size && result.size < limit && startsWith(lineStarts[line], bytes)) {
            val start = lineStarts[line]
            val fields = String(data, start, lineEnd(start) - start, Charsets.UTF_8).split(' ')
            result.add(fields[0] to fields.drop(1))
            line++
        }
        return result
    }

    /** The first line whose key is not before [key]. */
    private fun firstLineNotBefore(key: ByteArray): Int {
        var low = 0
        var high = lineStarts.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (compareKey(lineStarts[mid], key) < 0) low = mid + 1 else high = mid
        }
        return low
    }

    private fun startsWith(start: Int, prefix: ByteArray): Boolean {
        for (i in prefix.indices) {
            // The prefix has no spaces or newlines, so this also stops at the end of the key.
            val pos = start + i
            if (pos >= data.size || data[pos] != prefix[i]) {
                return false
            }
        }
        return true
    }

    private fun findLine(keyString: String): Int {
        val key = keyString.toByteArray(Charsets.UTF_8)
        var low = 0
        var high = lineStarts.size - 1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val cmp = compareKey(lineStarts[mid], key)
            when {
                cmp < 0 -> low = mid + 1
                cmp > 0 -> high = mid - 1
                else -> return mid
            }
        }
        return -1
    }

    /** Compares the key of the line starting at [start] with [key], byte by byte. */
    private fun compareKey(start: Int, key: ByteArray): Int {
        var i = 0
        while (true) {
            val pos = start + i
            val lineEnded = pos >= data.size || data[pos] == SPACE || data[pos] == NEWLINE
            val keyEnded = i >= key.size
            when {
                lineEnded && keyEnded -> return 0
                lineEnded -> return -1
                keyEnded -> return 1
            }

            val diff = (data[pos].toInt() and BYTE_MASK) - (key[i].toInt() and BYTE_MASK)
            if (diff != 0) {
                return diff
            }
            i++
        }
    }

    private fun lineEnd(start: Int): Int {
        var pos = start
        while (pos < data.size && data[pos] != NEWLINE) {
            pos++
        }
        return pos
    }

    private companion object {
        const val SPACE = ' '.code.toByte()
        const val NEWLINE = '\n'.code.toByte()
        const val BYTE_MASK = 0xFF

        fun indexLines(data: ByteArray): IntArray {
            var count = 0
            for (i in data.indices) {
                if (data[i] == NEWLINE && i + 1 < data.size) {
                    count++
                }
            }

            val starts = IntArray(if (data.isEmpty()) 0 else count + 1)
            var line = 1
            for (i in data.indices) {
                if (data[i] == NEWLINE && i + 1 < data.size) {
                    starts[line++] = i + 1
                }
            }
            return starts
        }
    }
}
