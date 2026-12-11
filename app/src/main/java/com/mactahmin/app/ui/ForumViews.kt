package com.mactahmin.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.RadioButton
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mactahmin.app.core.Analysis
import com.mactahmin.app.data.Comment
import com.mactahmin.app.data.Forum
import com.mactahmin.app.data.ForumException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * Maçın forum anahtarı: lig, sezon, ev sahibi, deplasman (Avrupa maçlarında tur da).
 * Tarih anahtara girmez; maç ertelense de forum kaybolmaz. Her maçın forumu ayrıdır.
 */
fun forumKey(a: Analysis): String {
    val m = a.match ?: return "${a.comp.code}|${a.home}|${a.away}"
    return forumKeyOf(m)
}

fun forumKeyOf(m: com.mactahmin.app.core.Match): String {
    val stage = m.cup?.let { "|${it.stage}|${it.leg ?: ""}" }.orEmpty()
    return "${m.comp.code}|${m.season}|${m.home}|${m.away}$stage"
}

private val TIME_FMT = DateTimeFormatter.ofPattern("d MMM HH:mm", TR)

internal fun timeText(iso: String): String =
    runCatching { OffsetDateTime.parse(iso).atZoneSameInstant(ZoneId.systemDefault()).format(TIME_FMT) }.getOrDefault("")

/** Şikâyet sebepleri (site forum.js REASONS ile aynı). Ad ve fotoğraf şikâyetleri yorumu gizlemez, yöneticiye gider (supabase/forum_v47.sql). */
internal const val REPORT_NAME = "Uygunsuz ad"
internal const val REPORT_PHOTO = "Uygunsuz profil fotoğrafı"
private val REPORT_REASONS = listOf("Hakaret / küfür", "Spam / reklam", "Yanıltıcı ya da zararlı", REPORT_NAME, REPORT_PHOTO, "Diğer")

/** Detay sayfasındaki Forum sekmesi: yorumlar (yanıtlarıyla), beğeni, şikâyet ve en altta yazma kutusu */
@Composable
fun ForumPane(
    a: Analysis, onLogin: () -> Unit, focus: Long? = null, onScreen: Boolean = true, live: com.mactahmin.app.core.LiveScore? = null,
    /** maçın oyuncu pazarındaki oyuncular (oyuncu gol atar / kart görür tahmini; boşsa yok) */
    pickPlayers: List<com.mactahmin.app.data.ForumPick.PickPlayer> = emptyList(),
) {
    val key = remember(a) { forumKey(a) }
    ForumThread(
        key, a.match, a.home, a.away, onLogin, focus, onScreen, live, pickPlayers,
        emptyText = "Bu maç için henüz yorum yok. İlk yorumu sen yaz!",
        topCount = 1,
    ) {
        // ortak foruma geçiş (orada üyelik gerekir)
        item(key = "ortak") { ForumFeedLink() }
    }
}

/**
 * Bir forumun yorumları (maç forumu ya da takım tribünü, [Forum.tribuneKey]): kurallar kartı, [top] ile eklenen
 * sabit öğeler ([head] ve [top] öğelerinin sayısı [topCount], yorum vurgusunda kaydırma için), yorumlar ve en altta yazma kutusu.
 * [match] yoksa (tribün) tahmin paylaşma yok.
 */
