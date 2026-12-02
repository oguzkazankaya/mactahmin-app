package com.mactahmin.app.core

/** Basit CSV okuyucu: tırnaklı alanları, BOM'u ve boş satırları destekler. */
object Csv {
    fun parse(text: String): List<Map<String, String>> {
        val rows = parseRows(text.removePrefix("﻿"))
        if (rows.isEmpty()) return emptyList()
        val header = rows[0].map { it.trim().removePrefix("﻿") }
        val out = ArrayList<Map<String, String>>(rows.size)
        for (i in 1 until rows.size) {
            val r = rows[i]
            if (r.all { it.isBlank() }) continue
            val m = HashMap<String, String>(header.size * 2)
            for (j in header.indices) m[header[j]] = if (j < r.size) r[j].trim() else ""
            out.add(m)
        }
        return out
    }

    private fun parseRows(text: String): List<List<String>> {
        val rows = ArrayList<List<String>>()
        var row = ArrayList<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        sb.append('"'); i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    sb.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> { row.add(sb.toString()); sb.setLength(0) }
                    '\n' -> { row.add(sb.toString()); sb.setLength(0); rows.add(row); row = ArrayList() }
                    '\r' -> Unit
                    else -> sb.append(c)
                }
            }
            i++
        }
        if (sb.isNotEmpty() || row.isNotEmpty()) {
            row.add(sb.toString()); rows.add(row)
        }
        return rows
    }
}
