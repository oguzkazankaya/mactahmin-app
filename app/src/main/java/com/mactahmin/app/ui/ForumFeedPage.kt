package com.mactahmin.app.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.Match
import com.mactahmin.app.core.Names
import com.mactahmin.app.data.Comment
import com.mactahmin.app.data.Forum
import com.mactahmin.app.data.ForumException
import com.mactahmin.app.data.MemberStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Forum kuralları (site build.py forum-kurallari.html ve forum.js RULES ile aynı metin). Her forumun en üstünde
 * sabit kart olarak durur (kullanıcı kararı); dokununca bütün kurallar açılır.
 */
internal val FORUM_RULES: List<Pair<String, String>> = listOf(
    "Saygılı ol." to "Rakip taraftara, oyunculara, hakemlere ve birbirimize hakaret, küfür ve aşağılama yok. Fikre itiraz et, kişiye değil.",
    "Nefret söylemine yer yok." to "Irk, din, dil, cinsiyet, köken, engellilik ya da memleket üzerinden ayrımcı söz yazılmaz.",
    "Tehdit ve taciz yok." to "Kimseyi hedef gösterme, ısrarla rahatsız etme, kavgayı başka maça taşıma.",
    "Kişisel bilgi paylaşma." to "Kimsenin adını, adresini, telefonunu ya da fotoğrafını izni olmadan paylaşma; kendi bilgilerini de yazma.",
    "Reklam ve spam yok." to "Bağlantı paylaşarak üye toplamak, bahis sitesi ya da kupon tanıtmak, aynı mesajı tekrar tekrar yazmak yasaktır. Kısa sürede çok yorum yazan önce uyarılır, sürerse bir süre yorum yazamaz.",
    "Yanıltma." to "“Şike”, “garanti maç”, “kesin kazanç” gibi asılsız iddialar ve sahte haberler paylaşılmaz.",
    "Konuda kal." to "Yorumunu konuştuğun maçın forumuna yaz; siyaset ve futbol dışı tartışmalar forumun konusu değil.",
    "Uygun ad ve fotoğraf." to "Küfürlü, müstehcen, şiddet içeren ya da başkasını taklit eden kullanıcı adı ve profil fotoğrafı kullanılmaz.",
    "Seviye için hile yok." to "Puan toplamak için anlamsız yorum yazmak ya da beğeni alışverişi yapmak yasaktır.",
    "Tartışmaya girme, bildir." to "Kurala aykırı bir şey görürsen yorumun yanındaki ⋮ menüsünden şikâyet et ya da üyeyi engelle.",
)

