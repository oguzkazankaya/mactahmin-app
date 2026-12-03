package com.mactahmin.app.data

import android.content.Context
import com.mactahmin.app.core.DataAssembler
import com.mactahmin.app.core.DataSet
import com.mactahmin.app.core.ISTANBUL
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
    private class Res(val text: String?, val failed: Boolean, val changed: Boolean = false)

    /** [changed]: indirilen dosyalardan en az biri telefondaki kopyadan farklıydı (ya da hiç kopya yoktu). */
    class Loaded(val data: DataSet, val changed: Boolean)

    /**
     * Telefondaki son tam kopyadan anında veri kurar (ağ beklenmez). Daha önce eksiksiz bir indirme yapılmamışsa
     * ya da sezon değiştiyse null döner.
     */
    suspend fun cached(): DataSet? = withContext(Dispatchers.IO) {
        val plan = DataAssembler.plan(LocalDate.now(ISTANBUL))
        val mark = File(dir, COMPLETE)
        if (!mark.isFile || mark.readText().trim() != plan.cur) return@withContext null
        lowPriority { DataAssembler.build(plan, { p -> File(dir, p).takeIf { it.isFile }?.readText() }, offline = false) }
    }

    suspend fun load(force: Boolean): Loaded = withContext(Dispatchers.IO) {
        val plan = DataAssembler.plan(LocalDate.now(ISTANBUL))
        val reqs = DataAssembler.files(plan).map { (path, fresh) ->
            Req(path, when (fresh) { DataAssembler.Fresh.HOURS -> FRESH_MS; DataAssembler.Fresh.DAY -> DAY_MS; DataAssembler.Fresh.NEVER -> null })
        }
        val results: Map<String, Res> = coroutineScope {
            reqs.map { r -> async { r.path to fetch(r, force) } }.awaitAll().toMap()
        }
        val failed = results.values.any { it.failed }
        // eksiksiz indirme: sonraki açılışlarda liste bu kopyadan beklemeden açılır
        if (!failed) runCatching { dir.mkdirs(); File(dir, COMPLETE).writeText(plan.cur) }
        Loaded(lowPriority { DataAssembler.build(plan, { p -> results[p]?.text }, offline = failed) }, results.values.any { it.changed })
    }

    /** Veri deposundaki son güncelleme zamanı (küçük dosya; yeni veri var mı diye bakmak için) */
    suspend fun remoteUpdated(): String? = withContext(Dispatchers.IO) {
        runCatching { download(BASE + "updated.txt")?.text?.trim() }.getOrNull()
    }

    private fun fetch(r: Req, force: Boolean): Res {
        val file = File(dir, r.path)
        val age = System.currentTimeMillis() - file.lastModified()
        val fresh = file.exists() && (r.maxAgeMs == null || (!force && age < r.maxAgeMs))
        if (fresh) return Res(file.readText(), false)
        // veri deposunda henüz olmayan dosya (yeni lig / kupa, başlamamış sezon): her açılışta yeniden istenmesin.
        // Dosyanın tazelik süresi (en fazla bir gün) beklenir; veri deposu güncellendiğinde (force) yeniden istenir,
        // çünkü yeni dosya tam o güncellemeyle gelmiş olabilir.
        val missing = File(dir, r.path + ".404")
        if (!force && !file.exists() && missing.exists()) {
            val window = (r.maxAgeMs ?: DAY_MS).coerceAtMost(DAY_MS)
            if (System.currentTimeMillis() - missing.lastModified() < window) return Res(null, false)
        }
        return try {
            // dosyanın sunucudaki sürüm etiketi (ETag): değişmediyse sunucu içeriği yeniden göndermez (304)
            val tag = File(file.path + ".etag")
            val have = file.exists()
            val got = download(BASE + r.path, if (have) runCatching { tag.readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() } else null)
            if (got === NOT_MODIFIED) {
                file.setLastModified(System.currentTimeMillis())
                return Res(file.readText(), false)
            }
            val text = got?.text
            val old = file.takeIf { it.exists() }?.readText()
            if (text != null) {
                file.parentFile?.mkdirs()
                val tmp = File(file.path + ".tmp")
                tmp.writeText(text)
                tmp.renameTo(file)
                missing.delete()
                runCatching { if (got.etag != null) tag.writeText(got.etag) else tag.delete() }
            } else if (old == null) {
                runCatching { missing.parentFile?.mkdirs(); missing.writeText("") }
            }
            Res(text ?: old, false, changed = text != null && text != old)
        } catch (e: IOException) {
            Res(file.takeIf { it.exists() }?.readText(), true)
        }
    }

    private class Body(val text: String, val etag: String?)

    /** 404 ise null, sunucudaki dosya [etag] ile aynıysa [NOT_MODIFIED] döner. */
    private fun download(url: String, etag: String? = null): Body? {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.setRequestProperty("Cache-Control", "no-cache")
            if (etag != null) c.setRequestProperty("If-None-Match", etag)
            val code = c.responseCode
            if (code == 304 && etag != null) return NOT_MODIFIED
            if (code == 404) return null
            if (code != 200) throw IOException("HTTP $code")
            return Body(c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }, c.getHeaderField("ETag")?.takeIf { it.length in 1..200 })
        } finally {
            c.disconnect()
        }
    }

    companion object {
        const val BASE = "https://raw.githubusercontent.com/oguzkazankaya/mactahmin-data/main/data/"
        private const val FRESH_MS = 3L * 60 * 60 * 1000
        private const val COMPLETE = "complete.txt"
        private const val DAY_MS = 24L * 60 * 60 * 1000
        private val NOT_MODIFIED = Body("", null)
    }
}

/**
 * Ağır hesabı arka plan önceliğinde çalıştırır (ana iş parçacığı, yani animasyon ve kaydırma öncelikli kalsın).
 * İş parçacığının eski önceliği sonra geri verilir.
 */
inline fun <T> lowPriority(block: () -> T): T {
    val tid = android.os.Process.myTid()
    val old = runCatching { android.os.Process.getThreadPriority(tid) }.getOrNull()
    runCatching { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND) }
    try {
        return block()
    } finally {
        if (old != null) runCatching { android.os.Process.setThreadPriority(old) }
    }
}
