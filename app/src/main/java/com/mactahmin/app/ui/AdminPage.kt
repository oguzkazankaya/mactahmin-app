package com.mactahmin.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mactahmin.app.data.Admin
import com.mactahmin.app.data.Forum
import com.mactahmin.app.data.ForumException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Yönetim panelinin bütün verisi (sekme sayaçları da buradan) */
data class AdminData(
    val reports: List<Admin.Report> = emptyList(),
    val bugs: List<Admin.Bug> = emptyList(),
    val members: List<Admin.Member> = emptyList(),
    val comments: List<Admin.AdminComment> = emptyList(),
    /** ek dosya yolu -> geçici adres */
    val photos: Map<String, String> = emptyMap(),
    /** şikâyet edilen yorumların yazarlarının seviye sayıları ve profil fotoğrafları */
    val authors: Map<String, com.mactahmin.app.data.MemberStats> = emptyMap(),
)

/** Kartlardaki düğmelerin işlemleri (onay / engel pencereleri AdminPage'de) */
class AdminActions(
    val hide: (Long, Boolean) -> Unit = { _, _ -> },
    val deleteComment: (Long) -> Unit = {},
    val clearReports: (Long) -> Unit = {},
    val ban: (uid: String, username: String) -> Unit = { _, _ -> },
    val unban: (String) -> Unit = {},
    val setAdmin: (uid: String, username: String, make: Boolean) -> Unit = { _, _, _ -> },
    val status: (Long, String) -> Unit = { _, _ -> },
    val note: (Long, String) -> Unit = { _, _ -> },
    val deleteBug: (Admin.Bug) -> Unit = {},
    val openUrl: (String) -> Unit = {},
    /** süreli engelin geri sayımı bitti (anahtar: üye + bitiş): liste bir kez yenilenir, üye Üyeler sekmesine geçer */
    val banExpired: (String) -> Unit = {},
    /** uygunsuz profil fotoğrafını kaldır / uygunsuz adı değiştir (şikâyet sebebine göre kartta görünür) */
    val clearAvatar: (uid: String) -> Unit = {},
    val resetName: (uid: String, username: String) -> Unit = { _, _ -> },
)

private val ADMIN_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", java.util.Locale.forLanguageTag("tr"))
private val ADMIN_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale.forLanguageTag("tr"))
private val IST: ZoneId = ZoneId.of("Europe/Istanbul")

private fun OffsetDateTime?.adminTime(): String = this?.atZoneSameInstant(IST)?.format(ADMIN_TIME).orEmpty()

private fun permanent(t: OffsetDateTime) = t.year > 9000

/** Süreli engelde kalan süre (site admin.js left ve hesap sayacıyla aynı): "Kalan süre: 2 gün 05:12:33" */
internal fun banLeft(ms: Long): String {
    if (ms <= 0) return "Engel süresi doldu"
    val s = ms / 1000
    val d = s / 86400
    return "Kalan süre: $d gün " + String.format(java.util.Locale.ROOT, "%02d:%02d:%02d", s % 86400 / 3600, s % 3600 / 60, s % 60)
}

@Composable
private fun BanCountdown(until: OffsetDateTime, onExpired: () -> Unit) {
    val end = until.toInstant().toEpochMilli()
    val now by produceState(System.currentTimeMillis(), end) {
        while (value < end) {
            delay(1000 - value % 1000)
            value = System.currentTimeMillis()
        }
    }
    val done = now >= end
    LaunchedEffect(done) { if (done) onExpired() }
    Text(banLeft(end - now), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.error)
}

/** Sekmeler (masaüstü admin.html ve site admin.js ile aynı sıra) */
private val ADMIN_TABS = listOf("Şikâyetler", "İstek, öneri ve hatalar", "Üyeler", "Engelli üyeler", "Son yorumlar")