/** Numaralı kural listesi (sabit kart ve forum öğreticisinin son adımı) */
@Composable
internal fun RuleList() {
    val cs = MaterialTheme.colorScheme
    FORUM_RULES.forEachIndexed { i, (title, text) ->
        Row {
            Text(
                "${i + 1}",
                Modifier.width(22.dp),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                color = cs.primary,
            )
            Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold))
                    append(title)
                    pop()
                    append(" ")
                    append(text)
                },
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** Forumun en üstünde sabit kurallar kartı: kapalıyken başlık ve özet, dokununca bütün kurallar */
@Composable
fun ForumRulesCard(modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    SoftCard(modifier.fillMaxWidth()) {
        Column(
            Modifier.fillMaxWidth().clickable { open = !open }.animateContentSize().padding(horizontal = 14.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(30.dp).clip(CircleShape).background(cs.primary.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(ThemeIcons.Pin, contentDescription = null, tint = cs.primary, modifier = Modifier.size(17.dp))
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("Forum kuralları", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    if (!open) {
                        Text(
                            "Saygılı ol; küfür, hakaret ve reklam yok. Okumak için dokun.",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                Icon(
                    if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                    contentDescription = if (open) "Kapat" else "Aç",
                    tint = cs.onSurfaceVariant,
                )
            }
            if (open) {
                Spacer(Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { RuleList() }
                Spacer(Modifier.height(10.dp))
                Text(
                    "Kurallara uymayan yorumlar kaldırılır; tekrarında ya da ağır ihlalde hesap süreli veya kalıcı olarak engellenir.",
                    style = MaterialTheme.typography.labelSmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }
    }
}

/** Maç forumundan ortak foruma geçiş (App.kt verir) */
val LocalOpenForum = androidx.compose.runtime.staticCompositionLocalOf<(() -> Unit)?> { null }

/** Maç forumunda kurallar kartının altında: ortak foruma geç (girişsizken orada üyelik istenir) */
@Composable
fun ForumFeedLink(modifier: Modifier = Modifier) {
    val open = LocalOpenForum.current ?: return
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = open)
            .background(cs.primary.copy(alpha = 0.08f)).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(ThemeIcons.Forum, contentDescription = null, tint = cs.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Text("Bütün maçların yorumları", Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text("Foruma geç ›", style = MaterialTheme.typography.labelLarge, color = cs.primary, fontWeight = FontWeight.Bold)
    }
}

/** Ortak forum yalnızca üyelere açık (kullanıcı kararı); maç forumları maç sayfasında üyeliksiz okunur */
@Composable
fun ForumMembersOnly(onLogin: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(72.dp).clip(CircleShape).background(cs.primary.copy(alpha = 0.12f)), contentAlignment = Alignment.Center) {
            Icon(ThemeIcons.Forum, contentDescription = null, tint = cs.primary, modifier = Modifier.size(36.dp))
        }
        Spacer(Modifier.height(16.dp))
        Text("Forum yalnızca üyelere açık", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "Bütün maçların yorumlarını burada görmek, yorum yazmak, beğenmek ve seviye atlamak için üye ol ya da giriş yap. " +
                "Bir maçın yorumlarını maç sayfasının Forum sekmesinde üye olmadan da okuyabilirsin. " +
                "Üyelik ücretsiz; e-posta adresinle bir dakikada açılır.",
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(20.dp))
        androidx.compose.material3.Button(onClick = onLogin, modifier = Modifier.fillMaxWidth()) {
            Text("Giriş yap / Üye ol", fontWeight = FontWeight.Bold)
        }
    }
}

private val DAY = java.time.format.DateTimeFormatter.ofPattern("d MMM", TR)

/**
 * Ortak forum (menü → KISAYOLLAR → Forum; site forum.js `forum` sayfası): bütün maçların yorumları en yeniden eskiye,
 * art arda aynı maçın yorumları tek başlık altında. 50'şer gelir, aşağı kaydırdıkça devamı istenir; açıkken 30 saniyede
 * bir yenilenir. Maç başlığına ya da Yanıtla'ya dokununca maçın forumu (yorum vurgulanarak) açılır.
 */
@Composable
fun ForumFeedPage(
    engine: Engine,
    onOpen: (Match, Long?) -> Unit,
    onLogin: () -> Unit,
    onClosed: () -> Unit,
    /** tribün yorumu: (takım, yorum) */
    onTribune: (String, Long?) -> Unit = { _, _ -> },
    liveAll: Map<String, com.mactahmin.app.core.LiveScore> = emptyMap(),
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<Comment>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var info by remember { mutableStateOf<String?>(null) }
    var end by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var stats by remember { mutableStateOf<Map<String, MemberStats>>(emptyMap()) }
    var member by remember { mutableStateOf<Comment?>(null) }
    var reported by rememberSaveable { mutableStateOf(setOf<Long>()) }
    val list = rememberLazyListState()
    val session = Forum.session
    if (session == null) { ForumMembersOnly(onLogin); return }

    // forum anahtarı -> maç (bu ve geçen sezonun maçları)
    val byKey by produceState<Map<String, Match>>(emptyMap(), engine) {
        value = withContext(Dispatchers.Default) {
            (engine.calendar.values.flatten() + engine.playedDesc).associateBy { forumKeyOf(it) }
        }
    }

    suspend fun loadStats(c: List<Comment>) {
        stats = stats + Forum.memberStats(c.map { it.userId })
    }

    // ilk sayfa ve 30 saniyede bir yenileme (yeni yorumlar üste eklenir, aşağıda yüklenmiş eskiler kalır)
    LaunchedEffect(session?.userId) {
        while (true) {
            try {
                val fresh = Forum.feed()
                val old = items.orEmpty()
                val oldest = fresh.lastOrNull()?.createdAt
                items = if (oldest == null) old.ifEmpty { fresh } else fresh + old.filter { it.createdAt < oldest }
                if (old.isEmpty()) end = fresh.size < Forum.FEED_PAGE
                error = null
                loadStats(fresh)
            } catch (e: ForumException) {
                error = e.message
            }
            delay(30_000)
        }
    }
    LaunchedEffect(info) { if (info != null) { delay(3_000); info = null } }
    LaunchedEffect(Unit) { runCatching { Forum.syncBlocks() } }

    // sona yaklaşınca devamı
    val nearEnd by remember { derivedStateOf { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= list.layoutInfo.totalItemsCount - 4 } }
    LaunchedEffect(nearEnd, items?.size, end) {
        val cur = items ?: return@LaunchedEffect
        if (!nearEnd || end || loadingMore || cur.isEmpty()) return@LaunchedEffect
        loadingMore = true
        try {
            val more = Forum.feed(cur.last().createdAt)
            if (more.size < Forum.FEED_PAGE) end = true
            // bu arada yenileme üste yeni yorum eklemiş olabilir: o anki listeye eklenir
            items = (items.orEmpty() + more).distinctBy { it.id }
            loadStats(more)
        } catch (e: ForumException) {
            error = e.message
        } finally {
            loadingMore = false
        }
    }

    fun requireLogin(): Boolean = (session == null).also { if (it) onLogin() }
    fun open(c: Comment, focus: Long?) {
        Forum.tribuneTeam(c.matchKey)?.let { onTribune(it, focus); return }
        val m = byKey[c.matchKey]
        if (m == null || !engine.predictable(m)) onClosed() else onOpen(m, focus)
    }

    val blocked = Forum.blocked
    val visible = items.orEmpty().filter { it.id !in reported && it.userId !in blocked }
    // forum öğreticisi (son adımı kuralları okutur): foruma ilk girişte, liste yüklenince
    LaunchedEffect(items != null) { if (items != null) ForumTutorial.request(ctx) }

    LazyColumn(
        Modifier.fillMaxSize(),
        state = list,
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(key = "kurallar") { ForumRulesCard(Modifier.tutorialTarget("f_rules")) }
        (info ?: error?.takeIf { !items.isNullOrEmpty() })?.let { msg ->
            item(key = "bilgi") {
                Text(
                    msg,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (info != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
        when {
            items == null && error == null -> item(key = "yuk") {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            visible.isEmpty() -> item(key = "bos") {
                Text(
                    error ?: "Henüz yorum yok. Bir maçın Forum sekmesinden ilk yorumu sen yaz!",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (error != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                )
            }
            else -> visible.forEachIndexed { i, c ->
                // art arda aynı maçın yorumları tek başlık altında
                if (i == 0 || visible[i - 1].matchKey != c.matchKey) {
                    item(key = "h${c.id}") {
                        FeedMatchHeader(c.matchKey, byKey[c.matchKey], Modifier.tutorialTarget("f_open", c.id.toString())) { open(c, null) }
                    }
                }
                item(key = c.id) {
                    CommentBubble(
                        c = c,
                        mine = session?.userId == c.userId,
                        reply = false,
                        stats = stats[c.userId],
                        onMember = { member = c },
                        pick = byKey[c.matchKey].let { m -> pickView(c, m, m?.let { liveAll[it.key] }) },
                        onLike = {
                            if (!requireLogin()) {
                                val like = !c.likedByMe
                                fun flip(on: Boolean) {
                                    items = items?.map {
                                        if (it.id == c.id) it.copy(likedByMe = on, likes = (it.likes + if (on) 1 else -1).coerceAtLeast(0)) else it
                                    }
                                }
                                flip(like)
                                scope.launch {
                                    try { Forum.setLike(c.id, like) } catch (e: ForumException) { flip(!like); error = e.message }
                                }
                            }
                        },
                        onReply = { if (!requireLogin()) open(c, c.id) },
                        onReport = { reason ->
                            if (!requireLogin()) scope.launch {
                                try {
                                    Forum.report(c.id, reason)
                                    reported = reported + c.id
                                    info = "Şikâyetin alındı, teşekkürler. Bu yorumu artık görmeyeceksin."
                                } catch (e: ForumException) { error = e.message }
                            }
                        },
                        onBlock = {
                            if (!requireLogin()) scope.launch {
                                try {
                                    Forum.block(c.userId, c.username)
                                    info = "${c.username} engellendi. Yorumlarını artık görmeyeceksin (Hesabım'dan kaldırabilirsin)."
                                } catch (e: ForumException) { error = e.message }
                            }
                        },
                        onDelete = {
                            scope.launch {
                                try {
                                    Forum.delete(c.id)
                                    items = items?.filter { it.id != c.id && it.parentId != c.id }
                                } catch (e: ForumException) { error = e.message }
                            }
                        },
                    )
                }
            }
        }
        if (loadingMore) item(key = "devam") {
            Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
            }
        }
    }
    member?.let { m -> stats[m.userId]?.let { st -> MemberCardDialog(m.username, st) { member = null } } }
}

/** Ortak forumda maç başlığı: "Süper Lig · 8 Ara" ve "Galatasaray – Fenerbahçe ›"; dokununca maçın forumu */
@Composable
internal fun FeedMatchHeader(key: String, m: Match?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val parts = key.split('|')
    val comp = m?.comp ?: Competition.entries.firstOrNull { it.code == parts.getOrNull(0) }
    val home = Names.display(m?.home ?: parts.getOrNull(2).orEmpty())
    val away = Names.display(m?.away ?: parts.getOrNull(3).orEmpty())
    // takım tribünü: "TRİBÜN" / "<takım> Tribünü"
    val tribune = Forum.tribuneTeam(key)
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().padding(top = 6.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(30.dp).clip(RoundedCornerShape(2.dp)).background(cs.primary))
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(
                (if (tribune != null) "Tribün" else listOfNotNull(comp?.title, m?.kickoff?.format(DAY)).joinToString(" · ")).uppercase(TR),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = cs.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (tribune != null) "${Names.display(tribune)} Tribünü" else "$home – $away",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(if (tribune != null) "Tribüne git ›" else "Foruma git ›", style = MaterialTheme.typography.labelMedium, color = cs.primary, fontWeight = FontWeight.SemiBold)
    }
}
