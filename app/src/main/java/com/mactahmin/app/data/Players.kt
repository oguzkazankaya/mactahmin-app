package com.mactahmin.app.data

import android.content.Context
import android.util.LruCache
import com.mactahmin.app.core.Competition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate

/** Oyuncunun bir maçı (veri deposundaki data/players/<sezon>/team/<id>.json, "log" satırı). */
class PlayerGame(
    val event: String,
    val date: LocalDate,
    val compCode: String,
    /** maçı oynadığı takım ve rakip (veri kaynağının takım kimlikleri) */
    val team: String,
    val opp: String,
    val home: Boolean,
    val gf: Int,
    val ga: Int,
    val starter: Boolean,
    /** oynadığı dakika (değişiklik / kırmızı kart dakikalarından); bilinmiyorsa null */
    val minutes: Int?,
    val goals: Int,
    val assists: Int,
    val shots: Int,
    val onTarget: Int,
    val yellow: Int,
    val red: Int,
    val saves: Int,
    val conceded: Int,
    /** maç puanı (API-Football, 0-10); kısa süre oynayana ya da eski kayıtta yok */
    val rating: Double? = null,
    /**
     * Ayrıntılı maç istatistikleri (20 alan, bilinmeyen -1): pas, kilit pas, isabetli pas, top kapma, şut engelleme,
     * pas arası, ikili mücadele, kazanılan ikili, çalım denemesi, başarılı çalım, geçilme, maruz kalınan faul,
     * yapılan faul, ofsayt, kazandırdığı / yaptırdığı penaltı, penaltı golü, kaçan, kurtarılan penaltı, kaptan.
     * Eski kayıtta null.
     */
    val detail: IntArray? = null,
) {
    fun d(i: Int): Int? = detail?.getOrNull(i)?.takeIf { it >= 0 }
    val comp: Competition? get() = Competition.entries.firstOrNull { it.code == compCode }
    /** 'W' / 'D' / 'L' */
    val result: Char get() = when { gf > ga -> 'W'; gf == ga -> 'D'; else -> 'L' }
}

class PlayerInfo(
    val id: String,
    val name: String,
    val short: String?,
    /** mevki: G / D / M / F (kaleci, savunma, orta saha, forvet) */
    val pos: String?,
    val no: String?,
    val age: Int?,
    val dob: LocalDate?,
    val heightCm: Int?,
    val weightKg: Int?,
    val nation: String?,
    /** bu sezon takımda oynadı ama artık kadroda değil */
    val left: Boolean,
    /** şu anki takımı (başka takımın kadrosundaysa) */
    val nowTeam: String?,
    /** bu sezonki bütün maçları (bütün takımlarıyla), tarih sırasıyla */
    val games: List<PlayerGame>,
    /** fotoğraf adresi (yalnızca fotoğrafı bilinen oyuncular; yoksa null, istek atılmaz) */
    val photo: String? = null,
    /** doğum yeri ve ülkesi (profil verisi; eski dosyada yok) */
    val birthPlace: String? = null,
    val birthCountry: String? = null,
) {
    val apps get() = games.size
    val starts get() = games.count { it.starter }
    val minutes get() = games.sumOf { it.minutes ?: 0 }
    val goals get() = games.sumOf { it.goals }
    val assists get() = games.sumOf { it.assists }
    val yellow get() = games.sumOf { it.yellow }
    val red get() = games.sumOf { it.red }
    val isKeeper get() = (pos ?: "").uppercase().startsWith("G")

    /** Kadro grubu: 0 kaleci, 1 savunma, 2 orta saha, 3 forvet */
    val group: Int get() {
        val p = (pos ?: "").uppercase()
        return when {
            p.startsWith("G") -> 0
            p == "D" || p.startsWith("CD") || p.endsWith("B") || p.startsWith("SW") -> 1
            // SUB: yalnızca yedekten girdiği maçlardan bilinen oyuncu (mevkii belirsiz): orta sahada gösterilir
            p == "SUB" -> 2
            p == "F" || p.endsWith("CF") || p.startsWith("CF") || p.startsWith("ST") || p == "LW" || p == "RW" ||
                p == "LF" || p == "RF" -> 3
            else -> 2
        }
    }
}

class Squad(val teamId: String, val season: String, val players: List<PlayerInfo>) {
    fun player(id: String) = players.firstOrNull { it.id == id }

