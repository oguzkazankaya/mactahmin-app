package com.mactahmin.app.core

/** Basit CSV okuyucu: tırnaklı alanları, BOM'u ve boş satırları destekler. */
object Csv {
    /**
     * [keep] verilirse yalnızca bu sütunlar okunur (diğer hücrelerin metni hiç kurulmaz). Lig dosyalarında 130'dan fazla
     * sütun var, uygulama ~30'unu kullanıyor: telefonda açılıştaki veri okumanın çoğu bu gereksiz hücrelere gidiyordu.
     */
    fun parse(text: String, keep: Set<String>? = null): List<Map<String, String>> {
        val rd = Reader(text.removePrefix("﻿"))
        val header = rd.row(null)?.map { it.orEmpty().trim().removePrefix("﻿") } ?: return emptyList()
        val want = keep?.let { k -> BooleanArray(header.size) { header[it] in k } }
        val cols = header.indices.filter { want == null || want[it] }
        val out = ArrayList<Map<String, String>>()
        while (true) {
            val r = rd.row(want) ?: break
            if (r.all { it.isNullOrBlank() }) continue
            val m = HashMap<String, String>(cols.size * 2)
            for (j in cols) m[header[j]] = if (j < r.size) clean(r[j]) else ""
            out.add(m)
        }
        return out
    }

    /** baştaki / sondaki boşluklar (çoğu hücrede yok: o zaman kopya yapılmaz) */
    private fun clean(f: String?): String {
        if (f.isNullOrEmpty()) return ""
        return if (f[0] > ' ' && f[f.length - 1] > ' ') f else f.trim()
    }

    private class Reader(val t: String) {
        var i = 0
        private val sb = StringBuilder()

        /** sonraki tırnak işaretinin yeri (yoksa metin uzunluğu) */
        private var nextQuote = -1

        /** Bir satır okur; [want] verilirse istenmeyen sütunlar null kalır. Dosya bittiyse null. */
        fun row(want: BooleanArray?): List<String?>? {
            if (i >= t.length) return null
            val row = ArrayList<String?>(want?.size ?: 16)
            // hızlı yol: tırnaksız satır alan alan indexOf ile bölünür (karakter karakter kopyalama yok)
            var end = t.indexOf('\n', i)
            if (end < 0) end = t.length
            if (nextQuote < i) nextQuote = t.indexOf('"', i).let { if (it < 0) t.length else it }
            if (nextQuote >= end) {
                var pos = i
                var col = 0
                while (true) {
                    var comma = t.indexOf(',', pos)
                    if (comma < 0 || comma > end) comma = end
                    if (want == null || (col < want.size && want[col])) {
                        val f = t.substring(pos, comma)
                        row.add(if (f.indexOf('\r') >= 0) f.replace("\r", "") else f)
                    } else {
                        row.add(null)
                    }
                    if (comma >= end) break
                    pos = comma + 1
                    col++
                }
                i = end + 1
                return row
            }
            sb.setLength(0)
            var inQuotes = false
            var col = 0
            var keep = want == null || (col < want.size && want[col])
            while (i < t.length) {
                val c = t[i]
                if (inQuotes) {
                    if (c == '"') {
                        if (i + 1 < t.length && t[i + 1] == '"') {
                            if (keep) sb.append('"'); i++
                        } else {
                            inQuotes = false
                        }
                    } else if (keep) {
                        sb.append(c)
                    }
                } else {
                    when (c) {
                        '"' -> inQuotes = true
                        ',' -> {
                            row.add(if (keep) sb.toString() else null); sb.setLength(0)
                            col++; keep = want == null || (col < want.size && want[col])
                        }
                        '\n' -> { i++; row.add(if (keep) sb.toString() else null); return row }
                        '\r' -> Unit
                        else -> if (keep) sb.append(c)
                    }
                }
                i++
            }
            row.add(if (keep) sb.toString() else null)
            return row
        }
    }
}
