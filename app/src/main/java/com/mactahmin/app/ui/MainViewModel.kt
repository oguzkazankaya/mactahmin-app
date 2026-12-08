package com.mactahmin.app.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.ISTANBUL
import com.mactahmin.app.core.LiveMatcher
import com.mactahmin.app.core.LiveSim
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.data.DataRepository
import com.mactahmin.app.data.LiveService
import com.mactahmin.app.data.UpdateInfo
import com.mactahmin.app.data.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Canlı maçta yakalanan gol: ne zaman ve hangi taraf attı. */
data class GoalEvent(val at: Long, val homeScored: Boolean)

/** Canlı maçta yakalanan yeni kartlar: ne zaman ve her kart için kırmızı mı (true) sarı mı (false). */
data class CardFlash(val at: Long, val reds: List<Boolean>)

/** Skor kartlarındaki büyük yazılı efektin türü: gol, kırmızı kart, penaltı kararı */
enum class FxKind { GOAL, RED, PENALTY, MISSED, CANCELLED, GOAL_CANCELLED }

/** Canlı maçta kırmızı kart ya da penaltı kararı (skor kartlarında efekt; alttan çıkan tabela yalnızca gol için) */
data class MatchAlert(val at: Long, val home: Boolean, val kind: FxKind)

sealed interface UiState {
    data object Loading : UiState
    data class Error(val message: String) : UiState
    class Ready(val engine: Engine) : UiState
}

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = DataRepository(app)
    private val updater = Updater(app)

    val currentVersion: String get() = updater.currentVersion

    /** Favori maçlar (Match / Analysis anahtarı): girişliyken hesaptakiler, girişsizken telefondakiler */
    var favorites by mutableStateOf<Set<String>>(emptySet())
        private set

    /**
     * Telefondaki favori maçlar (üyelik gerekmez): anahtar -> canlı veri kimliği ("a<kimlik>", bilinmiyorsa null).
     * Girişte hesaba yazılıp boşaltılır; çıkışta hesaptaki yaklaşan favoriler buraya kopyalanır (telefonda kalır).
     */
    // prefs sınıfın aşağısında tanımlı (henüz kurulmadı): ayar dosyası doğrudan okunur
    private var localFavs: Map<String, String?> = app.getSharedPreferences("ayarlar", android.content.Context.MODE_PRIVATE).getStringSet("fav_maclar", emptySet())!!.associate {
        val i = it.indexOf('\t')
        if (i < 0) it to null else it.substring(0, i) to it.substring(i + 1).ifEmpty { null }
    }

    private fun saveLocalFavs() {
        prefs.edit().putStringSet("fav_maclar", localFavs.map { (k, v) -> if (v == null) k else "$k\t$v" }.toSet()).apply()
    }

    /** Son okunan hesap favorileri (çıkışta telefona kopyalanır) */
    private var serverFavs: Map<String, String?> = emptyMap()
    private var favFromServer = false

    fun loadFavorites() {
        // takip eşitlemesi favoriler sunucudan gelene kadar bekler (eski liste yeni eklenen maçı ezmesin);
        // girişten sonra beklemeden yeniden bakılır
        favLoaded = false
        lastFollowSync = 0L
        if (com.mactahmin.app.data.Forum.session == null) {
            // çıkış: hesaptaki yaklaşan favoriler telefonda kalır (bildirimleri de)
            if (favFromServer) {
                val from = java.time.LocalDate.now(ISTANBUL).minusDays(1).toString()
                localFavs = localFavs + favorites.filter { it.split('|').getOrNull(1).orEmpty() >= from }.associateWith { serverFavs[it] }
                saveLocalFavs()
                favFromServer = false
            }
            favorites = localFavs.keys
            favLoaded = true
            com.mactahmin.app.data.Push.syncTopics(topicIds(localFavs), followedTopicIds())
            return
        }
        // girişte hesabın favori ligleri ve teması hemen alınır (ya da bu telefondakiler hesaba yazılır)
        pushAccountPrefs()
        viewModelScope.launch {
            runCatching { com.mactahmin.app.data.Forum.favoriteKeys() }.getOrNull()?.let { map ->
                // yazılması süren değişiklikler sunucudaki eski hâlle ezilmesin
                val pending = favSeq.keys.filter { it in favBusy }.toSet()
                favorites = (map.keys - pending) + favorites.filter { it in pending }
                serverFavs = map
                favFromServer = true
                // API maç kimliği (a<kimlik>) olmayanlar (eski sürümlerden kalan ya da boş) yeniden eşlenir
                favNoFx = map.filterValues { it == null || !it.startsWith("a") }.keys
                favKeysChecked = false
                favLoaded = true
                loadFollowedFromServer()
                com.mactahmin.app.data.Push.syncTopics(topicIds(map), followedTopicIds())
            }
        }
    }

    /** Bildirim konuları: oynanmamış ya da dün / bugün oynanan favori maçların canlı veri kimlikleri */
    private fun topicIds(map: Map<String, String?>): List<String> {
        val from = java.time.LocalDate.now(ISTANBUL).minusDays(1).toString()
        return map.filter { (k, v) -> v != null && v.startsWith("a") && k.split('|').getOrNull(1).orEmpty() >= from }.values.filterNotNull()
    }

    private var topicJob: kotlinx.coroutines.Job? = null

    /** Favori değişince (art arda dokunuşlar tek seferde) bildirim konuları sunucudaki listeye göre eşitlenir */
    private fun syncTopicsSoon() {
        topicJob?.cancel()
        if (com.mactahmin.app.data.Forum.session == null) {
            topicJob = viewModelScope.launch {
                kotlinx.coroutines.delay(2_000)
                com.mactahmin.app.data.Push.syncTopics(topicIds(localFavs), followedTopicIds())
            }
            return
        }
        topicJob = viewModelScope.launch {
            kotlinx.coroutines.delay(2_000)
            val map = runCatching { com.mactahmin.app.data.Forum.favoriteKeys() }.getOrNull() ?: return@launch
            serverFavs = map
            com.mactahmin.app.data.Push.syncTopics(topicIds(map), followedTopicIds())
        }
    }

    /** Favoriler bu oturumda sunucudan alındı mı */
    private var favLoaded = false

    /** Her favori anahtarı için son dokunuşun sırası ve yazılması süren anahtarlar */
    private val favSeq = mutableMapOf<String, Int>()
    private val favBusy = mutableSetOf<String>()
    private val favLock = kotlinx.coroutines.sync.Mutex()
    private var favKeysChecked = false
    /** Favori anahtarlarının yeni takvime taşınması sürüyor mu (favori takım eşitlemesi bunu bekler) */
    private var favKeysJob: kotlinx.coroutines.Job? = null

    /** Açılışta telefondaki kayıtlı veriden kurulan motor (yeni veri gelene ya da değişmediği anlaşılana kadar) */
    private var cachedEngine: Engine? = null

    /**
     * Takvimde artık bulunmayan favori anahtarlarını (maç ertelendi ya da tarihi kesinleşti) aynı maçın
     * yeni anahtarına taşır; böylece yıldız ve Favoriler bölümü maçı kaybetmez.
     */
    fun fixFavoriteKeys(engine: Engine) {
        // telefondaki eski kopyadan kurulmuş takvime göre favori taşınmaz (yeni veri gelince bakılır)
        if (engine === cachedEngine) return
        if (favKeysChecked || favorites.isEmpty()) return
        favKeysChecked = true
        favKeysJob = viewModelScope.launch {
            // ana iş parçacığında anlık kopya: arka planda okunurken değişmesin
            val favNow = favorites.toList()
            val busyNow = favBusy.toSet()
            val moves = withContext(Dispatchers.Default) {
                val all = engine.calendar.values.flatten()
                val keys = all.mapTo(HashSet()) { it.key }
                favNow.filter { it !in keys && it !in busyNow }.mapNotNull { old ->
                    val p = old.split('|')
                    if (p.size != 4) return@mapNotNull null
                    val d = runCatching { java.time.LocalDate.parse(p[1]) }.getOrNull() ?: return@mapNotNull null
                    all.filter { it.comp.code == p[0] && it.home == p[2] && it.away == p[3] && kotlin.math.abs(it.date.toEpochDay() - d.toEpochDay()) <= 90 }
                        .minByOrNull { kotlin.math.abs(it.date.toEpochDay() - d.toEpochDay()) }
                        ?.let { old to it }
                }
            }
            for ((old, m) in moves) {
                if (com.mactahmin.app.data.Forum.session == null) {
                    // telefondaki favori: yerinde taşınır
                    if (old in localFavs) {
                        localFavs = localFavs - old + (m.key to localFavs[old])
                        saveLocalFavs()
                        favorites = favorites - old + m.key
                    }
                    continue
                }
                val ko = java.time.ZonedDateTime.of(m.kickoff, ISTANBUL).toOffsetDateTime().toString()
                val ok = favLock.withLock { runCatching { com.mactahmin.app.data.Forum.moveFavorite(old, m.key, ko) }.isSuccess }
                if (ok) {
                    favorites = favorites - old + m.key
                    if (old in favNoFx) favNoFx = favNoFx - old + m.key
                }
            }
        }
    }

    /** Canlı veri kimliği henüz bilinmeyen favoriler (bildirim için gerekli) */
    private var favNoFx: Set<String> = emptySet()
    private var lastFxFix = 0L

    /** Kimliği eksik favorileri canlı veri tablosundan (önümüzdeki 7 gün) bulup tamamlar (en fazla 10 dakikada bir). */
    fun fixFavoriteIds(engine: Engine) {
        val anon = com.mactahmin.app.data.Forum.session == null
        val miss = if (anon) localFavs.filterValues { it == null }.keys.filter { it in favorites } else favNoFx.filter { it in favorites }
        val nowMs = System.currentTimeMillis()
        if (miss.isEmpty() || nowMs - lastFxFix < 600_000) return
        lastFxFix = nowMs
        viewModelScope.launch {
            val ms = withContext(Dispatchers.Default) { engine.calendar.values.flatten().filter { it.key in miss && !it.played } }
            if (ms.isEmpty()) return@launch
            val events = liveService.fetchFor(ms)
            if (events.isEmpty()) return@launch
            val found = withContext(Dispatchers.Default) { LiveMatcher.match(events, ms, engine.knownTeams, engine.apiTeams) }
            for ((k, ls) in found) {
                val id = ls.fxId ?: continue
                if (anon) {
                    if (k in localFavs && com.mactahmin.app.data.Forum.session == null) { localFavs = localFavs + (k to "a$id"); saveLocalFavs() }
                    continue
                }
                if (runCatching { com.mactahmin.app.data.Forum.setFavoriteMatchId(k, "a$id") }.isSuccess) favNoFx = favNoFx - k
            }
            if (found.isNotEmpty()) syncTopicsSoon()
        }
    }

    /** [auto]: takip edilen takımın maçı kendiliğinden ekleniyor (hata olursa mesaj gösterilmez, sonra yeniden denenir) */
    private fun writeFavorite(engine: Engine, m: com.mactahmin.app.core.Match, key: String, on: Boolean, auto: Boolean = false) {
        favorites = if (on) favorites + key else favorites - key
        if (com.mactahmin.app.data.Forum.session == null) {
            // girişsiz: telefonda saklanır; bildirim için canlı veri kimliği arka planda bulunur
            localFavs = if (on) localFavs + (key to (localFavs[key] ?: live[key]?.fxId?.let { "a$it" })) else localFavs - key
            saveLocalFavs()
            if (on && localFavs[key] == null) lastFxFix = 0L
            syncTopicsSoon()
            return
        }
        val seq = (favSeq[key] ?: 0) + 1
        favSeq[key] = seq
        favBusy += key
        viewModelScope.launch {
            try {
                // canlı veri maç kimliği: bildirimlerin maçı tanıması için
                val fx = if (!on) null else (live[key]?.fxId ?: runCatching {
                    val events = liveService.fetchFor(listOf(m))
                    withContext(Dispatchers.Default) { LiveMatcher.match(events, listOf(m), engine.knownTeams, engine.apiTeams) }[m.key]?.fxId
                }.getOrNull())?.let { "a$it" }
                val ko = java.time.ZonedDateTime.of(m.kickoff, ISTANBUL).toOffsetDateTime().toString()
                // yazmalar sırayla yapılır; arada yeni dokunuş olduysa bu eski istek yazılmaz (son dokunuş kazanır)
                favLock.withLock {
                    if (favSeq[key] == seq) {
                        com.mactahmin.app.data.Forum.setFavorite(key, on, fx, m.home, m.away, ko)
                        if (on && fx == null) { favNoFx = favNoFx + key; lastFxFix = 0L }
                        syncTopicsSoon()
                    }
                }
            } catch (e: com.mactahmin.app.data.ForumException) {
                if (favSeq[key] == seq) {
                    favorites = if (on) favorites - key else favorites + key
                    // kendiliğinden eklenen favori yazılamadıysa mesaj gösterilmez; bir sonraki eşitlemede (saatte bir) yeniden denenir
                    if (!auto) message = e.message
                }
            } finally {
                if (favSeq[key] == seq) favBusy -= key
            }
        }
    }

    /** Açık sayfalar (ana liste hariç) */
    val stack = androidx.compose.runtime.mutableStateListOf<Page>()

    /** alt çubuktaki "Puan" sekmesi en son bakılan yarışmayla açılır */
    var lastTableComp: com.mactahmin.app.core.Competition? = null

    var state by mutableStateOf<UiState>(UiState.Loading)
        private set
    var refreshing by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set

    /** Bulunan yeni sürüm (yoksa null). */
    var update by mutableStateOf<UpdateInfo?>(null)
        private set
    var showUpdateDialog by mutableStateOf(false)
    /** İndirme sürüyorsa 0..1 arası ilerleme. */
    var downloadProgress by mutableStateOf<Float?>(null)
        private set

    private val liveService = LiveService()
    private val archive = com.mactahmin.app.data.ArchiveService(app)

    /** Takımın arşiv sezonları (uygulamanın açılışta okumadığı eski sezonlar; 2010-11'den bu yana) */
    suspend fun archiveSeasons(engine: Engine, team: String): List<String> =
        runCatching { archive.teamSeasons(team, engine.knownTeams) }.getOrDefault(emptyList())

    /** Takımın bir arşiv sezonundaki maçları; indirilemezse null */
    suspend fun archiveMatches(engine: Engine, team: String, season: String): List<com.mactahmin.app.core.Match>? =
        runCatching { archive.teamMatches(team, season, engine.knownTeams) }.getOrNull()
    private val logoService = com.mactahmin.app.data.LogoService(app)
    private val trackRecord = com.mactahmin.app.data.TrackRecordService(app)

    /** Takım logoları: takım adı -> logo adresi */
    var logos by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    private val changelog = com.mactahmin.app.data.ChangelogService(app)

    /** Sürüm geçmişi (en yeniden eskiye) */
    suspend fun loadChangelog() = changelog.load()

    /** Devam eden maçların canlı önerileri (anahtar: Match.key) */
    var liveRecs by mutableStateOf<Map<String, com.mactahmin.app.core.SimResult>>(emptyMap())
        private set

    /** Canlı maçlarda yeni kartlar (anahtar: Match.key) */
    var cards by mutableStateOf<Map<String, CardFlash>>(emptyMap())
        private set

    /** Bekleyen penaltılar: true ev sahibi kullanacak, false deplasman (anahtar: Match.key) */
    var penalties by mutableStateOf<Map<String, Boolean>>(emptyMap())
        private set
    /** maç başına son kırmızı kart / penaltı kararı (skor kartlarında efekt) */
    var alerts by mutableStateOf<Map<String, MatchAlert>>(emptyMap())
        private set

    /** Canlı maçlarda yakalanan son goller (anahtar: Match.key) */
    var goals by mutableStateOf<Map<String, GoalEvent>>(emptyMap())
        private set

    /** Canlı skorlar (anahtar: Match.key) */
    var live by mutableStateOf<Map<String, LiveScore>>(emptyMap())
        private set

    /**
     * Seçili günün başlamış / başlamak üzere olan maçlarının canlı skorlarını sunucudaki canlı veri tablosundan alır.
     * Yalnızca bugün için ve maç saatlerinde çalışır.
     */
    /** Veri deposuna henüz girmemiş geçmiş maçların son yoklama zamanı */
    private var lastPastFetch = 0L

    /** maç bitişinin ilk görüldüğü an ve son canlı sorgu (bitmiş maçlar seyrek sorgulanır) */
    private val endSeen = HashMap<String, Long>()
    private val lastLiveFetch = HashMap<String, Long>()

    /**
     * Bu turda sorgulanmalı mı: canlı / başlamak üzere olan maç her turda (10 sn);
     * biten maç bitişten sonraki 10 dk her turda, 2 saate kadar 30 dk'da bir, sonra 4 saatte bir;
     * 2 günden eski maçlar hiç (olduğu gibi kalır).
     */
    private fun due(m: com.mactahmin.app.core.Match, now: java.time.LocalDateTime, nowMs: Long): Boolean {
        if (m.played || m.kickoff.isAfter(now.plusMinutes(10)) || !m.kickoff.isAfter(now.minusHours(48))) return false
        val l = live[m.key]
        // ertelenen / iptal edilen maç: 10 sn'de bir değil, yarım saatte bir bakılır (yeniden programlanırsa görülsün)
        if (l?.postponed == true) return nowMs - (lastLiveFetch[m.key] ?: 0L) >= 30 * 60_000L
        if (l?.state != "post") return m.kickoff.isAfter(now.minusHours(4))
        val koMs = java.time.ZonedDateTime.of(m.kickoff, ISTANBUL).toInstant().toEpochMilli()
        // bitiş anı: yaklaşık (başlama + 115 dk); maç daha geç bittiyse bitişin görüldüğü an
        val end = endSeen.getOrPut(m.key) { minOf(nowMs, koMs + 115 * 60_000L) }
        val age = nowMs - end
        if (age < 10 * 60_000L) return true
        val last = lastLiveFetch[m.key] ?: 0L
        return nowMs - last >= if (age < 2 * 3_600_000L) 30 * 60_000L else 4 * 3_600_000L
    }

    /**
     * Gün seçilmemişken açılan bülten günü (kullanıcı kuralı): dünün bütün maçları bitmeden yeni güne geçilmez.
     * Dünün maçı sürüyorsa (başlayalı en fazla 4 saat) ya da başlayalı 3 saat olmamış ve bittiği / ertelendiği
     * görülmemişse dün; değilse [Engine.defaultDay]. Canlı skor değişince yeniden okunur: son maç bitince bugüne geçilir.
     */
    fun bulletinDay(engine: Engine): LocalDate {
        val y = engine.today.minusDays(1)
        val now = java.time.LocalDateTime.now(ISTANBUL)
        val open = now.hour < 4 && engine.calendar[y].orEmpty().any { m ->
            val l = live[m.key]
            !m.played && !m.timeTbd && l?.postponed != true && l?.state != "post" &&
                m.kickoff.isAfter(now.minusHours(if (l?.state == "in") 4 else 3))
        }
        return if (open) y else engine.defaultDay()
    }

    /** Açılıştaki ilk canlı skor yoklaması ve logo yüklemesi bitti mi (açılış animasyonu bunları da bekler) */
    var liveSettled by mutableStateOf(false)
        private set
    var logosSettled by mutableStateOf(false)
        private set

    suspend fun refreshLive(engine: Engine, day: LocalDate) {
        try {
            refreshLiveNow(engine, day)
        } finally {
            liveSettled = true
        }
    }

    private suspend fun refreshLiveNow(engine: Engine, day: LocalDate) {
        val now = java.time.LocalDateTime.now(ISTANBUL)
        val nowMs = System.currentTimeMillis()
        // dünün geç başlayan maçları gece yarısından sonra da sürebilir (ör. 23:00'teki Avrupa maçları)
        // ekran kapalıyken (uygulama arka plandayken) olan gol / kart / penaltı efekt olarak gösterilmez:
        // geri dönüldükten sonraki ilk yoklama yalnızca skorları günceller
        val quiet = fxQuiet || !appInForeground
        val active = (engine.calendar[day.minusDays(1)].orEmpty() + engine.calendar[day].orEmpty()).filter { m -> due(m, now, nowMs) }
        if (active.isNotEmpty()) {
            active.forEach { lastLiveFetch[it.key] = nowMs }
            for ((date, ms) in active.groupBy { it.date }) {
                val events = liveService.fetchFor(ms)
                if (events.isNotEmpty()) {
                    val res = withContext(Dispatchers.Default) { LiveMatcher.match(events, ms, engine.knownTeams, engine.apiTeams) }
                    if (res.isNotEmpty()) applyLive(engine, date, res, quiet)
                }
            }
        }
        // ekrana dönüldükten sonraki ilk tur yalnızca durumu günceller; sonrakiler yine efekt gösterir
        if (appInForeground) fxQuiet = false
        refreshPast(engine, day, now)
    }

    /**
     * Son 2 günde oynanmış ama veri deposuna henüz girmemiş maçların sonuçlarını canlı veri tablosundan alır
     * (veri kaynağı sonuçları genelde ertesi gün yayınlar). En fazla 5 dakikada bir.
     */
    private suspend fun refreshPast(engine: Engine, day: LocalDate, now: java.time.LocalDateTime) {
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastPastFetch < 5 * 60_000) return
        // 2 günden eski maçlar için veri alınmaz
        val pending = (0..2).flatMap { engine.calendar[day.minusDays(it.toLong())].orEmpty() }.filter { m ->
            !m.played && m.kickoff.isBefore(now.minusMinutes(110)) && m.kickoff.isAfter(now.minusHours(48)) && live[m.key]?.state != "post"
        }
        lastPastFetch = nowMs
        if (pending.isEmpty()) return
        val found = HashMap<String, LiveScore>()
        val events = liveService.fetchFor(pending)
        if (events.isNotEmpty()) found += withContext(Dispatchers.Default) { LiveMatcher.match(events, pending, engine.knownTeams, engine.apiTeams) }
        if (found.isNotEmpty()) live = live + found
    }

    /** Uygulama arka plana geçti: sonraki ilk canlı yoklamada efekt üretilmez */
    private var fxQuiet = false
    /** Son "GOL İPTAL!" efektinin zamanı (maç anahtarı → ms) */
    private val goalCancelFx = java.util.concurrent.ConcurrentHashMap<String, Long>()

    private suspend fun applyLive(engine: Engine, day: LocalDate, res: Map<String, LiveScore>, quiet: Boolean = false) {
        // gol yakala: skor bir önceki yoklamaya göre arttıysa
        val nowMs = System.currentTimeMillis()
        val newGoals = HashMap<String, GoalEvent>()
        for ((k, v) in res) {
            val old = live[k] ?: continue
            val oh = old.home ?: continue
            val oa = old.away ?: continue
            val nh = v.home ?: continue
            val na = v.away ?: continue
            if (nh > oh) newGoals[k] = GoalEvent(nowMs, true)
            else if (na > oa) newGoals[k] = GoalEvent(nowMs, false)
        }
        // yeni kartlar
        val newCards = HashMap<String, CardFlash>()
        val newAlerts = HashMap<String, MatchAlert>()
        // uygulama açılırken zaten verilmiş penaltı efekt sayılmaz: maç bir önceki yoklamada da görülmüş olmalı
        val seenBefore = live.keys.toSet()
        for ((k, v) in res) {
            val old = live[k] ?: continue
            fun cardsOf(x: LiveScore) = x.events.filter { it.kind == com.mactahmin.app.core.EventKind.YELLOW || it.kind == com.mactahmin.app.core.EventKind.RED }
            val before = cardsOf(old)
            val after = cardsOf(v)
            if (after.size > before.size) {
                val added = after.filter { e -> before.none { it.minute == e.minute && it.player == e.player && it.kind == e.kind } }
                    .ifEmpty { after.takeLast(after.size - before.size) }
                newCards[k] = CardFlash(nowMs, added.map { it.kind == com.mactahmin.app.core.EventKind.RED })
                added.lastOrNull { it.kind == com.mactahmin.app.core.EventKind.RED }?.let { newAlerts[k] = MatchAlert(nowMs, it.home, FxKind.RED) }
            }
            // kaçan penaltı: skor kartlarında "PENALTI KAÇTI!" efekti
            if (v.missedPens.size > old.missedPens.size) newAlerts[k] = MatchAlert(nowMs, v.missedPens.last(), FxKind.MISSED)
            // VAR penaltıyı iptal etti: "PENALTI İPTAL!" efekti
            else if (v.cancelledPens.size > old.cancelledPens.size) newAlerts[k] = MatchAlert(nowMs, v.cancelledPens.last(), FxKind.CANCELLED)
            // VAR golü iptal etti ("GOL İPTAL!"): olay listesinde iptal kararı ya da skorun düşmesi
            val dropHome = v.home != null && old.home != null && v.home < old.home
            val dropAway = v.away != null && old.away != null && v.away < old.away
            // (iki işaret farklı yoklamalarda gelebilir: aynı maçta 3 dakika içinde bir kez)
            // olay listesi bir yoklamada eksik / boş gelip sonra dolarsa eski kararlar yeni sayılmasın
            val side = if (old.events.isNotEmpty() && v.cancelledGoals.size > old.cancelledGoals.size) v.cancelledGoals.last() else if (dropHome || dropAway) dropHome else null
            if (side != null && nowMs - (goalCancelFx[k] ?: 0L) > 180_000) {
                goalCancelFx[k] = nowMs
                newAlerts[k] = MatchAlert(nowMs, side, FxKind.GOAL_CANCELLED)
            }
        }
        live = live + res
        // bekleyen penaltılar (VAR kararı canlı veride; ek istek yok)
        run {
            var next = penalties
            for ((k, v) in res) next = if (v.penalty != null && v.state == "in") next + (k to v.penalty) else next - k
            // yeni penaltı kararı (bir önceki yoklamada yoktu): skor kartlarında "PENALTI!" efekti
            for ((k, side) in next) if (k !in penalties && k in seenBefore && k !in newAlerts) newAlerts[k] = MatchAlert(nowMs, side, FxKind.PENALTY)
            if (next != penalties) penalties = next
        }
        if (!quiet) {
            if (newGoals.isNotEmpty()) goals = goals + newGoals
            if (newCards.isNotEmpty()) cards = cards + newCards
            if (newAlerts.isNotEmpty()) alerts = alerts + newAlerts
        }
        // canlı öneriler: devam eden her maç için kalan süre yeniden simüle edilir
        val running = res.filterValues { it.state == "in" }
        if (LiveSim.ENABLED && running.isNotEmpty()) {
            val recs = withContext(Dispatchers.Default) {
                // takvim İngiltere tarihine göredir; Türkiye saatiyle maç günü bir gün kayabilir
                val days = listOf(day, day.plusDays(1), day.minusDays(1))
                    .filter { d -> engine.calendar[d].orEmpty().any { it.key in running } }
                val list = days.flatMap { engine.dayAnalyses(it) }
                running.mapNotNull { (k, v) -> list.firstOrNull { it.key == k }?.let { a -> LiveSim.run(a, v)?.let { k to it } } }.toMap()
            }
            liveRecs = liveRecs + recs
        }
    }

    /** Geçmiş maçların olayları (gol / kart), maç açıldığında canlı veri tablosundan (son 14 gün) bir kez alınır. */
    private val pastInfo = HashMap<String, LiveScore?>()

    suspend fun loadEvents(engine: Engine, m: com.mactahmin.app.core.Match): LiveScore? {
        live[m.key]?.let { if (it.events.isNotEmpty() || it.state == "post") return it }
        if (pastInfo.containsKey(m.key)) return pastInfo[m.key]
        // canlı veri tablosu son 14 günü tutar; daha eski maçlar doğrudan sezonun olay dosyasından
        val recent = !m.date.isBefore(engine.today.minusDays(13))
        var res: LiveScore? = null
        var known = false
        if (recent) {
            val events = liveService.fetchFor(listOf(m))
            res = withContext(Dispatchers.Default) { LiveMatcher.match(events, listOf(m), engine.knownTeams, engine.apiTeams) }[m.key]
            known = events.isNotEmpty()
        }
        if (m.played && (res == null || (res.events.isEmpty() && res.subs.isEmpty()))) {
            runCatching { archive.events(m, engine.knownTeams, engine.currentSeason) }.getOrNull()?.let { res = it; known = true }
        }
        if (known) pastInfo[m.key] = res
        return res
    }

    private val coachCache = HashMap<String, Pair<String?, String?>?>()

    /** Bitmiş maçın o maçtaki teknik direktörleri (sezonun teknik direktör dosyasından; bir kez) */
    suspend fun loadCoaches(engine: Engine, m: com.mactahmin.app.core.Match): Pair<String?, String?>? {
        if (!m.played) return null
        if (coachCache.containsKey(m.key)) return coachCache[m.key]
        val r = runCatching { archive.coaches(m, engine.knownTeams, engine.currentSeason) }.getOrNull()
        if (r != null) coachCache[m.key] = r
        return r
    }

    /**
     * Teknik direktörün [seasons] sezonlarındaki maçları (teknik direktör dosyalarından; sonuçlar motorun ya da arşivin
     * maçlarından). Dosyası alınamayan sezon atlanır; ikinci değer alınamayan sezon sayısı.
     */
    suspend fun coachGames(engine: Engine, name: String, seasons: List<String>): Pair<List<CoachGame>, Int> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        val key = Coaches.key(name)
        val engineSeasons = com.mactahmin.app.core.DataAssembler.plan(engine.today).seasons.toSet()
        val out = ArrayList<CoachGame>()
        var failed = 0
        for (season in seasons) {
            val rows = runCatching { archive.coachRows(season, engine.knownTeams, engine.currentSeason) { Coaches.key(it) == key } }.getOrNull()
            if (rows == null) { failed++; continue }
            val homeSide: (com.mactahmin.app.data.ArchiveService.CoachRow) -> Boolean = { it.homeCoach != null && Coaches.key(it.homeCoach) == key }
            for ((team, list) in rows.groupBy { if (homeSide(it)) it.home else it.away }) {
                val matches = if (season in engineSeasons) engine.teamSeasonMatches(team, season)
                    else runCatching { archive.teamMatches(team, season, engine.knownTeams) }.getOrNull().orEmpty()
                for (r in list) {
                    val m = matches.firstOrNull { it.home == r.home && it.away == r.away && kotlin.math.abs(it.date.toEpochDay() - r.date.toEpochDay()) <= 1 }
                        ?: continue
                    if (m.homeGoals == null || m.awayGoals == null) continue
                    out += CoachGame(m, team, (if (homeSide(r)) r.homeCoach else r.awayCoach) ?: name)
                }
            }
        }
        out.distinctBy { it.match.key }.sortedBy { it.match.kickoff } to failed
    }

    /** Takımın güncel teknik direktörü (bu sezonun son maçındaki; alınamazsa null) */
    suspend fun currentCoach(engine: Engine, team: String): String? =
        runCatching { archive.latestCoach(team, engine.currentSeason, engine.knownTeams, engine.currentSeason)?.first }.getOrNull()

    /** Maç özetleri (kadro + istatistik): anahtar Match.key -> (çekilme zamanı, özet) */
    private val summaryCache = HashMap<String, Pair<Long, com.mactahmin.app.core.MatchSummary?>>()

    /**
     * Maç özetini (kadrolar, ayrıntılı istatistikler) canlı veri tablosundan alır.
     * Biten maçta bir kez; canlı maçta en fazla 30 saniyede bir; oynanmamış maçta 5 dakikada bir.
     */
    suspend fun loadSummary(engine: Engine, m: com.mactahmin.app.core.Match): com.mactahmin.app.core.MatchSummary? {
        val nowMs = System.currentTimeMillis()
        val state = live[m.key]?.state
        summaryCache[m.key]?.let { (at, sm) ->
            val ttl = when {
                sm == null -> 60_000L
                m.played || state == "post" -> Long.MAX_VALUE
                state == "in" -> 30_000L
                // ilk 11 açıklanmak üzere (maça 80 dakikadan az): kadro gelene kadar 2 dakikada bir
                sm.lineups?.announced != true && lineupSoon(m) -> 2 * 60_000L
                else -> 5 * 60_000L
            }
            if (nowMs - at < ttl) return sm
        }
        val id = live[m.key]?.fxId ?: pastInfo[m.key]?.fxId ?: run {
            val events = liveService.fetchFor(listOf(m))
            withContext(Dispatchers.Default) { LiveMatcher.match(events, listOf(m), engine.knownTeams, engine.apiTeams) }[m.key]?.fxId
        }
        var sm = id?.let { liveService.summaryOf(it) }
        // bitmiş maç: veri deposundaki maç dosyası (canlı veri tablosu 14 gün tutar; oyuncu istatistikleri de oradan)
        if (m.played || state == "post") {
            val file = matchFile(engine, m)
            if (file != null) {
                val f = file.summary
                sm = when {
                    sm == null || sm.lineups?.announced != true -> f.copy(stats = sm?.stats?.takeIf { it.isNotEmpty() } ?: f.stats)
                    else -> sm.copy(
                        stats = sm.stats.ifEmpty { f.stats },
                        pstats = sm.pstats.ifEmpty { f.pstats },
                        ratings = sm.ratings.ifEmpty { f.ratings },
                        assists = sm.assists.ifEmpty { f.assists },
                        venue = f.venue, city = f.city, referee = f.referee,
                    )
                }
            }
        }
        if (id == null && sm == null) return summaryCache[m.key]?.second
        summaryCache[m.key] = nowMs to (sm ?: summaryCache[m.key]?.second)
        return sm ?: summaryCache[m.key]?.second
    }

    /** Maçın veri deposundaki ayrıntı dosyası (yalnızca süren sezon; yoksa null) */
    suspend fun matchFile(engine: Engine, m: com.mactahmin.app.core.Match): com.mactahmin.app.data.MatchFile? {
        if (m.season != engine.currentSeason) return null
        val h = engine.data.teamInfo[m.home]?.let { it.apiId ?: it.id?.toIntOrNull() } ?: return null
        val a = engine.data.teamInfo[m.away]?.let { it.apiId ?: it.id?.toIntOrNull() } ?: return null
        return runCatching { com.mactahmin.app.data.MatchData.file(getApplication<Application>(), m.season, m.date, h, a) }.getOrNull()
    }

    private val prefs = app.getSharedPreferences("ayarlar", android.content.Context.MODE_PRIVATE)

    /** Ana sayfada kapalı (gizli) lig kodları; uygulama kapansa da hatırlanır. */
    var collapsedLeagues by mutableStateOf(prefs.getStringSet("kapali_ligler", emptySet())!!.toSet())
        private set

    fun toggleLeague(code: String) {
        collapsedLeagues = if (code in collapsedLeagues) collapsedLeagues - code else collapsedLeagues + code
        prefs.edit().putStringSet("kapali_ligler", collapsedLeagues).apply()
    }

    /**
     * Favori ligler ve turnuvalar (yarışma kodları): maç listesinde en üstte sıralanır (bildirim yok; bildirimler
     * favori takımların maçları için). Telefonda ve giriş yapılmışsa hesabın ayarlarında (sitede de aynı) saklanır;
     * son değişiklik kazanır (favCompsAt).
     */
    var favoriteComps by mutableStateOf(prefs.getStringSet("fav_ligler", emptySet())!!.toSet())
        private set

    /** Favori liglerin son değişiklik zamanı (ms); eski kurulumda liste doluysa 1 (hesapta hiç yoksa yazılsın) */
    private var favCompsAt = prefs.getLong("fav_ligler_at", if (favoriteComps.isNotEmpty()) 1L else 0L)

    private fun saveFavoriteComps(set: Set<String>, at: Long) {
        favoriteComps = set
        favCompsAt = at
        prefs.edit().putStringSet("fav_ligler", set).putLong("fav_ligler_at", at).apply()
    }

    fun toggleFavoriteComp(c: com.mactahmin.app.core.Competition) {
        val on = c.code !in favoriteComps
        saveFavoriteComps(if (on) favoriteComps + c.code else favoriteComps - c.code, System.currentTimeMillis())
        pushAccountPrefs()
        val name = c.title.substringBefore(" (")
        message = if (on) "$name favorilere eklendi: maç listesinde en üstte görünür." else "$name favorilerden çıkarıldı."
    }

    /**
     * Favori takımlar: önümüzdeki 7 gündeki maçları üyenin favorilerine kendiliğinden eklenir ve bu maçların
     * bildirimleri hep açık kalır (yıldızı kaldırılamaz). Liste sunucuda da saklanır (push_v36, telefon değişse de kalır);
     * sunucu bu takımların "İlk 11'ler açıklandı" bildirimini de gönderir. Üyelik gerekmez: girişsiz eklenenler
     * telefonda tutulur, girişte hesaba yazılır (takip_ekle).
     * (Telefondaki ayar adları eski "takip" adıyla kalır.)
     */
    var followedTeams by mutableStateOf(prefs.getStringSet("takip_takimlar", emptySet())!!.toSet())
        private set

    /** Favori takımların API kimlikleri (bildirim konusu t_<kimlik>); "kimlik|ad" biçiminde saklanır */
    private var followedIds: Map<String, Int> = prefs.getStringSet("takip_kimlik", emptySet())!!.mapNotNull {
        val i = it.indexOf('|')
        if (i <= 0) null else it.substring(i + 1) to (it.substring(0, i).toIntOrNull() ?: return@mapNotNull null)
    }.toMap()

    /**
     * Sunucuya henüz yazılamamış favori takım değişiklikleri (bağlantı yoksa ya da çıkış yapılmışsa): sırayla
     * ve tek tek yeniden denenir. Sunucudaki liste esastır; bekleyen ekleme / çıkarma onun üstüne uygulanır
     * (başka telefonda çıkarılan takım bu telefondan geri yazılmasın, çıkarılan takım sunucudan geri gelmesin).
     */
    private var followAdds: Set<String> = prefs.getStringSet("takip_ekle", null)?.toSet()
        // ilk açılış (önceki sürümde yalnızca telefonda tutulan liste): hepsi sunucuya yazılacak
        ?: prefs.getStringSet("takip_takimlar", emptySet())!!.toSet()
    private var followRemoves: Set<String> = prefs.getStringSet("takip_sil", emptySet())!!.toSet()
    private val followLock = kotlinx.coroutines.sync.Mutex()
    private var lastFollowSync = 0L
    private var followSyncEngine: Engine? = null

    private fun teamApiId(engine: Engine, team: String): Int? =
        engine.data.teamInfo[team]?.let { it.apiId ?: it.id?.toIntOrNull() }?.takeIf { it > 0 }

    private fun saveFollowed() {
        prefs.edit().putStringSet("takip_takimlar", followedTeams)
            .putStringSet("takip_kimlik", followedIds.filterKeys { it in followedTeams }.map { (t, id) -> "$id|$t" }.toSet())
            .putStringSet("takip_ekle", followAdds)
            .putStringSet("takip_sil", followRemoves)
            .apply()
    }

    /**
     * Bekleyen favori takım değişikliklerini sunucuya yazar: tek tek ve sırayla (hızlı aç / kapa sonunda son
     * hâl yazılır). Bir istek başarısız olursa durur; sonraki eşitlemede yeniden denenir.
     */
    private fun flushFollow() {
        val session = com.mactahmin.app.data.Forum.session ?: return
        if (followAdds.isEmpty() && followRemoves.isEmpty()) return
        viewModelScope.launch {
            followLock.withLock {
                while (com.mactahmin.app.data.Forum.session?.userId == session.userId) {
                    val rm = followRemoves.firstOrNull()
                    if (rm != null) {
                        if (runCatching { com.mactahmin.app.data.Forum.setFavoriteTeam(rm, 0, false) }.isFailure) break
                        followRemoves = followRemoves - rm
                        saveFollowed()
                        continue
                    }
                    // kimliği henüz bilinmeyen takım (veri gelince tamamlanır) beklemede kalır
                    val add = followAdds.firstOrNull { it in followedIds } ?: break
                    if (runCatching { com.mactahmin.app.data.Forum.setFavoriteTeam(add, followedIds.getValue(add), true) }.isFailure) break
                    followAdds = followAdds - add
                    saveFollowed()
                }
            }
        }
    }

    /** Bildirim konusu olarak favori takımların kimlikleri */
    private fun followedTopicIds(): List<Int> = followedTeams.mapNotNull { followedIds[it] }

    /** Yeni açılan hesap (e-posta): ilk girişte favori takımları sorulur (onay e-postası beklenirken de saklanır) */
    fun markNewAccount(email: String) {
        prefs.edit().putString("yeni_uye", email.trim().lowercase()).apply()
    }

    /** Bu e-postayla açılan yeni hesabın ilk girişi mi (bir kez true döner) */
    fun takeNewAccount(email: String): Boolean {
        val e = email.trim().lowercase()
        if (e.isEmpty() || prefs.getString("yeni_uye", null) != e) return false
        prefs.edit().remove("yeni_uye").apply()
        return true
    }

    /** [quiet]: takım seçme ekranından (her dokunuşta mesaj gösterilmez) */
    fun toggleFollow(engine: Engine, team: String, quiet: Boolean = false) {
        val on = team !in followedTeams
        claimFollowFor(com.mactahmin.app.data.Forum.session?.userId)
        val id = teamApiId(engine, team)
        followedTeams = if (on) followedTeams + team else followedTeams - team
        if (on && id != null) followedIds = followedIds + (team to id)
        if (on) { followAdds = followAdds + team; followRemoves = followRemoves - team }
        else { followRemoves = followRemoves + team; followAdds = followAdds - team }
        saveFollowed()
        val name = com.mactahmin.app.core.Names.display(team)
        if (!quiet) message = if (on) "$name favori takımlarına eklendi: maçlarının bildirimleri hep açık, ilk 11 açıklanınca da haber verilir."
        else "$name favori takımlarından çıkarıldı."
        flushFollow()
        // eklenen takımın maçları favorilere eklenir; çıkarılanın başlamamış maçları (başka favori takımla değilse) bırakılır
        if (!on) {
            val now = java.time.LocalDateTime.now(ISTANBUL)
            engine.calendar.tailMap(engine.today, true).values.flatten().filter { m ->
                (m.home == team || m.away == team) && !m.played && m.key in favorites && !isFollowedMatch(m) && m.kickoff.isAfter(now)
            }.forEach { writeFavorite(engine, it, it.key, false, auto = true) }
        }
        lastFollowSync = 0L
        syncFollowed(engine)
        syncTopicsSoon()
    }

    private fun isFollowedMatch(m: com.mactahmin.app.core.Match) = m.home in followedTeams || m.away in followedTeams

    /**
     * Favori takım listesi telefondaki üyeye aittir: başka bir hesapla girilince önceki üyenin listesi bırakılır
     * (yeni üyenin favorilerine karışmasın).
     */
    private fun claimFollowFor(userId: String?) {
        if (userId == null) return
        val owner = prefs.getString("takip_sahibi", null)
        if (owner == userId) return
        if (owner != null) {
            followedTeams = emptySet()
            followedIds = emptyMap()
            followAdds = emptySet()
            followRemoves = emptySet()
        }
        prefs.edit().putString("takip_sahibi", userId).remove("takip_islenen").apply()
        saveFollowed()
    }

    /**
     * Sunucudaki favori takımlar esas alınır (başka telefonda eklenen gelir, çıkarılan gider); bu telefonda
     * yapılıp henüz yazılamamış ekleme / çıkarmalar üstüne uygulanır ve yeniden denenir.
     */
    private suspend fun loadFollowedFromServer() {
        val session = com.mactahmin.app.data.Forum.session ?: return
        claimFollowFor(session.userId)
        val server = followLock.withLock {
            runCatching { com.mactahmin.app.data.Forum.favoriteTeams() }.getOrNull()
        } ?: return
        if (com.mactahmin.app.data.Forum.session?.userId != session.userId) return
        followedTeams = (server.keys + followAdds) - followRemoves
        followedIds = followedIds + server
        saveFollowed()
        // liste gelmeden yapılan eşitleme eski favori maçları bırakamadı: bir sonraki turda (10 sn) yeniden yapılsın
        lastFollowSync = 0L
        flushFollow()
    }

    /** Favori takımların yaklaşan maçlarını favorilere ekler (yeni veride ya da saatte bir bakılır) */
    fun syncFollowed(engine: Engine) {
        val session = com.mactahmin.app.data.Forum.session
        if (!favLoaded || engine === cachedEngine) return
        // favori anahtarları yeni takvime taşınırken beklenir (taşınacak maç yeni anahtarla ikinci kez eklenmesin)
        if (favKeysJob?.isActive == true) return
        if (session != null) {
            claimFollowFor(session.userId)
            // girişsizken telefonda eklenen favori maçlar hesaba yazılır
            if (localFavs.isNotEmpty()) {
                val keys = localFavs.keys
                localFavs = emptyMap()
                saveLocalFavs()
                engine.calendar.tailMap(engine.today.minusDays(1), true).values.flatten()
                    .filter { it.key in keys && it.key !in favorites && !it.played }
                    .forEach { writeFavorite(engine, it, it.key, true, auto = true) }
            }
        }
        if (followedTeams.isEmpty() && favorites.isEmpty()) return
        val nowMs = System.currentTimeMillis()
        if (engine === followSyncEngine && nowMs - lastFollowSync < 3_600_000) return
        followSyncEngine = engine
        lastFollowSync = nowMs
        // kimliği bilinmeyen (eski sürümde eklenmiş) takımlar tamamlanır; sunucuda olmayanlar yazılır
        val missing = followedTeams.filter { it !in followedIds }.mapNotNull { t -> teamApiId(engine, t)?.let { t to it } }
        if (missing.isNotEmpty()) {
            followedIds = followedIds + missing
            saveFollowed()
            syncTopicsSoon()
        }
        // yazılamamış değişiklikler yeniden denenir
        flushFollow()
        val now = java.time.LocalDateTime.now(ISTANBUL)
        // girişsiz cihazın izlediği konular sunucuda süreli tutulur (push_v42): saatte bir yenilenir
        if (session == null) syncTopicsSoon()
        val todo = engine.calendar.subMap(engine.today, true, engine.today.plusDays(7), true).values.flatten().filter { m ->
            !m.played && isFollowedMatch(m) && m.kickoff.isAfter(now.minusHours(2)) && m.key !in favorites
        }
        // yazılmakta olan maçlar da dahil: favorites dokunuşla hemen güncellenir, yazmalarda son dokunuş kazanır (favSeq)
        for (m in todo) writeFavorite(engine, m, m.key, true, auto = true)
    }

    /**
     * Maçı favorilere ekler / çıkarır (üyelik gerekmez). Favori takımın maçı hep favoridir (bildirimleri açık),
     * yıldızı kaldırılamaz: takım favorilerden çıkarılmalı.
     */
    fun toggleMatchFavorite(engine: Engine, m: com.mactahmin.app.core.Match) {
        if (isFollowedMatch(m)) {
            message = "Favori takımının maçı: hep favorilerinde, bildirimleri açık."
            return
        }
        val on = m.key !in favorites
        writeFavorite(engine, m, m.key, on)
        message = if (on) "Maç favorilere eklendi: listenin başında görünür, gol ve maç sonu bildirimleri gelir." else "Maç favorilerden çıkarıldı."
    }

    fun consumeMessage() {
        message = null
    }

    /**
     * Veri deposu güncellendiyse (site bülteni de o anda yenilenir) veriler sessizce yeniden yüklenir;
     * böylece uygulama ve site aynı veriyle çalışır.
     */
    private var lastDataCheck = 0L
    private var lastRemoteTried: String? = null

    suspend fun checkDataUpdate(engine: Engine) {
        // 5 dakikada bir; aynı uzak sürüm için tekrar tekrar yeniden yükleme yapılmaz
        val now = System.currentTimeMillis()
        if (now - lastDataCheck < 5 * 60_000) return
        lastDataCheck = now
        val remote = repo.remoteUpdated() ?: return
        // başka bir yükleme sürüyorsa "denendi" sayılmaz: 5 dakika sonra yeniden denenir
        if (remote != engine.data.updated?.trim() && remote != lastRemoteTried && load(force = true, silent = true)) {
            lastRemoteTried = remote
        }
    }

    /** yükleme sürüyor mu (sessiz yüklemede üst çubuktaki gösterge dönmez) */
    private var loading = false

    /** Yükleme başladıysa true; başka bir yükleme sürüyorsa hiçbir şey yapmaz ve false döner. */
    fun load(force: Boolean, silent: Boolean = false): Boolean {
        if (loading) return false
        loading = true
        if (!silent) refreshing = true
        viewModelScope.launch {
            // açılış: telefondaki son kopyadan liste hemen gösterilir, yenisi arka planda indirilir
            var fromCache = false
            val first = state !is UiState.Ready
            try {
                if (!force && state !is UiState.Ready) {
                    val t0 = android.os.SystemClock.elapsedRealtime()
                    val cached = runCatching { repo.cached() }.getOrNull()
                    if (cached != null) {
                        val t1 = android.os.SystemClock.elapsedRealtime()
                        val engine = runCatching { buildEngine(cached) }.getOrNull()
                        if (engine != null && state !is UiState.Ready) {
                            state = UiState.Ready(engine)
                            cachedEngine = engine
                            fromCache = true
                            noteStartup("kayıtlı veri", t1 - t0, android.os.SystemClock.elapsedRealtime() - t1)
                            loadLogos(engine)
                        }
                    }
                }
                val t0 = android.os.SystemClock.elapsedRealtime()
                val res = repo.load(force)
                // veri değişmediyse (ve önbellekten açıldıysa) aynı hesap boşuna tekrarlanmaz
                if (!fromCache || res.changed || res.data.updated != (state as? UiState.Ready)?.engine?.data?.updated) {
                    val t1 = android.os.SystemClock.elapsedRealtime()
                    val engine = buildEngine(res.data)
                    // liste kayıtlı veriyle açıldıysa yeni veri açılış animasyonu bittikten sonra uygulanır:
                    // listenin baştan kurulması animasyonun kaybolduğu ana denk gelip takılmasın
                    if ((fromCache || silent) && introRunning) {
                        androidx.compose.runtime.snapshotFlow { introRunning }.first { !it }
                        kotlinx.coroutines.delay(300)
                    }
                    state = UiState.Ready(engine)
                    // yeni takvim: favori anahtarları yeniden kontrol edilir
                    favKeysChecked = false
                    if (first && !fromCache) noteStartup("indirme", t1 - t0, android.os.SystemClock.elapsedRealtime() - t1)
                    // takım kütüphanesi değiştiyse (yeni takım / logo) logolar yeniden eşlenir; ağ isteği olmaz, kayıtlı kopyalar kullanılır
                    val libChanged = engine.data.teamInfo != lastLogoEngine?.data?.teamInfo
                    if (logos.isEmpty() || force || libChanged) loadLogos(engine)
                }
                // ağdan güncel veri alındı (değişmediyse kayıtlı kopya zaten günceldir)
                if (!res.data.offline) cachedEngine = null
                val data = res.data
                // açılışta internet yoksa bir kez söylenir (alt bilgi satırı kaldırıldı)
                if (first && !force && !silent && data.offline) message = "İnternete ulaşılamadı, kayıtlı veriler gösteriliyor"
                if (force && !silent) {
                    message = if (data.offline) "İnternete ulaşılamadı, kayıtlı veriler gösteriliyor" else "Veriler güncellendi"
                }
            } catch (e: Exception) {
                if (state is UiState.Ready) {
                    // önbellekten açılmış listenin arka plan yenilemesi sessizce başarısız olabilir
                    if (!fromCache) message = e.message ?: "Güncelleme başarısız"
                } else {
                    state = UiState.Error(e.message ?: "Bilinmeyen hata")
                }
            } finally {
                refreshing = false
                loading = false
            }
        }
        if (force && !silent) checkUpdate(manual = false)
        return true
    }

    /** Açılış animasyonu sürüyor mu (bitene kadar ağır ekran değişiklikleri ertelenir) */
    var introRunning by mutableStateOf(true)
        private set

    fun introFinished() {
        introRunning = false
    }

    /** Son açılış animasyonunun kare ölçümü (Sürüm geçmişi sayfasının altında) */
    var introStats by mutableStateOf<String?>(null)

    /** Son açılışın süreleri: Sürüm geçmişi sayfasının altında gösterilir */
    var startupInfo by mutableStateOf<String?>(null)
        private set

    private fun noteStartup(source: String, dataMs: Long, calcMs: Long) {
        // süreç başlangıcından liste hazır olana kadar (uygulamanın kendi açılışı dahil)
        val total = android.os.SystemClock.elapsedRealtime() - android.os.Process.getStartElapsedRealtime()
        fun s(ms: Long) = String.format(java.util.Locale("tr"), "%.1f sn", ms / 1000.0)
        startupInfo = "Son açılış: ${s(total)} (veri: $source ${s(dataMs)}, hesap ${s(calcMs)})"
    }

    /** açılış gününün maçları da hazırlanır: açılış animasyonu kalktığında liste dolu gelir */
    private suspend fun buildEngine(data: com.mactahmin.app.core.DataSet): Engine = withContext(Dispatchers.Default) {
        // arka plan önceliğinde: açılış animasyonu takılmasın
        com.mactahmin.app.data.lowPriority {
            Engine(data, LocalDate.now(ISTANBUL)).also { e ->
                runCatching {
                    val d = e.defaultDay()
                    e.dayAnalyses(d)
                    // bugünün listesi (bugün maç yoksa açılış günü) dünün gece yarısını geçen maçlarına da bakar:
                    // o da hazır olsun, liste ikinci kez beklemesin
                    if (d == e.today || !e.calendar.containsKey(e.today)) e.today.minusDays(1).let { y -> if (y != d) e.dayAnalyses(y) }
                }
            }
        }
    }

    /** Logoları en son eşlenen motor (takım kütüphanesi değişti mi diye bakmak için) */
    private var lastLogoEngine: Engine? = null

    private val refereeService = com.mactahmin.app.data.RefereeService(app)

    /** Bu sezonun hakemleri (hakem profili açılınca indirilir) */
    suspend fun referees(): com.mactahmin.app.data.RefereeBook? = runCatching { refereeService.load() }.getOrNull()

    /**
     * Tahmin türlerinin bugüne kadarki isabeti (maç kartlarında, karnede, öneri geçmişinde aynı sayı): veri yenilenince ve
     * karne / öneri geçmişi açılınca (dosya 15 dakikada bir indirilir)
     */
    fun refreshTrackRecord() {
        viewModelScope.launch { runCatching { trackRecord.load() }.getOrNull()?.let { TrackRecordState.stats = it } }
    }

    /** Tahmin türlerinin öneri geçmişi (karnede türe dokununca açılan sayfa) */
    suspend fun trackHistory(): Map<String, List<com.mactahmin.app.data.HistoryItem>>? =
        runCatching { trackRecord.loadHistory() }.getOrNull()

    /** Karne: türlerin gün gün isabeti ve öneri geçmişi (record_list.json, 15 dakikada bir yenilenir) */
    suspend fun trackKarne(): Pair<Map<java.time.LocalDate, Map<String, IntArray>>?, Map<String, List<com.mactahmin.app.data.HistoryItem>>?> =
        runCatching { trackRecord.loadKarne() }.getOrNull() ?: (null to null)

    private fun loadLogos(engine: Engine) {
        lastLogoEngine = engine
        // tahmin türlerinin bugüne kadarki isabeti (kartlarda); veri her yenilendiğinde yeniden bakılır
        refreshTrackRecord()
        viewModelScope.launch {
            try {
                runCatching { logoService.load(engine.knownTeams, engine.data.teamInfo) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { logos = it }
            } finally {
                logosSettled = true
            }
        }
    }

    fun checkUpdate(manual: Boolean) {
        if (!com.mactahmin.app.BuildConfig.SELF_UPDATE) return
        viewModelScope.launch {
            val found = runCatching { updater.check() }
            val u = found.getOrNull()
            when {
                u != null -> {
                    val isNew = update?.order != u.order
                    update = u
                    if (isNew || manual) showUpdateDialog = true
                }
                manual && found.isFailure -> message = "Güncelleme kontrol edilemedi"
                manual -> message = "Uygulama güncel (sürüm $currentVersion)"
            }
        }
    }

    // ---------------------------------------------------------------- hesap eşitlemesi (site ile)
    /**
     * Uygulama ve site aynı hesap verisini kullanır: favori takımlar (favorite_teams), engellenenler (user_blocks),
     * favori ligler ve tema (hesabın ayarları, son değişiklik kazanır). Uygulama ön plana gelince ve ön plandayken
     * dakikada bir sunucudan yenilenir; sitede yapılan değişiklik en geç bir dakikada uygulamada görünür.
     */
    private var accountJob: kotlinx.coroutines.Job? = null
    private var pushPrefsJob: kotlinx.coroutines.Job? = null

    fun startAccountSync() {
        if (accountJob?.isActive == true) return
        accountJob = viewModelScope.launch {
            var tick = 0
            while (true) {
                // görsel anahtarları (data/MediaSwitch.kt): ön plana gelince ve ön plandayken 3 dakikada bir
                if (tick++ % 3 == 0) runCatching { com.mactahmin.app.data.MediaSwitch.refresh() }
                if (com.mactahmin.app.data.Forum.session != null) safeSyncAccount()
                kotlinx.coroutines.delay(60_000)
            }
        }
    }

    fun stopAccountSync() { accountJob?.cancel(); accountJob = null }

    private val themeListener: () -> Unit = { pushAccountPrefs() }

    override fun onCleared() {
        if (ThemePrefs.onChanged === themeListener) ThemePrefs.onChanged = null
        super.onCleared()
    }

    private suspend fun syncAccountOnce() {
        val uid = com.mactahmin.app.data.Forum.session?.userId ?: return
        // favori takımlar (yazılması süren değişiklikler korunur) ve engellenenler
        if (favLoaded) loadFollowedFromServer()
        runCatching { com.mactahmin.app.data.Forum.syncBlocks() }
        val p = runCatching { com.mactahmin.app.data.Forum.accountPrefs() }.getOrNull() ?: return
        if (com.mactahmin.app.data.Forum.session?.userId != uid) return
        val out = org.json.JSONObject()
        if (p.comps != null && p.compsAt >= favCompsAt) {
            // bilinmeyen kodlar (ileride eklenen yarışmalar) da saklanır; listede yalnızca bilinenler görünür
            if (p.comps.toSet() != favoriteComps || p.compsAt != favCompsAt) saveFavoriteComps(p.comps.toSet(), p.compsAt)
        } else if (favCompsAt > p.compsAt) {
            out.put("fav_ligler", org.json.JSONArray(favoriteComps.toList())).put("fav_ligler_at", favCompsAt)
        }
        val tm = ThemePrefs.fromWeb(p.theme)
        if (tm != null && p.themeAt > ThemePrefs.changedAt) ThemePrefs.apply(tm, p.themeAt)
        else if (ThemePrefs.changedAt > p.themeAt) with(ThemePrefs) { out.put("tema", mode.web).put("tema_at", changedAt) }
        if (out.length() > 0) runCatching { com.mactahmin.app.data.Forum.putAccountPrefs(out) }
    }

    /** Favori lig / tema değişince hesaba yazılır (art arda dokunuşlar tek seferde) */
    fun pushAccountPrefs() {
        if (com.mactahmin.app.data.Forum.session == null) return
        pushPrefsJob?.cancel()
        pushPrefsJob = viewModelScope.launch {
            kotlinx.coroutines.delay(1_500)
            safeSyncAccount()
        }
    }

    /** Eşitlemede beklenmedik bir hata uygulamayı kapatmasın: o tur atlanır, sonraki turda yeniden denenir */
    private suspend fun safeSyncAccount() {
        try { syncAccountOnce() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {}
    }

    /** İndirilmiş, kurulum ekranı henüz açılamamış güncelleme */
    private var pendingInstall: java.io.File? = null
    var appInForeground = true
        set(v) {
            field = v
            if (!v) fxQuiet = true
        }

    fun openPendingInstall() {
        val apk = pendingInstall ?: return
        if (!appInForeground || !apk.exists()) return
        pendingInstall = null
        runCatching { getApplication<Application>().startActivity(updater.installIntent(apk)) }
            .onFailure { pendingInstall = apk }
    }

    fun startUpdate() {
        val u = update ?: return
        if (downloadProgress != null) return
        val app = getApplication<Application>()
        if (!updater.canInstall()) {
            message = "Santra Live'a \"bilinmeyen uygulamaları yükle\" izni ver, sonra tekrar Güncelle'ye bas"
            runCatching { app.startActivity(updater.permissionIntent()) }
            return
        }
        downloadProgress = 0f
        viewModelScope.launch {
            try {
                val apk = updater.download(u) { p -> downloadProgress = p }
                // uygulama arka plandaysa Android kurulum ekranını açtırmaz: öne gelince açılır
                pendingInstall = apk
                openPendingInstall()
            } catch (e: Exception) {
                message = "İndirme başarısız: ${e.message ?: "bilinmeyen hata"}"
            } finally {
                downloadProgress = null
            }
        }
    }

    // Bütün alanlar kurulduktan sonra en sonda: init alanlardan önce gelirse, ilk yüklemeden sonra çalışan
    // alan başlatıcıları (ör. loading = false) yüklemenin durumunu sıfırlıyordu
    init {
        // temayı değiştirince hesaba yazılır (sitede de aynı tema)
        ThemePrefs.onChanged = themeListener
        load(force = false)
        checkUpdate(manual = false)
    }
}