    /** Takımın [before] gününden önceki maçlarında oyuncu -> dakika (eskiden yeniye); kadro gücü hesabı için */
    fun recentMinutes(before: LocalDate): List<Map<String, Int>> {
        val byEvent = HashMap<String, Pair<LocalDate, HashMap<String, Int>>>()
        for (p in players) for (g in p.games) {
            if (g.team != teamId || !g.date.isBefore(before)) continue
            byEvent.getOrPut(g.event) { g.date to HashMap() }.second[p.id] = g.minutes ?: 0
        }
        return byEvent.entries.sortedWith(compareBy({ it.value.first }, { it.key })).map { it.value.second }
    }
}

/**
 * Oyuncu fotoğrafları (lisanslı veri kaynağı): görsel önbelleği (disk + bellek) bir kez indirir ve telefonda bir yıl
 * saklar; bulunamayan oyuncu bir yıl boyunca yeniden sorulmaz ([com.mactahmin.app.ui.PhotoMisses]).
 */
object PlayerPhotos {
    fun isPhoto(url: String) = "/football/players/" in url
}

/** Oyuncu arama dizini satırı */
class PlayerHit(val id: String, val name: String, val teamId: String, val pos: String, val key: String)

/**
 * Yarışmanın krallıklarındaki oyuncu (data/players/<sezon>/leaders.csv). [stats]: Shots, OnTarget, KeyPasses,
 * Tackles (top kapma + araya girme), Dribbles, Saves, Yellow, Red; [rating]: ortalama maç puanı (yeterli maçta
 * puan almadıysa 0), [rated]: puan alınan maç. Eski dosyada bu sütunlar yoktur.
 */
class Leader(
    val comp: String, val id: String, val name: String, val teamId: String, val goals: Int, val assists: Int,
    val games: Int, val minutes: Int,
    val stats: Map<String, Int> = emptyMap(), val rating: Double = 0.0, val rated: Int = 0,
) {
    fun stat(key: String) = stats[key] ?: 0

    companion object {
        val EXTRA = listOf("Shots", "OnTarget", "KeyPasses", "Tackles", "Dribbles", "Saves", "Yellow", "Red")
    }
}

/**
 * Oyuncu verisi: takım dosyaları isteğe bağlı indirilir (takım sayfasında kadro, oyuncu sayfası).
 * Önbellek üç katmanlı: bellekte son açılan takımlar (anında), telefonda dosya (internet yoksa da açılır),
 * ağdan tazeleme yalnızca dosya [STALE_MS]'den eskiyse. Veri deposu 3 saatte bir güncellenir.
 */
object Players {
    private const val STALE_MS = 60L * 60 * 1000
    private const val INDEX_STALE_MS = 12L * 60 * 60 * 1000
    private const val LEADERS_STALE_MS = 3L * 60 * 60 * 1000
    private val memory = LruCache<String, Squad>(16)
    private class IndexCache(val season: String, val at: Long, val list: List<PlayerHit>) {
        fun fresh(s: String) = season == s && System.currentTimeMillis() - at < INDEX_STALE_MS
    }
    @Volatile private var indexCache: IndexCache? = null
    private val locks = HashMap<String, Mutex>()

    private fun lock(key: String): Mutex = synchronized(locks) { locks.getOrPut(key) { Mutex() } }
    private fun dir(ctx: Context) = File(ctx.filesDir, "data/players")
    private fun teamPath(season: String, teamId: String) = "players/$season/team/$teamId.json"

    /** Hazır metinden belleğe yükler (ekran görüntüsü testleri için) */
    fun prime(season: String, teamId: String, text: String) {
        memory.put("$season/$teamId", parse(text, teamId, season))
    }

    private val trimmed = java.util.concurrent.atomic.AtomicBoolean(false)

    /**
     * Telefondaki oyuncu önbelleği büyümesin: uygulama açılışında bir kez, eski sezonların dosyaları ve
     * üç haftadır açılmayan takımların dosyaları silinir (açılan takım dosyası tazelenirken yeniden yazılır).
     */
    private fun trim(ctx: Context, season: String) {
        if (!trimmed.compareAndSet(false, true)) return
        runCatching {
            val root = dir(ctx)
            root.listFiles()?.forEach { if (it.isDirectory && it.name != season) it.deleteRecursively() }
            val old = System.currentTimeMillis() - 21L * 24 * 60 * 60 * 1000
            File(root, "$season/team").listFiles()?.forEach { if (it.lastModified() < old) it.delete() }
        }
    }

    /** Bellekteki kopya (ağ ve disk beklenmez); yoksa null */
    fun peek(season: String, teamId: String): Squad? = memory.get("$season/$teamId")