@Composable
internal fun ForumThread(
    key: String,
    match: com.mactahmin.app.core.Match?,
    home: String,
    away: String,
    onLogin: () -> Unit,
    focus: Long? = null,
    onScreen: Boolean = true,
    live: com.mactahmin.app.core.LiveScore? = null,
    pickPlayers: List<com.mactahmin.app.data.ForumPick.PickPlayer> = emptyList(),
    emptyText: String,
    topCount: Int = 0,
    /** kurallar kartının üstünde (tribün başlığı) */
    head: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {},
    top: androidx.compose.foundation.lazy.LazyListScope.() -> Unit = {},
) {
    val scope = rememberCoroutineScope()
    var comments by remember(key) { mutableStateOf<List<Comment>?>(null) }
    /**
     * En yeni sayfanın dışında kalan yorumlar: "Daha eski yorumlar"la açılan sayfalar ve sayfadaki yanıtların dışarıda kalmış
     * ana yorumları (tribünler hiç kapanmaz; Forum.COMMENT_PAGE'den fazla yorumda eskiler kaybolmasın)
     */
    var older by remember(key) { mutableStateOf<List<Comment>>(emptyList()) }
    var hasOlder by remember(key) { mutableStateOf(false) }
    var loadingOlder by remember(key) { mutableStateOf(false) }
    /** son alınan en yeni sayfa, eski sayfaların en küçük kimliği (imleç) ve getirilemeyen ana yorumlar */
    var lastPage by remember(key) { mutableStateOf<List<Comment>>(emptyList()) }
    var pagedMin by remember(key) { mutableStateOf<Long?>(null) }
    val noParent = remember(key) { HashSet<Long>() }
    var error by remember(key) { mutableStateOf<String?>(null) }
    var info by remember(key) { mutableStateOf<String?>(null) }
    var text by rememberSaveable(key) { mutableStateOf("") }
    var replyTo by remember(key) { mutableStateOf<Comment?>(null) }
    /** yoruma eklenen tahmin ([com.mactahmin.app.data.ForumPick] kodu) ve seçme paneli */
    var pick by rememberSaveable(key) { mutableStateOf<String?>(null) }
    var pickSheet by remember { mutableStateOf(false) }
    // tahmin seçicisi: oyuncu tahmini ve v54 dışındaki pazarlar yalnızca sunucu hazırsa (forum_v55 / v58.sql) ve maç canlı skor
    // tablosundaysa (sonucu sunucu oradan yazar); yalnızca maçta oranı açılmış seçenekler (kullanıcı kuralı), hiçbiri yoksa + yok
    // v59 yoksa (forum_pick_version < 59) yalnızca v58'in bildiği seçenekler ve oyuncularda gol atar / kart görür
    val pickAll = Forum.allMarketsOn == true
    val pickPlayerList = remember(pickPlayers, pickAll, Forum.playerPicksOn, live?.fxId) {
        if (Forum.playerPicksOn == true && live?.fxId != null) pickPlayersFor(pickPlayers, pickAll) else emptyList()
    }
    val pickMarkets = Forum.marketsOn == true && live?.fxId != null
    val pickOpen = remember(match) { com.mactahmin.app.core.MarketBook.forumPicks(match?.picks, match?.odds?.book) }
    val pickTabList = remember(pickMarkets, pickPlayerList, pickOpen, pickAll) { pickTabs(pickMarkets, pickPlayerList, pickOpen, pickAll) }
    var sending by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    /** bu oturumda şikâyet edilip gizlenen yorumlar */
    var reported by rememberSaveable(key) { mutableStateOf(setOf<Long>()) }
    /** yazanların seviye sayıları (sunucuda yoksa boş: rozet çizilmez) ve dokunulup kartı açılan yorum */
    var stats by remember(key) { mutableStateOf<Map<String, com.mactahmin.app.data.MemberStats>>(emptyMap()) }
    var member by remember(key) { mutableStateOf<Comment?>(null) }
    val list = rememberLazyListState()
    val session = Forum.session

    if (!Forum.configured) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.TopCenter) {
            Text("Forum yakında açılacak.", style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
        }
        return
    }
    // açıkken 15 saniyede bir yenilenir
    /** en yeni sayfa + eski sayfalar (kimliğe göre, eskiden yeniye); yanıtı olup sayfada olmayan ana yorumlar da getirilir */
    suspend fun merged(latest: List<Comment>): List<Comment> {
        // eski sayfa açıldıysa en yeni sayfadan taşan yorumlar (yeni yorum geldikçe) eskilere geçer, aradan kaybolmaz
        val prev = lastPage
        lastPage = latest
        if (pagedMin != null && latest.isNotEmpty()) {
            val lo = latest.minOf { it.id }
            val dropped = prev.filter { it.id < lo }
            if (dropped.isNotEmpty()) older = (older + dropped).distinctBy { it.id }
        }
        val have = (older.asSequence() + latest.asSequence()).map { it.id }.toHashSet()
        // getirilemeyen (gizlenmiş / silinmiş) ana yorum her yoklamada yeniden istenmez
        val missing = (older + latest).mapNotNull { it.parentId }.filter { it !in have && it !in noParent }.toSet()
        if (missing.isNotEmpty()) runCatching { Forum.commentsById(missing) }.onSuccess { got ->
            noParent += missing - got.map { it.id }.toSet()
            older = (older + got).distinctBy { it.id }
        }
        val fresh = latest.associateBy { it.id }
        return (older.filter { it.id !in fresh } + latest).sortedBy { it.id }
    }
    suspend fun loadOlder() {
        if (loadingOlder) return
        // imleç: yalnızca sayfa isteklerinin en küçük kimliği (ayrıca getirilen eski ana yorumlar araya boşluk açmasın)
        val first = pagedMin ?: lastPage.minOfOrNull { it.id } ?: return
        loadingOlder = true
        try {
            val page = Forum.comments(key, beforeId = first)
            hasOlder = page.size >= Forum.COMMENT_PAGE
            pagedMin = minOf(first, page.minOfOrNull { it.id } ?: first)
            older = (page + older).distinctBy { it.id }
            comments = merged(lastPage)
        } catch (e: ForumException) {
            error = e.message
        } finally {
            loadingOlder = false
        }
    }
    LaunchedEffect(key, reload, session?.userId) {
        while (true) {
            try {
                val latest = Forum.comments(key)
                if (pagedMin == null) hasOlder = latest.size >= Forum.COMMENT_PAGE
                val c = merged(latest)
                val grew = (comments?.size ?: 0) < c.size
                comments = c
                error = null
                stats = Forum.memberStats(c.map { it.userId })
                if (grew && c.isNotEmpty() && reload > 0) list.animateScrollToItem(list.layoutInfo.totalItemsCount.coerceAtLeast(1) - 1)
            } catch (e: ForumException) {
                error = e.message
            }
            delay(15_000)
        }
    }
    LaunchedEffect(info) { if (info != null) { delay(3_000); info = null } }
    // Yorumlarım'dan "Yerinde gör": yorum yüklenince ona kaydır ve bir süre vurgula
    var highlight by remember(key) { mutableStateOf(focus) }
    var scrolled by remember(key) { mutableStateOf(false) }
    LaunchedEffect(comments != null) {
        val c = comments ?: return@LaunchedEffect
        if (focus == null || scrolled) return@LaunchedEffect
        scrolled = true
        // listede görünenlerle aynı süzgeç (engellenen üyeler ve şikâyet edilen yorumlar gösterilmez)
        // yorum en yeni sayfada değilse eski sayfalar açılır (en çok 5 sayfa)
        var pages = 0
        while (hasOlder && pages < 5 && comments.orEmpty().none { it.id == focus }) {
            // süren istek varsa onun bitmesi beklenir (deneme boşa sayılmasın; site S.olderP ile aynı)
            if (loadingOlder) { delay(100); continue }
            loadOlder(); pages++
        }
        val shown = comments.orEmpty().filter { it.id !in reported && it.userId !in com.mactahmin.app.data.Forum.blocked }
        val roots0 = shown.filter { it.parentId == null }
        val rep0 = shown.filter { it.parentId != null }.groupBy { it.parentId }
        val order = roots0.flatMap { listOf(it) + rep0[it.id].orEmpty() }
        val i = order.indexOfFirst { it.id == focus }
        if (i < 0) { info = "Bu yorum artık forumda yok."; return@LaunchedEffect }
        list.scrollToItem(i + 1 + topCount + (if (hasOlder) 1 else 0)) // en üstte sabit kurallar kartı, [head], [top] ve "Daha eski yorumlar" öğeleri
        delay(4_000)
        highlight = null
    }

    fun act(block: suspend () -> Unit) {
        scope.launch {
            try { block() } catch (e: ForumException) { error = e.message }
        }
    }
    fun requireLogin(): Boolean = (session == null).also { if (it) onLogin() }

    // engel listesi (başka cihazda eklenenler dahil) forum açılınca alınır
    LaunchedEffect(session?.userId) { runCatching { Forum.syncBlocks() } }
    val blocked = Forum.blocked

    // ana yorumlar ve altlarındaki yanıtlar (engellenen üyelerinkiler gösterilmez; engellenen ana yorumun yanıtları da)
    val visible = comments.orEmpty().filter { it.id !in reported && it.userId !in blocked }
    val roots = visible.filter { it.parentId == null }
    val replies = visible.filter { it.parentId != null }.groupBy { it.parentId }
    // forum öğreticisi (son adımı kuralları okutur): foruma ilk girişte, yorumlar yüklenince
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // maç forumu üyeliksiz okunur; öğretici (kuralları onaylatır) üyeye gösterilir
    LaunchedEffect(comments != null, session?.userId, onScreen) { if (onScreen && comments != null && session != null) ForumTutorial.request(ctx) }
    // arka arkaya yorum sınırı: molada geri sayım (forum_v47.sql)
    val cooldown = Forum.cooldownUntil
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(cooldown) {
        while (cooldown != null) {
            now = System.currentTimeMillis()
            if (now >= cooldown) { Forum.cooldownUntil = null; break }
            delay(1_000)
        }
    }

    Column(Modifier.fillMaxSize().imePadding()) {
        LazyColumn(
            state = list,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // kurallar her forumun en üstünde sabit (kullanıcı kararı)
            head()
            item(key = "kurallar") { ForumRulesCard(Modifier.tutorialTarget("f_rules")) }
            top()
            when {
                comments == null && error == null -> item {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                roots.isEmpty() -> item {
                    Text(
                        error ?: emptyText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                    )
                }
                else -> {
                    if (hasOlder) item(key = "eskiler") {
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            if (loadingOlder) CircularProgressIndicator(Modifier.padding(8.dp).size(24.dp), strokeWidth = 2.dp)
                            else SoftChip("Daha eski yorumlar", { scope.launch { loadOlder() } })
                        }
                    }
                    roots.forEach { root ->
                    val thread = listOf(root) + replies[root.id].orEmpty()
                    items(thread, key = { it.id }) { cm ->
                        CommentBubble(
                            c = cm,
                            mine = session?.userId == cm.userId,
                            reply = cm.parentId != null,
                            highlight = cm.id == highlight,
                            stats = stats[cm.userId],
                            onMember = { member = cm },
                            pick = pickView(cm, match, live),
                            onLike = {
                                if (!requireLogin()) {
                                    val like = !cm.likedByMe
                                    // anında göster, sonra sunucuya yaz
                                    fun mark(on: Boolean) {
                                        val f: (Comment) -> Comment = {
                                            if (it.id == cm.id) it.copy(likedByMe = on, likes = (it.likes + if (on) 1 else -1).coerceAtLeast(0)) else it
                                        }
                                        // eski sayfalardaki kopya da (yoklama listeyi ondan yeniden kurar)
                                        comments = comments?.map(f); older = older.map(f); lastPage = lastPage.map(f)
                                    }
                                    mark(like)
                                    scope.launch {
                                        try {
                                            Forum.setLike(cm.id, like)
                                        } catch (e: ForumException) {
                                            // sunucu reddettiyse görünümü geri al
                                            mark(!like)
                                            error = e.message
                                        }
                                    }
                                }
                            },
                            onReply = {
                                if (!requireLogin()) replyTo = if (cm.parentId == null) cm else comments?.firstOrNull { it.id == cm.parentId } ?: cm
                            },
                            onReport = { reason ->
                                if (!requireLogin()) act {
                                    Forum.report(cm.id, reason)
                                    reported = reported + cm.id
                                    info = "Şikâyetin alındı, teşekkürler. Bu yorumu artık görmeyeceksin."
                                }
                            },
                            onBlock = {
                                if (!requireLogin()) act {
                                    Forum.block(cm.userId, cm.username)
                                    info = "${cm.username} engellendi. Yorumlarını artık görmeyeceksin (Hesabım'dan kaldırabilirsin)."
                                }
                            },
                            onDelete = {
                                act {
                                    Forum.delete(cm.id)
                                    comments = comments?.filter { it.id != cm.id && it.parentId != cm.id }
                                    older = older.filter { it.id != cm.id && it.parentId != cm.id }
                                    lastPage = lastPage.filter { it.id != cm.id && it.parentId != cm.id }
                                }
                            },
                        )
                    }
                    }
                }
            }
        }
        HorizontalDivider()
        (info ?: error?.takeIf { !comments.isNullOrEmpty() })?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelSmall,
                color = if (info != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(start = 14.dp, top = 6.dp, end = 14.dp),
            )
        }
        if (session == null) {
            Row(Modifier.fillMaxWidth().tutorialTarget("f_write").padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Yorum yazmak, beğenmek ve yanıtlamak için üye girişi yap.",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = onLogin) { Text("Giriş yap") }
            }
        } else if (cooldown != null && cooldown > now) {
            CooldownBar(cooldown - now, Modifier.tutorialTarget("f_write"))
        } else {
            replyTo?.let { r ->
                Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "↪ ${r.username} kullanıcısına yanıt",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    TextButton(onClick = { replyTo = null }) { Text("Vazgeç") }
                }
            }
            // tahmin paylaşma: yalnızca maç başlamadan, ana yorumda, maç başına bir kez (sunucu da denetler)
            val m = match
            val canPick = Forum.picksOn == true && replyTo == null && m != null && !m.played && pickTabList.isNotEmpty() &&
                (live == null || live.state == "pre") && java.time.Instant.now().isBefore(kickoffInstant(m)) &&
                comments?.none { it.userId == session.userId && it.pick != null && it.parentId == null } == true
            val attached = pick?.takeIf { canPick }
            attached?.let { code ->
                PickAttached(
                    com.mactahmin.app.data.ForumPick.label(code).orEmpty(),
                    onEdit = { pickSheet = true },
                    onRemove = { pick = null },
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 6.dp),
                )
            }
            Row(Modifier.fillMaxWidth().tutorialTarget("f_write").padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                if (canPick) PickAddButton({ pickSheet = true })
                OutlinedTextField(
                    value = text,
                    onValueChange = { if (it.length <= 1000) text = it },
                    modifier = Modifier.weight(1f),
                    placeholder = {
                        Text(
                            when {
                                replyTo != null -> "Yanıtını yaz…"
                                attached != null -> "Tahminin hakkında yaz…"
                                else -> "${session.username} olarak yorum yaz…"
                            },
                        )
                    },
                    maxLines = 4,
                    shape = RoundedCornerShape(20.dp),
                )
                IconButton(
                    enabled = text.isNotBlank() && !sending,
                    onClick = {
                        // kurallar okunup onaylanmadan yorum gönderilmez (forum öğreticisi yeniden açılır)
                        if (ForumTutorial.shouldShow(ctx)) { ForumTutorial.request(ctx); return@IconButton }
                        sending = true
                        scope.launch {
                            try {
                                Forum.post(
                                    key, text, replyTo?.id,
                                    pick = attached, pickFx = live?.fxId,
                                    pickKo = m?.let { kickoffInstant(it).toString() },
                                )
                                Forum.dropStats(session.userId)
                                text = ""
                                if (attached != null) pick = null
                                replyTo = null
                                reload++
                            } catch (e: ForumException) {
                                // molada uyarı yorum alanının yerinde (CooldownBar)
                                error = if (Forum.cooldownUntil != null) null else e.message
                            } finally {
                                sending = false
                            }
                        }
                    },
                ) {
                    if (sending) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Gönder", tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
    member?.let { m -> stats[m.userId]?.let { st -> MemberCardDialog(m.username, st) { member = null } } }
    if (Forum.spamWarning) SpamWarningDialog { Forum.spamWarning = false }
    if (pickSheet && pickTabList.isNotEmpty()) {
        PickSheet(
            com.mactahmin.app.core.Names.display(home), com.mactahmin.app.core.Names.display(away), pick,
            onDismiss = { pickSheet = false }, players = pickPlayerList, tabs = pickTabList,
            combine = Forum.marketsOn == true,
        ) { pick = it; pickSheet = false }
    }
}

/** Yazma molası: yorum alanının yerinde, kalan süreyle (forum_v47.sql comment_timeouts) */
@Composable
internal fun CooldownBar(leftMs: Long, modifier: Modifier = Modifier, nextMin: Int? = Forum.nextCooldownMin) {
    val sec = (leftMs + 999) / 1000
    val left = if (sec >= 3600) "%d:%02d:%02d".format(sec / 3600, sec / 60 % 60, sec % 60) else "%02d:%02d".format(sec / 60, sec % 60)
    Column(
        modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp).clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.errorContainer).padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(Forum.COOLDOWN_TEXT, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
        Text(
            "Kalan süre: $left",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onErrorContainer,
            modifier = Modifier.padding(top = 2.dp),
        )
        // bir sonraki molanın süresi (supabase/forum_v49.sql my_comment_status "next"; site forum.js aynı)
        nextMin?.let {
            Text(
                "Bir dahakine: " + cooldownLength(it),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
    }
}

/** Mola süresi: "5 dakika", "30 dakika", "3 saat", "24 saat" */
internal fun cooldownLength(min: Int): String = if (min < 60 || min % 60 != 0) "$min dakika" else "${min / 60} saat"

/** Kısa sürede çok yorum: kısıtlamadan önce uyarı (kullanıcı isteği) */
@Composable
internal fun SpamWarningDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Biraz yavaşla") },
        text = { Text(Forum.SPAM_WARNING) },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Anladım") } },
    )
}

