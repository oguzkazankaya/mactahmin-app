package com.mactahmin.app.data

import android.content.Context
import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.DataSet
import com.mactahmin.app.core.ISTANBUL
import com.mactahmin.app.core.Parser
import com.mactahmin.app.core.Seasons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/**
 * Verileri GitHub'daki mactahmin-data deposundan indirir ve telefonda saklar.
 * İnternet yoksa en son indirilen kopya kullanılır.
 */
class DataRepository(context: Context) {
    private val dir = File(context.filesDir, "data")

    /** [maxAgeMs]: önbellekteki kopya bu süreden eskiyse yeniden indirilir (null = hiç eskimez). */
    private class Req(val path: String, val maxAgeMs: Long?)
    private class Res(val text: String?, val failed: Boolean)

    suspend fun load(force: Boolean): DataSet = withContext(Dispatchers.IO) {
        val today = LocalDate.now(ISTANBUL)
        val start = Seasons.startYear(today)
        // lig: son 4 sezon, Avrupa kupaları: son 3 sezon (veri deposunda olan)
        val seasons = (0 until 4).map { Seasons.code(start - it) }
        val euroSeasons = seasons.take(3)
        val cur = seasons[0]

        val reqs = buildList {
            for (s in seasons) for (c in Competition.DOMESTIC) add(Req("$s/${c.code}.csv", if (s == cur) FRESH_MS else null))
            for (s in euroSeasons) for (c in Competition.EURO) add(Req("euro/$s/${c.code}.csv", if (s == cur) FRESH_MS else DAY_MS))
            for (c in Competition.EURO) add(Req("euro/$cur/${c.code}_table.csv", FRESH_MS))
            add(Req("fixtures.csv", FRESH_MS))
            add(Req("updated.txt", FRESH_MS))
        }
        val results: Map<String, Res> = coroutineScope {
            reqs.map { r -> async { r.path to fetch(r, force) } }.awaitAll().toMap()
        }
        fun text(p: String) = results[p]?.text

        val league = Competition.DOMESTIC.associateWith { c ->
            seasons.flatMap { s -> text("$s/${c.code}.csv")?.let { Parser.league(it, s) }.orEmpty() }
        }
        if (league.values.all { it.isEmpty() }) {
            throw IOException("Veriler indirilemedi. İnternet bağlantını kontrol edip tekrar dene.")
        }
        val known = league.values.flatten().flatMap { listOf(it.home, it.away) }.toSet()
        val fixtures = text("fixtures.csv")?.let { Parser.league(it, cur) }.orEmpty()
        val euro = euroSeasons.flatMap { s ->
            Competition.EURO.flatMap { c -> text("euro/$s/${c.code}.csv")?.let { Parser.euro(it, s, known) }.orEmpty() }
        }
        val tables = Competition.EURO.associateWith { c ->
            text("euro/$cur/${c.code}_table.csv")?.let { Parser.euroTable(it, known) }.orEmpty()
        }
        DataSet(
            league = league,
            fixtures = fixtures,
            euro = euro,
            updated = text("updated.txt")?.trim(),
            offline = results.values.any { it.failed },
            euroTables = tables,
        )
    }

    private fun fetch(r: Req, force: Boolean): Res {
        val file = File(dir, r.path)
        val age = System.currentTimeMillis() - file.lastModified()
        val fresh = file.exists() && (r.maxAgeMs == null || (!force && age < r.maxAgeMs))
        if (fresh) return Res(file.readText(), false)
        return try {
            val text = download(BASE + r.path)
            if (text != null) {
                file.parentFile?.mkdirs()
                val tmp = File(file.path + ".tmp")
                tmp.writeText(text)
                tmp.renameTo(file)
            }
            Res(text ?: file.takeIf { it.exists() }?.readText(), false)
        } catch (e: IOException) {
            Res(file.takeIf { it.exists() }?.readText(), true)
        }
    }

    /** 404 ise null döner (ör. henüz oluşmamış sezon dosyası). */
    private fun download(url: String): String? {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.setRequestProperty("Cache-Control", "no-cache")
            val code = c.responseCode
            if (code == 404) return null
            if (code != 200) throw IOException("HTTP $code")
            return c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            c.disconnect()
        }
    }

    companion object {
        const val BASE = "https://raw.githubusercontent.com/oguzkazankaya/mactahmin-data/main/data/"
        private const val FRESH_MS = 3L * 60 * 60 * 1000
        private const val DAY_MS = 24L * 60 * 60 * 1000
    }
}
