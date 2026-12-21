package io.github.cleydyr.auvasa.core

import java.io.Reader

/**
 * Streaming reader for GTFS CSV files (RFC 4180: quoted fields, escaped
 * quotes, CRLF line endings and an optional UTF-8 BOM). Rows are delivered
 * one at a time so large files such as stop_times.txt never have to be held
 * in memory.
 */
class CsvReader(reader: Reader) {
    private val input = reader.buffered()

    /** Header names, trimmed and without BOM. Empty if the file is empty. */
    val header: List<String>
    private val index: Map<String, Int>

    init {
        val first = readRecord()
        header = first?.mapIndexed { i, h -> if (i == 0) h.removePrefix("\uFEFF").trim() else h.trim() }
            ?: emptyList()
        index = header.withIndex().associate { it.value to it.index }
    }

    fun forEachRow(action: (CsvRow) -> Unit) {
        while (true) {
            val values = readRecord() ?: return
            if (values.size == 1 && values[0].isEmpty()) continue // blank line
            action(CsvRow(index, values))
        }
    }

    private fun readRecord(): List<String>? {
        var c = input.read()
        if (c == -1) return null
        val fields = ArrayList<String>()
        val sb = StringBuilder()
        var inQuotes = false
        while (true) {
            if (inQuotes) {
                when (c) {
                    -1 -> { fields.add(sb.toString()); return fields }
                    '"'.code -> {
                        input.mark(1)
                        val next = input.read()
                        if (next == '"'.code) sb.append('"') else { inQuotes = false; if (next != -1) input.reset() }
                    }
                    else -> sb.append(c.toChar())
                }
            } else {
                when (c) {
                    -1, '\n'.code -> { fields.add(sb.toString()); return fields }
                    '\r'.code -> {
                        input.mark(1)
                        if (input.read() != '\n'.code) input.reset()
                        fields.add(sb.toString()); return fields
                    }
                    ','.code -> { fields.add(sb.toString()); sb.setLength(0) }
                    '"'.code -> inQuotes = true
                    else -> sb.append(c.toChar())
                }
            }
            c = input.read()
        }
    }
}

class CsvRow internal constructor(private val index: Map<String, Int>, private val values: List<String>) {
    /** Value of [column], trimmed; null when the column is missing or empty. */
    operator fun get(column: String): String? {
        val i = index[column] ?: return null
        return values.getOrNull(i)?.trim()?.takeIf { it.isNotEmpty() }
    }
}