    /**
     * Takım kadrosu. [allowNetwork] false ise yalnızca telefondaki kopya. Dosya yoksa ya da bozuksa,
     * internet de yoksa null.
     */
    suspend fun squad(ctx: Context, season: String, teamId: String, allowNetwork: Boolean = true): Squad? =
        withContext(Dispatchers.IO) {
            val key = "$season/$teamId"
            trim(ctx, season)
            lock(key).withLock {
                val file = File(dir(ctx), "$season/team/$teamId.json")
                val age = if (file.isFile) System.currentTimeMillis() - file.lastModified() else Long.MAX_VALUE
                memory.get(key)?.let { if (!allowNetwork || age < STALE_MS) return@withLock it }
                if (!allowNetwork || age < STALE_MS) {
                    parseFile(file, teamId, season)?.let { memory.put(key, it); return@withLock it }
                    if (!allowNetwork) return@withLock null
                }
                val got = runCatching { fetchTo(DataRepository.BASE + teamPath(season, teamId), file, validate = { t -> runCatching { JSONObject(t) }.isSuccess }) }.getOrNull()
                if (got != null) {
                    // değişmediyse (sunucu "aynı" dedi) bellekteki kopya yeniden ayrıştırılmadan kullanılır
                    if (!got.changed) memory.get(key)?.let { return@withLock it }
                    val sq = lowPriority { runCatching { parse(got.text, teamId, season) }.getOrNull() }
                    if (sq != null) {
                        memory.put(key, sq)
                        return@withLock sq
                    }
                }
                // ağ yok / hata: eski kopya (eskimiş olsa da) gösterilir
                memory.get(key) ?: parseFile(file, teamId, season)?.also { memory.put(key, it) }
            }
        }

    /** Oyuncu arama dizini (bütün takımlar); günde birkaç kez tazelenir */
    suspend fun index(ctx: Context, season: String): List<PlayerHit> = withContext(Dispatchers.IO) {
        // bellekteki kopya da 12 saatte eskir (uygulama günlerce açık kalabilir)
        indexCache?.takeIf { it.fresh(season) }?.let { return@withContext it.list }
        lock("index/$season").withLock {
            indexCache?.takeIf { it.fresh(season) }?.let { return@withLock it.list }
            val file = File(dir(ctx), "$season/index.csv")
            val age = if (file.isFile) System.currentTimeMillis() - file.lastModified() else Long.MAX_VALUE
            var text: String? = null
            var downloaded = false
            if (age >= INDEX_STALE_MS) {
                text = runCatching { fetchTo(DataRepository.BASE + "players/$season/index.csv", file) }.getOrNull()?.text
                downloaded = text != null
            }
            if (text == null) text = runCatching { file.takeIf { it.isFile }?.readText() }.getOrNull()
            val list = text?.let { t -> lowPriority { runCatching { parseIndex(t) }.getOrNull() } }.orEmpty()
            if (list.isNotEmpty()) {
                // dosya yaşına göre eskir; ağdan alınamadıysa eldeki dosyayla bir saat idare edilir, sonra yeniden denenir
                val now = System.currentTimeMillis()
                val at = when {
                    downloaded -> now
                    age < INDEX_STALE_MS -> file.lastModified()
                    else -> now - INDEX_STALE_MS + STALE_MS
                }
                indexCache = IndexCache(season, at, list)
            }
            list.ifEmpty { indexCache?.takeIf { it.season == season }?.list.orEmpty() }
        }
    }

    private class LeaderCache(val season: String, val at: Long, val list: List<Leader>)
    @Volatile private var leaderCache: LeaderCache? = null

    /** Hazır metinden (ekran görüntüsü testleri için) */
    fun primeLeaders(season: String, text: String) {
        leaderCache = LeaderCache(season, System.currentTimeMillis(), parseLeaders(text))
    }

    private fun parseLeaders(t: String): List<Leader> = com.mactahmin.app.core.Csv.parse(t).mapNotNull { r ->
        val id = r["Player"].orEmpty()
        val name = r["Name"].orEmpty()
        if (id.isBlank() || name.isBlank()) null
        else Leader(
            r["Comp"].orEmpty(), id, name, r["Team"].orEmpty(),
            r["Goals"]?.toIntOrNull() ?: 0, r["Assists"]?.toIntOrNull() ?: 0,
            r["Games"]?.toIntOrNull() ?: 0, r["Minutes"]?.toIntOrNull() ?: 0,
            Leader.EXTRA.mapNotNull { k -> r[k]?.toIntOrNull()?.takeIf { it > 0 }?.let { k to it } }.toMap(),
            r["Rating"]?.toDoubleOrNull() ?: 0.0, r["Rated"]?.toIntOrNull() ?: 0,
        )
    }