/**
 * Yönetim paneli (menü → AYARLAR → Yönetim paneli; yalnızca yöneticiye görünür): şikâyet edilen yorumlar, istek / öneri /
 * hata bildirimleri, üyeler, engelli üyeler, son yorumlar. Masaüstü sitedeki panelle aynı işlemler (data/Admin.kt).
 */
@Composable
fun AdminPage(openUrl: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<AdminData?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var tab by rememberSaveable { mutableStateOf(0) }
    var reload by remember { mutableStateOf(0) }
    var confirm by remember { mutableStateOf<Pair<String, suspend () -> String>?>(null) }
    var banOf by remember { mutableStateOf<Pair<String, String>?>(null) }
    var adminOf by remember { mutableStateOf<Triple<String, String, Boolean>?>(null) }
    var busy by remember { mutableStateOf(false) }

    if (!Forum.isAdmin) {
        EmptyState(Icons.Filled.Lock, "Erişim yok", "Bu sayfaya erişim yetkin yok.", Modifier.padding(top = 24.dp))
        return
    }

    LaunchedEffect(reload) {
        try {
            data = loadAdmin()
            error = null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // beklenmedik yanıt panelde hata olarak gösterilir, uygulama kapanmaz
            error = (e as? ForumException)?.message ?: "Panel yüklenemedi, biraz sonra tekrar dene"
        }
    }
    LaunchedEffect(message) {
        if (message != null) {
            delay(4000)
            message = null
        }
    }
    // işlem: sunucuya yazılır, sonra bütün liste yenilenir (sayaçlar da)
    fun run(work: suspend () -> String) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                message = try {
                    work() to true
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ((e as? ForumException)?.message ?: "Bir hata oluştu") to false
                }
                reload++
            } finally {
                busy = false
            }
        }
    }
    val me = Forum.myId
    val expiredSeen = remember { HashSet<String>() } // sunucu saati biraz gerideyse aynı engel için yenileme döngüsü olmasın
    val actions = AdminActions(
        hide = { id, v -> run { Admin.setHidden(id, v); if (v) "Yorum gizlendi." else "Yorum yeniden görünür (şikâyetleri de temizlendi)." } },
        deleteComment = { id -> confirm = "Yorum (ve yanıtları) silinsin mi?" to { Admin.deleteComment(id); "Yorum silindi." } },
        clearReports = { id -> run { Admin.clearReports(id); "Şikâyetler temizlendi, yorum yeniden görünür." } },
        ban = { uid, name -> if (uid == me) message = "Kendini engelleyemezsin." to false else banOf = uid to name },
        unban = { uid -> run { Admin.setBan(uid, null, null); "Engel kaldırıldı." } },
        // yöneticilik yanlışlıkla verilmesin / alınmasın: kartın ⋮ menüsünde, onay için kullanıcı adı yazılır
        setAdmin = { uid, name, make -> adminOf = Triple(uid, name, make) },
        status = { id, s -> run { Admin.setStatus(id, s); "Durum güncellendi." } },
        note = { id, n -> run { Admin.setNote(id, n); "Not kaydedildi." } },
        deleteBug = { b -> confirm = "Bildirim (ve fotoğrafları) silinsin mi?" to { Admin.deleteBug(b); "Bildirim silindi." } },
        openUrl = openUrl,
        banExpired = { key -> if (expiredSeen.add(key)) reload++ },
        clearAvatar = { uid -> confirm = "Üyenin profil fotoğrafı kaldırılsın mı?" to { Admin.clearAvatar(uid); "Profil fotoğrafı kaldırıldı." } },
        resetName = { uid, name ->
            confirm = "$name adı \"uye123456\" biçiminde yeni bir adla değiştirilsin mi? Yorumlarındaki ad da değişir." to {
                "Yeni adı: " + Admin.resetUsername(uid)
            }
        },
    )
    AdminContent(data, error, tab, { tab = it }, me, actions, message, onRefresh = { reload++ })

    confirm?.let { (text, work) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { confirm = null; run(work) }) { Text("Evet") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Vazgeç") } },
        )
    }
    adminOf?.let { (uid, name, make) ->
        AdminRoleDialog(name, make, onDismiss = { adminOf = null }) {
            adminOf = null
            run { Admin.setAdmin(uid, make); if (make) "Üye yönetici yapıldı." else "Yöneticilik kaldırıldı." }
        }
    }
    banOf?.let { (uid, name) ->
        BanDialog(name, onDismiss = { banOf = null }) { days, reason ->
            banOf = null
            run { Admin.setBan(uid, days, reason); if (days == 0) "Üye kalıcı olarak engellendi." else "Üye $days gün engellendi." }
        }
    }
}