@Composable
internal fun CommentBubble(
    c: Comment,
    mine: Boolean,
    reply: Boolean,
    onLike: () -> Unit,
    onReply: () -> Unit,
    onReport: (String) -> Unit,
    onDelete: () -> Unit,
    highlight: Boolean = false,
    onBlock: () -> Unit = {},
    stats: com.mactahmin.app.data.MemberStats? = null,
    onMember: () -> Unit = {},
    /** paylaşılan maç tahmini: yorumun başında başlık (forum_v54.sql) */
    pick: PickView? = null,
) {
    var askDelete by remember { mutableStateOf(false) }
    var askBlock by remember { mutableStateOf(false) }
    var askReport by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    Card(
        Modifier.fillMaxWidth().padding(start = if (reply) 28.dp else 0.dp),
        shape = MaterialTheme.shapes.large,
        border = softBorder(),
        colors = when {
            highlight -> androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
            reply -> androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)
            else -> androidx.compose.material3.CardDefaults.cardColors()
        },
    ) {
        Column(Modifier.padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // profil fotoğrafı (yoksa baş harf); çerçevesi rozet renginde, altında seviye numarası
                MemberAvatar(
                    c.username, stats, if (reply) 30.dp else 34.dp,
                    Modifier.tutorialTarget("f_avatar", c.id.toString()).clip(CircleShape).clickable(enabled = stats != null, onClick = onMember),
                )
                Spacer(Modifier.width(8.dp))
                // ad ve seviye rozeti; dokununca üye kartı
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(8.dp)).clickable(enabled = stats != null, onClick = onMember),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MemberName(
                        c.username + if (mine) " (sen)" else "",
                        stats?.shownFrame,
                        stats?.supervisor == true,
                        MaterialTheme.typography.labelLarge,
                        FontWeight.SemiBold,
                        Modifier.weight(1f, fill = false),
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(timeText(c.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box {
                    IconButton(onClick = { menu = true }, modifier = Modifier.size(32.dp).tutorialTarget("f_menu", c.id.toString())) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Seçenekler", modifier = Modifier.size(18.dp))
                    }
                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        if (mine) {
                            DropdownMenuItem(text = { Text("Sil") }, onClick = { menu = false; askDelete = true })
                        } else {
                            DropdownMenuItem(text = { Text("Şikâyet et") }, onClick = { menu = false; askReport = true })
                            DropdownMenuItem(text = { Text("Kullanıcıyı engelle") }, onClick = { menu = false; askBlock = true })
                        }
                    }
                }
            }
            if (c.hidden) {
                Text(
                    "Bu yorum şikâyetler nedeniyle diğer üyelerden gizlendi.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            pick?.let {
                Spacer(Modifier.height(6.dp))
                PickHeader(it, Modifier.padding(end = 8.dp))
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.height(2.dp))
            Text(c.body, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(end = 8.dp))
            // beğeni ve yanıt
            Row(Modifier.tutorialTarget("f_actions", c.id.toString()), verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onLike, contentPadding = PaddingValues(horizontal = 4.dp)) {
                    Icon(
                        if (c.likedByMe) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                        contentDescription = if (c.likedByMe) "Beğeniyi kaldır" else "Beğen",
                        tint = if (c.likedByMe) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                    if (c.likes > 0) {
                        Text(" ${c.likes}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                TextButton(onClick = onReply, contentPadding = PaddingValues(horizontal = 8.dp)) {
                    Text("Yanıtla", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
    if (askDelete) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text("Yorum silinsin mi?") },
            text = { Text(if (!reply) "Yorumun altındaki yanıtlar da silinir." else "Bu işlem geri alınamaz.") },
            confirmButton = { TextButton(onClick = { askDelete = false; onDelete() }) { Text("Sil") } },
            dismissButton = { TextButton(onClick = { askDelete = false }) { Text("Vazgeç") } },
        )
    }
    if (askBlock) {
        AlertDialog(
            onDismissRequest = { askBlock = false },
            title = { Text("${c.username} engellensin mi?") },
            text = {
                Text(
                    "Bu üyenin yorumlarını ve yanıtlarını artık görmezsin. Engellediğin bildirilmez. " +
                        "Engeli Hesabım > Engellenenler bölümünden kaldırabilirsin.",
                )
            },
            confirmButton = { TextButton(onClick = { askBlock = false; onBlock() }) { Text("Engelle") } },
            dismissButton = { TextButton(onClick = { askBlock = false }) { Text("Vazgeç") } },
        )
    }
    if (askReport) {
        var reason by remember { mutableStateOf(REPORT_REASONS.first()) }
        AlertDialog(
            onDismissRequest = { askReport = false },
            title = { Text("Şikâyet et") },
            text = {
                Column {
                    Text("Neden uygunsuz?", style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    // fotoğrafı olmayan üye için fotoğraf seçeneği çıkmaz
                    REPORT_REASONS.filter { it != REPORT_PHOTO || stats?.avatar != null }.forEach { r ->
                        Row(
                            Modifier.fillMaxWidth().clickable { reason = r }.padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = reason == r, onClick = { reason = r })
                            Text(r, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        "Bir yorum 3 farklı üye tarafından şikâyet edilirse otomatik olarak gizlenir; ad ve fotoğraf şikâyetlerini yöneticiler inceler.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { askReport = false; onReport(reason) }) { Text("Şikâyet et") } },
            dismissButton = { TextButton(onClick = { askReport = false }) { Text("Vazgeç") } },
        )
    }
}

/**
 * Giriş / kayıt sayfası. Kayıt: kullanıcı adı, e-posta, şifre; "Kayıt ol"a basınca 18 yaş sorusu sorulur,
 * ardından e-postaya onay bağlantısı gider. Giriş: e-posta ve şifre.
 */
@Composable
fun AuthPage(
    onMyComments: () -> Unit = {},
    /** yeni hesap açıldı (e-posta): ilk girişte favori takımları sorulur */
    onSignUp: (String) -> Unit = {},
    /** giriş / kayıt tamam (giriş yapılan e-posta) */
    onDone: (String) -> Unit,
) {
    var tab by rememberSaveable { mutableStateOf(0) }
    var username by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf(Forum.lastEmail) }
    var rememberLogin by rememberSaveable { mutableStateOf(Forum.rememberMe) }
    var password by rememberSaveable { mutableStateOf("") }
    var password2 by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var info by rememberSaveable { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var askAge by remember { mutableStateOf(false) }
    // Google Play kullanıcı içeriği politikası: yorum yazabilmek için kullanım koşulları kayıtta kabul edilir
    var acceptTerms by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val session = Forum.session

    fun act(block: suspend () -> Unit) {
        busy = true
        error = null
        scope.launch {
            try {
                block()
            } catch (e: ForumException) {
                error = e.message
            } finally {
                busy = false
            }
        }
    }

    if (session != null) {
        AccountView(session, onMyComments)
        return
    }

    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState())) {
        // uygulamanın diğer sekmeleri gibi hap sekmeler; form yumuşak bir kartta
        Text(
            "Hesabınla maç forumunda yorum yapabilir, favori takımlarının maçlarının bildirimlerini uygulama kapalıyken de alabilirsin.",
            Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 2.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Box(Modifier.padding(horizontal = 12.dp, vertical = 6.dp)) {
            PillTabRow(tab, listOf("Giriş yap", "Kayıt ol"), { tab = it; error = null; if (it == 1) info = null }, scrollable = false)
        }
        SoftCard(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp)) {
        Column(Modifier.fillMaxWidth().padding(18.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!Forum.configured) {
                Text("Üyelik sistemi yakında açılacak.", style = MaterialTheme.typography.bodyMedium)
            }
            info?.takeIf { tab == 0 }?.let {
                Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(10.dp)) {
                    Text(it, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            }
            if (tab == 1) {
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it.trim().take(20) },
                    label = { Text("Kullanıcı adı") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                    supportingText = { Text("3-20 karakter: harf, rakam, nokta, alt çizgi. Yorumlarda görünür.") },
                )
            }
            OutlinedTextField(
                value = email,
                onValueChange = { email = it.trim() },
                label = { Text("E-posta") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                supportingText = if (tab == 1) { { Text("Onay bağlantısı bu adrese gönderilir. Başka üyelere gösterilmez.") } } else null,
            )
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Şifre") },
                singleLine = true,
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                supportingText = if (tab == 1) { { Text("En az 6 karakter") } } else null,
            )
            if (tab == 1) {
                OutlinedTextField(
                    value = password2,
                    onValueChange = { password2 = it },
                    label = { Text("Şifre (tekrar)") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.medium,
                )
            }
            if (tab == 0) {
                Row(
                    Modifier.fillMaxWidth().clickable { rememberLogin = !rememberLogin },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = rememberLogin, onCheckedChange = { rememberLogin = it })
                    Column {
                        Text("Beni hatırla", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            if (rememberLogin) "Uygulamayı kapatsan da oturumun açık kalır" else "Uygulama kapanınca çıkış yapılır",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (tab == 1) {
                Row(
                    Modifier.fillMaxWidth().clickable { acceptTerms = !acceptTerms },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = acceptTerms, onCheckedChange = { acceptTerms = it })
                    Text(termsText(), style = MaterialTheme.typography.bodySmall)
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Button(
                enabled = !busy && Forum.configured && email.isNotBlank() && password.isNotEmpty() &&
                    (tab == 0 || (username.isNotBlank() && acceptTerms)),
                modifier = Modifier.fillMaxWidth().height(50.dp),
                onClick = {
                    if (tab == 0) {
                        act {
                            Forum.signIn(email, password, rememberLogin)
                            onDone(email)
                        }
                    } else {
                        val bad = Forum.usernameError(username)
                            ?: Forum.emailError(email)
                            ?: if (password.length < 6) "Şifre en az 6 karakter olmalı" else null
                            ?: if (password != password2) "Şifreler aynı değil" else null
                        if (bad != null) error = bad else askAge = true
                    }
                },
            ) {
                if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                else Text(if (tab == 0) "Giriş yap" else "Kayıt ol")
            }
            if (tab == 0) {
                TextButton(
                    enabled = !busy && Forum.configured,
                    onClick = {
                        val bad = Forum.emailError(email)
                        if (bad != null) {
                            error = "Şifreni sıfırlamak için önce e-posta adresini yaz"
                        } else act {
                            Forum.recoverPassword(email)
                            info = "Şifre sıfırlama bağlantısı $email adresine gönderildi (hesap varsa). " +
                                "Bağlantıya dokununca açılan sayfada yeni şifreni belirleyebilirsin."
                        }
                    },
                ) { Text("Şifremi unuttum") }
            }
            // onaylanmamış hesapta onay e-postasını yeniden gönder
            if (tab == 0 && error == Forum.NOT_CONFIRMED) {
                TextButton(
                    enabled = !busy,
                    onClick = {
                        act {
                            Forum.resendConfirmation(email)
                            info = "Onay e-postası $email adresine yeniden gönderildi."
                        }
                    },
                ) { Text("Onay e-postasını tekrar gönder") }
            }
        }
        }
    }

    if (askAge) {
        AlertDialog(
            onDismissRequest = { askAge = false },
            title = { Text("Yaş onayı") },
            text = { Text("18 yaşından büyük müsün?") },
            confirmButton = {
                TextButton(onClick = {
                    askAge = false
                    act {
                        val needsConfirm = Forum.signUp(username, email, password)
                        onSignUp(email)
                        if (needsConfirm) {
                            info = "Onay bağlantısı $email adresine gönderildi. E-postadaki bağlantıya dokunduktan sonra buradan giriş yap. " +
                                "E-posta gelmezse gereksiz/spam klasörüne bak."
                            password2 = ""
                            tab = 0
                        } else {
                            onDone(email)
                        }
                    }
                }) { Text("Evet") }
            },
            dismissButton = {
                TextButton(onClick = {
                    askAge = false
                    error = "Üye olmak için 18 yaşından büyük olmalısın."
                }) { Text("Hayır") }
            },
        )
    }
}

/** Hesabım: kullanıcı adı, e-posta, şifre değiştirme ve çıkış */
@Composable
private fun AccountView(session: com.mactahmin.app.data.Session, onMyComments: () -> Unit) {
    var current by remember { mutableStateOf("") }
    var new1 by remember { mutableStateOf("") }
    var new2 by remember { mutableStateOf("") }
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var askDelete by remember { mutableStateOf(false) }
    var reloadStatus by remember { mutableStateOf(0) }
    val banReloaded = remember { HashSet<java.time.OffsetDateTime>() } // aynı engel bitişi için bir kez (saat kayması döngü yapmasın)
    var status by remember { mutableStateOf<Forum.AccountStatus?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(session.userId, reloadStatus) { status = runCatching { Forum.accountStatus() }.getOrNull() }
    Column(
        Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        var levelKey by remember { mutableStateOf(0) }
        AccountAvatar(session) { levelKey++ }
        Text(session.username, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (session.email.isNotEmpty()) {
            Text(session.email, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.runtime.key(levelKey) { MyLevelCard(session.userId, session.username) }
        info?.let {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(10.dp)) {
                Text(it, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButtonCompat("Yorumlarım") { onMyComments() }
        if (!open) {
            OutlinedButtonCompat("Şifremi değiştir") { open = true; info = null }
        } else {
            SoftCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Şifremi değiştir", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                    listOf(
                        Triple("Mevcut şifre", current) { v: String -> current = v },
                        Triple("Yeni şifre (en az 6 karakter)", new1) { v: String -> new1 = v },
                        Triple("Yeni şifre (tekrar)", new2) { v: String -> new2 = v },
                    ).forEach { (label, value, set) ->
                        OutlinedTextField(
                            value = value,
                            onValueChange = set,
                            label = { Text(label) },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { open = false; error = null; current = ""; new1 = ""; new2 = "" }) { Text("Vazgeç") }
                        Button(
                            enabled = !busy && current.isNotEmpty() && new1.isNotEmpty(),
                            onClick = {
                                error = when {
                                    new1.length < 6 -> "Yeni şifre en az 6 karakter olmalı"
                                    new1 != new2 -> "Yeni şifreler aynı değil"
                                    new1 == current -> "Yeni şifre eskisiyle aynı olamaz"
                                    else -> null
                                }
                                if (error == null) {
                                    busy = true
                                    scope.launch {
                                        try {
                                            Forum.changePassword(current, new1)
                                            info = "Şifren değiştirildi."
                                            open = false
                                            current = ""; new1 = ""; new2 = ""
                                        } catch (e: ForumException) {
                                            error = e.message
                                        } finally {
                                            busy = false
                                        }
                                    }
                                }
                            },
                        ) {
                            if (busy) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Kaydet")
                        }
                    }
                }
            }
        }
        BlockedUsers()
        OutlinedButtonCompat("Çıkış yap") { Forum.signOut() }
        Spacer(Modifier.height(8.dp))
        val st = status
        val fmt = java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy HH:mm", TR)
        fun date(t: java.time.OffsetDateTime) = if (t.year > 9000) "süresiz" else t.atZoneSameInstant(java.time.ZoneId.systemDefault()).format(fmt)
        st?.bannedUntil?.let { until ->
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        banNotice(until, st?.banReason, date(until)) + " Bu sürede yorum yazamaz, beğenemez ve şikâyet edemezsin.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    // süreli engelde üye kalan süresini görür; süre dolunca durum yeniden okunur, uyarı kalkar
                    if (until.year <= 9000) DeleteCountdown(until) { if (banReloaded.add(until)) reloadStatus++ }
                }
            }
        }
        if (st?.deleteAt != null || st?.deleteRequested == true) {
            Surface(color = MaterialTheme.colorScheme.errorContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(
                        st?.deleteAt?.let { "Hesabın ${date(it)} tarihinde kalıcı olarak silinecek." }
                            ?: "Hesap silme isteğin e-posta onayı bekliyor. E-postadaki bağlantıya dokunmazsan hesabın silinmez.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                    st?.deleteAt?.let { end -> DeleteCountdown(end) }
                    TextButton(onClick = {
                        scope.launch {
                            try {
                                Forum.cancelDeletion()
                                info = "Hesap silme işlemi iptal edildi."
                                reloadStatus++
                            } catch (e: ForumException) {
                                info = e.message
                            }
                        }
                    }) { Text("Silmekten vazgeç") }
                }
            }
        } else {
            TextButton(onClick = { askDelete = true }) {
                Text("Hesabımı sil", color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (askDelete) {
        var pw by remember { mutableStateOf("") }
        var delErr by remember { mutableStateOf<String?>(null) }
        var deleting by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { if (!deleting) askDelete = false },
            title = { Text("Hesabın silinsin mi?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "E-postana bir onay bağlantısı gönderilecek. Bağlantıya dokunduğunda hesabın 7 gün sonra, bütün yorumların, " +
                            "beğenilerin, şikâyetlerin, profil fotoğrafın ve hata bildirimlerinle birlikte kalıcı olarak silinir. Bu 7 gün içinde istediğin zaman vazgeçebilirsin.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    OutlinedTextField(
                        value = pw,
                        onValueChange = { pw = it },
                        label = { Text("Onaylamak için şifren") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                    delErr?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = pw.isNotEmpty() && !deleting,
                    onClick = {
                        deleting = true
                        delErr = null
                        scope.launch {
                            try {
                                Forum.requestDeletion(pw)
                                askDelete = false
                                info = "Onay bağlantısı e-postana gönderildi. Bağlantıya dokunduğunda hesabın 7 gün sonra silinmek üzere planlanır."
                                reloadStatus++
                            } catch (e: ForumException) {
                                delErr = e.message
                            } finally {
                                deleting = false
                            }
                        }
                    },
                ) {
                    if (deleting) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                    else Text("Onay e-postası gönder", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(enabled = !deleting, onClick = { askDelete = false }) { Text("Vazgeç") } },
        )
    }
}

@Composable
private fun OutlinedButtonCompat(text: String, onClick: () -> Unit) {
    androidx.compose.material3.OutlinedButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) { Text(text) }
}

/** İstek, öneri ve hata bildir penceresi (üye olmadan da kullanılabilir) */
@Composable
fun BugReportDialog(onDismiss: () -> Unit, onSent: () -> Unit) {
    var body by rememberSaveable { mutableStateOf("") }
    var contact by rememberSaveable { mutableStateOf(Forum.session?.email.orEmpty()) }
    var sending by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // seçilen fotoğraflar: küçültülmüş JPEG ve önizleme
    var photos by remember { mutableStateOf(listOf<Pair<ByteArray, androidx.compose.ui.graphics.ImageBitmap>>()) }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia(3),
    ) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        // yalnızca kalan yer kadar fotoğraf açılır (bellek)
        val room = 3 - photos.size
        val take = uris.take(room.coerceAtLeast(0))
        scope.launch {
            val added = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                take.mapNotNull { u -> runCatching { shrinkPhoto(ctx, u) }.getOrNull() }
            }
            error = when {
                uris.size > take.size -> "En fazla 3 fotoğraf eklenebilir"
                added.size < take.size -> "Bazı fotoğraflar açılamadı"
                else -> null
            }
            photos = (photos + added).take(3)
        }
    }
    AlertDialog(
        onDismissRequest = { if (!sending) onDismiss() },
        title = { Text("İstek, öneri ve hata bildir") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "İsteğini, önerini ya da gördüğün hatayı yaz (hata ise hangi ekranda ve hangi maçta gördüğünü de ekle). Uygulama sürümü ve telefon modeli otomatik eklenir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = body,
                    onValueChange = { if (it.length <= 3000) body = it },
                    label = { Text("Mesajın") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = contact,
                    onValueChange = { contact = it.take(200) },
                    label = { Text("E-posta (isteğe bağlı, dönüş için)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    modifier = Modifier.fillMaxWidth(),
                )
                // fotoğraflar (ekran görüntüsü vb.)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    photos.forEachIndexed { i, (_, bmp) ->
                        Box {
                            androidx.compose.foundation.Image(
                                bmp,
                                contentDescription = "Eklenen fotoğraf ${i + 1}",
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                                modifier = Modifier.size(64.dp).clip(RoundedCornerShape(8.dp)),
                            )
                            Surface(
                                onClick = { photos = photos.filterIndexed { j, _ -> j != i } },
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.inverseSurface,
                                modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).size(20.dp),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text("✕", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.inverseOnSurface)
                                }
                            }
                        }
                    }
                    if (photos.size < 3) {
                        androidx.compose.material3.OutlinedButton(
                            enabled = !sending,
                            onClick = {
                                picker.launch(
                                    androidx.activity.result.PickVisualMediaRequest(
                                        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly,
                                    ),
                                )
                            },
                        ) { Text(if (photos.isEmpty()) "Fotoğraf ekle (en fazla 3)" else "+ Fotoğraf") }
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = body.trim().length >= 5 && !sending,
                onClick = {
                    sending = true
                    error = null
                    scope.launch {
                        try {
                            val device = "${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.RELEASE}"
                            Forum.reportBug(body, contact, com.mactahmin.app.BuildConfig.VERSION_NAME, device, photos.map { it.first })
                            onSent()
                        } catch (e: ForumException) {
                            error = e.message
                        } finally {
                            sending = false
                        }
                    }
                },
            ) { if (sending) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp) else Text("Gönder") }
        },
        dismissButton = { TextButton(enabled = !sending, onClick = onDismiss) { Text("Vazgeç") } },
    )
}

/** Hesabın silinmesine kalan süre (saniye saniye) */
@Composable
private fun DeleteCountdown(end: java.time.OffsetDateTime, onDone: () -> Unit = {}) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val endMs = end.toInstant().toEpochMilli()
    LaunchedEffect(end) {
        while (true) {
            now = System.currentTimeMillis()
            if (now >= endMs) { onDone(); break }
            delay(1_000)
        }
    }
    val ms = (endMs - now).coerceAtLeast(0)
    val d = ms / 86_400_000
    val h = ms / 3_600_000 % 24
    val m = ms / 60_000 % 60
    val sn = ms / 1_000 % 60
    Text(
        "Kalan süre: $d gün " + String.format(TR, "%02d:%02d:%02d", h, m, sn),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.onErrorContainer,
        modifier = Modifier.padding(top = 6.dp),
    )
}

/**
 * Engel uyarısı (site account.js banNotice / hesap.html ile aynı): "Küfürlü yorum nedeniyle hesabın 10 Aralık 2026 08:10 tarihine kadar engellendi."
 * Sebep yoksa "Hesabın … engellendi."; sebebin sonundaki noktalama atılır.
 */
internal fun banNotice(until: java.time.OffsetDateTime, reason: String?, date: String): String {
    val r = reason?.trim()?.trimEnd('.', '!', '?', ' ')?.takeIf { it.isNotEmpty() }
    val tail = if (until.year > 9000) "kalıcı olarak engellendi." else "$date tarihine kadar engellendi."
    return if (r != null) "$r nedeniyle hesabın $tail" else "Hesabın $tail"
}

/** Profil fotoğrafı: ortadan kare kırpılıp 256 piksele küçültülmüş JPEG (en fazla ~190 KB; depo sınırı 200 KB) */
private fun avatarPhoto(ctx: android.content.Context, uri: android.net.Uri): ByteArray {
    val src = shrinkPhoto(ctx, uri).second.asAndroidBitmap()
    val side = minOf(src.width, src.height).coerceAtLeast(1)
    val sq = android.graphics.Bitmap.createBitmap(src, (src.width - side) / 2, (src.height - side) / 2, side, side)
    val small = android.graphics.Bitmap.createScaledBitmap(sq, 256, 256, true)
    var q = 85
    while (true) {
        val out = java.io.ByteArrayOutputStream()
        small.compress(android.graphics.Bitmap.CompressFormat.JPEG, q, out)
        if (out.size() <= 190_000 || q <= 35) return out.toByteArray()
        q -= 10
    }
}

/** Hesabım: profil fotoğrafı (çerçevesi seviye renginde) ve ekle / değiştir / kaldır */
@Composable
private fun AccountAvatar(session: com.mactahmin.app.data.Session, onChanged: () -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var stats by remember(session.userId) { mutableStateOf<com.mactahmin.app.data.MemberStats?>(null) }
    var loaded by remember(session.userId) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var askRemove by remember { mutableStateOf(false) }
    var reload by remember { mutableStateOf(0) }
    LaunchedEffect(session.userId, reload) {
        stats = Forum.memberStats(listOf(session.userId), fresh = true)[session.userId]
        loaded = true
    }
    fun save(bytes: ByteArray?) {
        busy = true
        error = null
        scope.launch {
            try {
                Forum.setAvatar(bytes, stats?.avatar)
                reload++
                onChanged()
            } catch (e: ForumException) {
                error = e.message
            } finally {
                busy = false
            }
        }
    }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            busy = true
            scope.launch {
                val bytes = runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { avatarPhoto(ctx, uri) } }.getOrNull()
                if (bytes == null) { busy = false; error = "Fotoğraf açılamadı" } else save(bytes)
            }
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            MemberAvatar(
                session.username, stats, 96.dp,
                Modifier.clip(CircleShape).clickable(enabled = !busy && loaded) {
                    picker.launch(
                        androidx.activity.result.PickVisualMediaRequest(
                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly,
                        ),
                    )
                },
            )
            if (busy) CircularProgressIndicator(Modifier.size(32.dp), strokeWidth = 3.dp)
        }
        // sunucuda fotoğraf desteği yoksa (seviye sayıları gelmiyorsa) düğmeler çizilmez
        if (loaded && stats != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(enabled = !busy, onClick = {
                    picker.launch(
                        androidx.activity.result.PickVisualMediaRequest(
                            androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly,
                        ),
                    )
                }) { Text(if (stats?.avatar == null) "Profil fotoğrafı ekle" else "Fotoğrafı değiştir") }
                if (stats?.avatar != null) {
                    TextButton(enabled = !busy, onClick = { askRemove = true }) {
                        Text("Kaldır", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center) }
    }
    if (askRemove) {
        AlertDialog(
            onDismissRequest = { askRemove = false },
            text = { Text("Profil fotoğrafın kaldırılsın mı?") },
            confirmButton = { TextButton(onClick = { askRemove = false; save(null) }) { Text("Kaldır", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { askRemove = false }) { Text("Vazgeç") } },
        )
    }
}

/** Fotoğrafı en uzun kenarı 1600 px olacak şekilde küçültüp JPEG'e çevirir (yön bilgisi korunur) */
private fun shrinkPhoto(ctx: android.content.Context, uri: android.net.Uri): Pair<ByteArray, androidx.compose.ui.graphics.ImageBitmap> {
    val max = 1600
    val bmp: android.graphics.Bitmap = if (android.os.Build.VERSION.SDK_INT >= 28) {
        val src = android.graphics.ImageDecoder.createSource(ctx.contentResolver, uri)
        android.graphics.ImageDecoder.decodeBitmap(src) { dec, info, _ ->
            val w = info.size.width
            val h = info.size.height
            val scale = minOf(1f, max.toFloat() / maxOf(w, h))
            dec.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
            dec.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } else {
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= max) sample *= 2
        val opts = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
        val raw = ctx.contentResolver.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, opts) }
            ?: throw java.io.IOException("açılamadı")
        // Android 8'de fotoğrafın yönü (EXIF) elle uygulanır
        val rotation = runCatching {
            ctx.contentResolver.openInputStream(uri)?.use {
                when (android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270
                    else -> 0
                }
            }
        }.getOrNull() ?: 0
        val scale = minOf(1f, max.toFloat() / maxOf(raw.width, raw.height))
        val m = android.graphics.Matrix().apply { postScale(scale, scale); if (rotation != 0) postRotate(rotation.toFloat()) }
        if (scale < 1f || rotation != 0) android.graphics.Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true) else raw
    }
    val out = java.io.ByteArrayOutputStream()
    bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, out)
    return out.toByteArray() to bmp.asImageBitmap()
}

/**
 * Hesabım > Engellenenler: forumda engellenen üyeler ve engeli kaldırma. Liste boşken de görünür (nasıl
 * engelleneceği yazar): kullanım koşullarında söz verilen engelleme her zaman buradan yönetilebilir.
 */
@Composable
private fun BlockedUsers() {
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var busyId by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { runCatching { Forum.syncBlocks() } }
    val list = Forum.blocked
    SoftCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(18.dp).height(3.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(8.dp))
                Text(
                    "ENGELLENENLER",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (list.isNotEmpty()) Text("${list.size}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (list.isEmpty()) {
                Text(
                    "Engellediğin üye yok. Forumda bir üyenin yorumundaki menüden onu engelleyebilirsin; yorumlarını ve yanıtlarını artık görmezsin.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            list.entries.sortedBy { it.value.lowercase(TR) }.forEach { (id, name) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(32.dp)) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                name.ifBlank { "Ü" }.take(1).uppercase(TR),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(
                        name.ifBlank { "Üye" }, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                    SoftChip(if (busyId == id) "Kaldırılıyor…" else "Engeli kaldır", {
                        if (busyId == null) {
                            busyId = id
                            scope.launch {
                                // beklenmedik bir hata (ör. bozuk sunucu yanıtı) uygulamayı çökertmesin, düğme takılı kalmasın
                                error = try {
                                    Forum.unblock(id); null
                                } catch (e: ForumException) {
                                    e.message
                                } catch (e: kotlinx.coroutines.CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    "Engel kaldırılamadı, biraz sonra yeniden dene"
                                } finally {
                                    busyId = null
                                }
                            }
                        }
                    })
                }
            }
            error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

/** "Kullanım koşullarını ve gizlilik politikasını okudum, kabul ediyorum" (bağlantılar sitede açılır) */
@Composable
private fun termsText(): androidx.compose.ui.text.AnnotatedString {
    val style = androidx.compose.ui.text.TextLinkStyles(
        androidx.compose.ui.text.SpanStyle(color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold),
    )
    return androidx.compose.ui.text.buildAnnotatedString {
        withLink(androidx.compose.ui.text.LinkAnnotation.Url(Links.TERMS, style)) { append("Kullanım koşullarını") }
        append(" ve ")
        withLink(androidx.compose.ui.text.LinkAnnotation.Url(Links.PRIVACY, style)) { append("gizlilik politikasını") }
        append(" okudum, kabul ediyorum. Hakaret, nefret söylemi ve uygunsuz içerik kabul edilmez.")
    }
}