    /** Gol ve asist krallığı (bütün yarışmalar); veri güncellemesiyle birlikte 3 saatte bir tazelenir */
    suspend fun leaders(ctx: Context, season: String): List<Leader> = withContext(Dispatchers.IO) {
        leaderCache?.takeIf { it.season == season && System.currentTimeMillis() - it.at < LEADERS_STALE_MS }?.let { return@withContext it.list }
        lock("leaders/$season").withLock {
            leaderCache?.takeIf { it.season == season && System.currentTimeMillis() - it.at < LEADERS_STALE_MS }?.let { return@withLock it.list }
            val file = File(dir(ctx), "$season/leaders.csv")
            val fresh = file.isFile && System.currentTimeMillis() - file.lastModified() < LEADERS_STALE_MS
            var text: String? = if (fresh) runCatching { file.readText() }.getOrNull() else null
            var downloaded = false
            if (text == null) {
                text = runCatching { fetchTo(DataRepository.BASE + "players/$season/leaders.csv", file) }.getOrNull()?.text
                downloaded = text != null
            }
            if (text == null) text = runCatching { file.takeIf { it.isFile }?.readText() }.getOrNull()
            val list = text?.let { t ->
                runCatching { parseLeaders(t) }.getOrNull()
            }.orEmpty()
            // ağ yoksa eldeki dosyayla bir saat idare edilir
            if (list.isNotEmpty()) {
                val now = System.currentTimeMillis()
                leaderCache = LeaderCache(season, when { downloaded -> now; fresh -> file.lastModified(); else -> now - LEADERS_STALE_MS + STALE_MS }, list)
            }
            list
        }
    }

    private fun parseFile(file: File, teamId: String, season: String): Squad? =
        if (!file.isFile) null else runCatching { lowPriority { parse(file.readText(), teamId, season) } }.getOrNull()

    private fun parseIndex(text: String): List<PlayerHit> =
        com.mactahmin.app.core.Csv.parse(text).mapNotNull { r ->
            val id = r["Player"].orEmpty()
            val name = r["Name"].orEmpty()
            val team = r["Team"].orEmpty()
            if (id.isBlank() || name.isBlank() || team.isBlank()) null
            else PlayerHit(id, name, team, r["Pos"].orEmpty(), com.mactahmin.app.core.Names.normalize(name))
        }

    private fun parse(text: String, teamId: String, season: String): Squad {
        val js = JSONObject(text)
        val arr = js.optJSONArray("players") ?: JSONArray()
        val players = ArrayList<PlayerInfo>(arr.length())
        for (i in 0 until arr.length()) {
            val p = arr.optJSONObject(i) ?: continue
            val id = p.optString("id")
            val name = p.optString("name")
            if (id.isBlank() || name.isBlank()) continue
            val log = p.optJSONArray("log") ?: JSONArray()
            val games = ArrayList<PlayerGame>(log.length())
            for (j in 0 until log.length()) {
                val g = log.optJSONArray(j) ?: continue
                if (g.length() < 18) continue
                val date = runCatching { LocalDate.parse(g.optString(1)) }.getOrNull() ?: continue
                games += PlayerGame(
                    event = g.optString(0), date = date, compCode = g.optString(2),
                    team = g.optString(3), opp = g.optString(4), home = g.optString(5) == "H",
                    gf = g.optInt(6), ga = g.optInt(7), starter = g.optInt(8) == 1,
                    minutes = if (g.isNull(9)) null else g.optInt(9).takeIf { it in 1..130 },
                    goals = g.optInt(10), assists = g.optInt(11), shots = g.optInt(12), onTarget = g.optInt(13),
                    yellow = g.optInt(14), red = g.optInt(15), saves = g.optInt(16), conceded = g.optInt(17),
                    rating = if (g.length() > 18 && !g.isNull(18)) g.optDouble(18).takeIf { it > 0 && it <= 10 } else null,
                    detail = g.optJSONArray(19)?.let { d -> IntArray(20) { k -> if (k < d.length() && !d.isNull(k)) d.optDouble(k).toInt() else -1 } },
                )
            }
            games.sortWith(compareBy({ it.date }, { it.event }))
            fun str(k: String) = if (p.isNull(k)) null else p.optString(k).takeIf { it.isNotBlank() }
            fun int(k: String) = if (p.isNull(k)) null else p.optInt(k).takeIf { it > 0 }
            players += PlayerInfo(
                id = id, name = name, short = str("short"), pos = str("pos"), no = str("no"),
                age = int("age"), dob = str("dob")?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                heightCm = int("h")?.takeIf { it in 140..220 }, weightKg = int("w")?.takeIf { it in 40..130 },
                nation = str("nat"), left = p.optBoolean("left"), nowTeam = str("now"), games = games,
                photo = photoOf(id, p.opt("ph")),
                birthPlace = str("bp"), birthCountry = str("bc"),
            )
        }
        return Squad(teamId, season, players)
    }