private suspend fun loadAdmin(): AdminData = coroutineScope {
    val r = async { Admin.reports() }
    val b = async { Admin.maintain(Admin.bugs()) }
    val m = async { Admin.members() }
    val c = async { Admin.comments() }
    val bugs = b.await()
    val photos = runCatching { Admin.signedUrls(bugs.flatMap { it.attachments }) }.getOrDefault(emptyMap())
    val reports = r.await()
    val authors = Forum.memberStats(reports.map { it.userId }, fresh = true)
    AdminData(reports, bugs, m.await(), c.await(), photos, authors)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdminContent(
    data: AdminData?,
    error: String?,
    tab: Int,
    onTab: (Int) -> Unit,
    me: String?,
    actions: AdminActions,
    message: Pair<String, Boolean>? = null,
    onRefresh: () -> Unit = {},
) {
    val counts = data?.let { d ->
        listOf(d.reports.size, d.bugs.count { it.status == "yeni" }, d.members.count { it.bannedUntil == null }, d.members.count { it.bannedUntil != null }, 0)
    }
    // sekmeler arası yana kaydırma (maç sayfasındaki gibi HorizontalPager)
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = tab.coerceIn(0, ADMIN_TABS.lastIndex)) { ADMIN_TABS.size }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val onTabNow by androidx.compose.runtime.rememberUpdatedState(onTab)
    androidx.compose.runtime.LaunchedEffect(pager) {
        androidx.compose.runtime.snapshotFlow { pager.settledPage }.collect { onTabNow(it) }
    }
    Column(Modifier.fillMaxSize()) {
        PillTabRow(
            pager.currentPage,
            ADMIN_TABS.mapIndexed { i, t -> counts?.get(i)?.takeIf { it > 0 }?.let { "$t ($it)" } ?: t },
            { i -> scope.launch { pager.animateScrollToPage(i) } },
        )
        androidx.compose.foundation.pager.HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.Top,
            beyondViewportPageCount = 1,
        ) { tab ->
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            message?.let { (text, ok) ->
                item(key = "msg") {
                    Text(
                        text,
                        Modifier.fillMaxWidth()
                            .background(
                                (if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error).copy(alpha = 0.12f),
                                RoundedCornerShape(12.dp),
                            )
                            .padding(12.dp),
                        color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            when {
                data == null && error == null -> item(key = "yuk") {
                    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                data == null -> item(key = "hata") {
                    Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(error.orEmpty(), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                        Box(Modifier.padding(top = 12.dp)) { SoftChip("Tekrar dene", onRefresh) }
                    }
                }
                else -> {
                    val list: List<Any> = when (tab) {
                        0 -> data.reports
                        1 -> data.bugs
                        2 -> data.members.filter { it.bannedUntil == null } // engelliler yalnızca kendi sekmesinde
                        3 -> data.members.filter { it.bannedUntil != null }
                        else -> data.comments
                    }
                    item(key = "ust") {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "${list.size} kayıt",
                                Modifier.weight(1f),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            SoftChip("Yenile", onRefresh)
                        }
                    }
                    if (list.isEmpty()) item(key = "bos") {
                        InfoCard(
                            when (tab) {
                                0 -> "Şikâyet edilen yorum yok."
                                1 -> "İstek, öneri ya da hata bildirimi yok."
                                2 -> "Üye yok."
                                3 -> "Engelli üye yok."
                                else -> "Henüz yorum yok."
                            },
                        )
                    }
                    items(list, key = {
                        when (it) {
                            is Admin.Report -> "r${it.id}"
                            is Admin.Bug -> "b${it.id}"
                            is Admin.Member -> "m${it.id}"
                            is Admin.AdminComment -> "c${it.id}"
                            else -> it.hashCode().toString()
                        }
                    }) { x ->
                        when (x) {
                            is Admin.Report -> ReportCard(x, me, actions, data.authors[x.userId])
                            is Admin.Bug -> BugCard(x, data.photos, actions)
                            is Admin.Member -> MemberCard(x, me, actions)
                            is Admin.AdminComment -> CommentCard(x, actions, data.members.firstOrNull { m -> m.id == x.userId })
                        }
                    }
                }
            }
        }
        }
    }
}

/** Küçük durum etiketi: yeşil (görünür, onaylı, yönetici), kırmızı (gizli, engelli), nötr */
@Composable
private fun Pill(text: String, tone: Int = 0) {
    val cs = MaterialTheme.colorScheme
    val c = when (tone) {
        1 -> cs.primary
        -1 -> cs.error
        else -> cs.onSurfaceVariant
    }
    Text(
        text,
        Modifier.background(c.copy(alpha = 0.12f), RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp),
        color = c,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
    )
}

@Composable
private fun Meta(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun DangerChip(text: String, onClick: () -> Unit) {
    SoftChip(text, onClick, leading = {
        Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.error, androidx.compose.foundation.shape.CircleShape))
    })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AdminCard(content: @Composable () -> Unit) {
    SoftCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReportCard(c: Admin.Report, me: String?, a: AdminActions, author: com.mactahmin.app.data.MemberStats? = null) = AdminCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (author != null) {
            MemberAvatar(c.username, author, 40.dp)
            Spacer(Modifier.width(10.dp))
        }
        Text(c.username, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
    Meta(Admin.matchName(c.matchKey) + " · " + c.createdAt.adminTime())
    Text(c.body, style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Pill("${c.reportCount} şikâyet", -1)
        c.reasons.forEach { Pill(it) }
        if (c.hidden) Pill("Gizli", -1) else Pill("Görünür", 1)
        if (c.banned) Pill("Üye engelli", -1)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // yönetici, yöneticilerin ve Supervisor'ın yorumlarına / hesabına dokunamaz (Supervisor dokunur; admin_v48.sql)
        val touch = Admin.canTouch(c.userId, c.authorAdmin, c.authorSupervisor, me)
        val own = c.userId == me
        if (touch || own) {
            SoftChip(if (c.hidden) "Göster" else "Gizle", { a.hide(c.id, !c.hidden) })
            DangerChip("Sil") { a.deleteComment(c.id) }
        }
        SoftChip("Şikâyetleri temizle", { a.clearReports(c.id) })
        if (touch && REPORT_PHOTO in c.reasons && author?.avatar != null) DangerChip("Fotoğrafı kaldır") { a.clearAvatar(c.userId) }
        if (touch && REPORT_NAME in c.reasons) DangerChip("Adı değiştir") { a.resetName(c.userId, c.username) }
        if (touch) {
            if (c.banned) SoftChip("Engeli kaldır", { a.unban(c.userId) }) else DangerChip("Üyeyi engelle") { a.ban(c.userId, c.username) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BugCard(b: Admin.Bug, photos: Map<String, String>, a: AdminActions) = AdminCard {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(b.createdAt.adminTime(), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Pill(b.status, if (b.status == "yeni") -1 else if (b.status == "inceleniyor") 0 else 1)
    }
    Text(b.body, style = MaterialTheme.typography.bodyMedium)
    if (b.attachments.isNotEmpty()) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            b.attachments.forEach { p ->
                val url = photos[p]
                if (url != null) RemoteThumb(url) { a.openUrl(url) } else Meta("(görsel silindi)")
            }
        }
    }
    val from = listOfNotNull(
        b.contact,
        listOfNotNull(b.source.takeIf { it.isNotEmpty() }, b.appVersion?.let { "v$it" }).joinToString(" · ").takeIf { it.isNotEmpty() },
        b.device,
    )
    from.forEach { Meta(it) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Admin.STATUSES.forEach { s -> SoftChip(s, { if (s != b.status) a.status(b.id, s) }, selected = s == b.status) }
    }
    b.closedAt?.takeIf { b.attachments.isNotEmpty() }?.let { closed ->
        Meta("Fotoğraflar " + closed.plusDays(7).atZoneSameInstant(IST).format(ADMIN_TIME) + " sonrasında silinir")
    }
    var note by rememberSaveable(b.id, b.note) { mutableStateOf(b.note.orEmpty()) }
    OutlinedTextField(
        note,
        { note = it.take(2000) },
        Modifier.fillMaxWidth(),
        label = { Text("Not") },
        minLines = 2,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (note.trim() != b.note.orEmpty().trim()) SoftChip("Notu kaydet", { a.note(b.id, note) })
        DangerChip("Sil") { a.deleteBug(b) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemberCard(m: Admin.Member, me: String?, a: AdminActions) = AdminCard {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(m.username, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            if (m.isSupervisor) Pill("Supervisor", 1) else if (m.isAdmin) Pill("yönetici", 1)
            if (m.id == me) Pill("sen")
        }
        // yöneticilik işlemi göze batmasın, yanlışlıkla basılmasın: ⋮ menüsünde (onayda kullanıcı adı yazılır);
        // yönetici yapma / yöneticiliği alma yalnızca Supervisor'ın (admin_v48.sql)
        if (m.id != me && Forum.isSupervisor && !m.isSupervisor) {
            var open by remember { mutableStateOf(false) }
            Box {
                androidx.compose.material3.IconButton(onClick = { open = true }, modifier = Modifier.size(32.dp)) {
                    androidx.compose.material3.Icon(
                        ThemeIcons.More,
                        contentDescription = "Diğer işlemler",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                androidx.compose.material3.DropdownMenu(open, { open = false }) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(if (m.isAdmin) "Yöneticiliği kaldır" else "Yönetici yap") },
                        onClick = { open = false; a.setAdmin(m.id, m.username, !m.isAdmin) },
                    )
                }
            }
        }
    }
    if (m.email.isNotEmpty()) Meta(m.email)
    listOfNotNull(
        m.createdAt?.let { "Kayıt " + it.adminTime() },
        m.lastSignIn?.let { "son giriş " + it.adminTime() },
    ).joinToString(" · ").takeIf { it.isNotEmpty() }?.let { Meta(it) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (m.confirmed) Pill("onaylı", 1) else Pill("onaysız")
        Pill("${m.commentCount} yorum")
        m.bannedUntil?.let { u ->
            Pill("Engelli · " + if (permanent(u)) "kalıcı" else u.atZoneSameInstant(IST).format(ADMIN_DAY) + " tarihine kadar", -1)
        }
        m.deleteAt?.let { Pill(it.atZoneSameInstant(IST).format(ADMIN_DAY) + " silinecek", -1) }
    }
    m.bannedUntil?.takeIf { !permanent(it) }?.let { u -> BanCountdown(u) { a.banExpired(m.id + "@" + u) } }
    m.banReason?.takeIf { m.bannedUntil != null }?.let { Meta("Sebep: $it") }
    if (Admin.canTouch(m.id, m.isAdmin, m.isSupervisor, me)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (m.bannedUntil != null) SoftChip("Engeli kaldır", { a.unban(m.id) })
            else DangerChip("Engelle") { a.ban(m.id, m.username) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CommentCard(c: Admin.AdminComment, a: AdminActions, author: Admin.Member? = null) = AdminCard {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(c.username, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        if (c.reply) Pill("yanıt")
        if (c.hidden) Pill("Gizli", -1) else Pill("Görünür", 1)
    }
    Meta(Admin.matchName(c.matchKey) + " · " + c.createdAt.adminTime())
    Text(c.body, style = MaterialTheme.typography.bodyMedium)
    // yöneticilerin ve Supervisor'ın yorumlarına yalnızca Supervisor dokunur (kendi yorumu hariç)
    if (c.userId == Forum.myId || author == null || Admin.canTouch(c.userId, author.isAdmin, author.isSupervisor)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SoftChip(if (c.hidden) "Göster" else "Gizle", { a.hide(c.id, !c.hidden) })
            DangerChip("Sil") { a.deleteComment(c.id) }
        }
    }
}

/** Bildirim fotoğrafının küçük önizlemesi (geçici bağlantıdan; dokununca tarayıcıda açılır) */
@Composable
private fun RemoteThumb(url: String, onClick: () -> Unit) {
    val img by produceState<ImageBitmap?>(null, url) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val c = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                try {
                    c.connectTimeout = 15_000
                    c.readTimeout = 20_000
                    val bytes = c.inputStream.use { it.readBytes() }
                    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                    var sample = 1
                    while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 240) sample *= 2
                    android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.size, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
                        ?.asImageBitmap()
                } finally {
                    c.disconnect()
                }
            }.getOrNull()
        }
    }
    Box(
        Modifier.size(72.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surfaceVariant).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        img?.let { Image(it, contentDescription = "Ek fotoğraf", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}

/** Yönetici yapma / yöneticiliği kaldırma onayı: üyenin kullanıcı adı aynen yazılmadan onaylanamaz */
@Composable
private fun AdminRoleDialog(username: String, make: Boolean, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    val ok = typed.trim() == username
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (make) "Yönetici yap" else "Yöneticiliği kaldır") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (make) "$username yönetici olursa bu paneli kullanabilir: yorumları gizleyip silebilir, üyeleri engelleyebilir."
                    else "$username artık bu paneli kullanamayacak.",
                )
                OutlinedTextField(
                    typed,
                    { typed = it.take(40) },
                    Modifier.fillMaxWidth(),
                    label = { Text("Onaylamak için kullanıcı adını yaz") },
                    placeholder = { Text(username) },
                    singleLine = true,
                )
            }
        },
        confirmButton = { TextButton(enabled = ok, onClick = onConfirm) { Text(if (make) "Yönetici yap" else "Kaldır") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

/** Üye engelleme: süre (gün; 0 kalıcı) ve üyenin göreceği sebep */
@Composable
private fun BanDialog(username: String, onDismiss: () -> Unit, onBan: (Int, String?) -> Unit) {
    var days by remember { mutableStateOf("7") }
    var reason by remember { mutableStateOf("") }
    val n = days.trim().toIntOrNull()?.takeIf { it in 0..36500 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("$username engellensin") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    days,
                    { days = it.filter(Char::isDigit).take(5) },
                    Modifier.fillMaxWidth(),
                    label = { Text("Engel süresi (gün)") },
                    supportingText = { Text("Kalıcı engel için 0 yaz") },
                    singleLine = true,
                    isError = n == null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(
                    reason,
                    { reason = it.take(300) },
                    Modifier.fillMaxWidth(),
                    label = { Text("Engel sebebi (üye görür, isteğe bağlı)") },
                    placeholder = { Text("Küfürlü yorum") },
                    supportingText = { Text("Üye şöyle görür: \"${reason.trim().trimEnd('.', '!', '?', ' ').ifEmpty { "Küfürlü yorum" }} nedeniyle hesabın … engellendi.\"") },
                )
            }
        },
        confirmButton = { TextButton(enabled = n != null, onClick = { n?.let { onBan(it, reason) } }) { Text("Engelle", color = if (n != null) MaterialTheme.colorScheme.error else Color.Unspecified) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}