    /** "ph": lisanslı kaynağın fotoğraf adresi (yoksa fotoğraf gösterilmez) */
    @Suppress("UNUSED_PARAMETER")
    private fun photoOf(id: String, ph: Any?): String? =
        (ph as? String)?.takeIf { it.startsWith("https://media.api-sports.io/") }

    internal class Got(val text: String, val changed: Boolean)

    /**
     * [url]'yi [file]'a indirir. Dosyanın sunucudaki sürüm etiketi (ETag) saklanır; dosya değişmediyse sunucu
     * içeriği yeniden göndermez (304) ve telefondaki kopya kullanılır. 404 ise null; diğer hatalarda IOException.
     * [validate] false dönerse (bozuk içerik) dosya yazılmaz.
     */
    internal fun fetchTo(url: String, file: File, validate: (String) -> Boolean = { true }): Got? {
        val tag = File(file.path + ".etag")
        val etag = if (file.isFile) runCatching { tag.readText().trim() }.getOrNull()?.takeIf { it.isNotEmpty() } else null
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.setRequestProperty("Cache-Control", "no-cache")
            if (etag != null) c.setRequestProperty("If-None-Match", etag)
            val code = c.responseCode
            if (code == 304 && etag != null) {
                val old = runCatching { file.readText() }.getOrNull()
                if (old != null) {
                    file.setLastModified(System.currentTimeMillis())
                    return Got(old, false)
                }
                // dosya okunamadı: etiket olmadan baştan istenir
                tag.delete()
                return fetchTo(url, file, validate)
            }
            if (code == 404) return null
            if (code != 200) throw IOException("HTTP $code")
            val text = c.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
            if (validate(text)) {
                runCatching {
                    file.parentFile?.mkdirs()
                    val tmp = File(file.path + ".tmp")
                    tmp.writeText(text)
                    if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
                    val newTag = c.getHeaderField("ETag")?.takeIf { it.length in 1..200 }
                    if (newTag != null) tag.writeText(newTag) else tag.delete()
                }
            }
            return Got(text, true)
        } finally {
            c.disconnect()
        }
    }
}

/**
 * Form puanı: son [n] puanlı maçın maç puanı ortalaması (oynadığı dakikayla ağırlıklı; 30 dakikadan az oynanan
 * maç yarım ağırlıkla). En az 2 puanlı maç yoksa null.
 */
fun formOf(games: List<PlayerGame>, n: Int = 5): Double? {
    val rated = games.filter { it.rating != null }.takeLast(n)
    if (rated.size < 2) return null
    var s = 0.0; var w = 0.0
    for (g in rated) {
        val wt = ((g.minutes ?: 45).coerceIn(1, 90) / 90.0).coerceAtLeast(0.5)
        s += g.rating!! * wt; w += wt
    }
    return if (w > 0) s / w else null
}

/** Kadro ekranı: oyuncuların [before] gününe kadarki sezon puanı ortalaması (bütün takımlarıyla; puanlı maçı olanlar) */
fun Squad.seasonRatings(before: LocalDate): Map<String, Double> {
    val out = HashMap<String, Double>()
    for (p in players) {
        val r = p.games.filter { it.date.isBefore(before) }.mapNotNull { it.rating }
        if (r.isNotEmpty()) out[p.id] = r.average()
    }
    return out
}

/** Kadro ekranı: takımın [day] günü oynadığı maçtaki oyuncu puanları (veri güncellemesine girmiş bitmiş maç) */
fun Squad.matchRatings(day: LocalDate): Map<String, Double> {
    val out = HashMap<String, Double>()
    // tarih kaynaklar arasında saat dilimi yüzünden bir gün kayabilir: en yakın (±1 gün) maç
    for (p in players) p.games.filter { it.team == teamId && kotlin.math.abs(it.date.toEpochDay() - day.toEpochDay()) <= 1 }
        .minByOrNull { kotlin.math.abs(it.date.toEpochDay() - day.toEpochDay()) }?.rating?.let { out[p.id] = it }
    return out
}
