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
import androidx.compose.foundation.layout.widthIn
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
import com.mactahmin.app.data.AdminPerm
import com.mactahmin.app.data.NameFrames
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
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
    /** yetkili rolleri (Admin'e hepsi, atama yetkilisine verebilecekleri; supabase/roles_v51.sql) */
    val roles: List<Admin.Role> = emptyList(),
    /** yetkililer ve işlem sayıları (yalnızca Admin) */
    val staff: List<Admin.Staff> = emptyList(),
)

/**
 * Paneli açan yöneticinin yetkileri (supabase/roles_v51.sql): sekmeler ve kartlardaki düğmeler yalnızca bunlara göre görünür
 * (yetkiyi sunucu da denetler). Supervisor her şeye yetkili.
 */
class AdminScope(val perms: Set<String>, val supervisor: Boolean, val roles: List<Admin.Role> = emptyList()) {
    fun can(p: String): Boolean = supervisor || p in perms

    /**
     * Bu üyeye yetki verip rolünü değiştirebilir / yetkisini kaldırabilir mi (roles_v51.sql admin_set_role ile aynı):
     * Admin herkese (kendisi hariç); "atama" yetkili (Supervisor) yalnızca engelsiz üyelere ve kendi atadığı moderatörlere.
     */
    fun canAssign(m: Admin.Member, me: String?): Boolean = m.id != me && !m.isSupervisor && when {
        supervisor -> true
        !can("atama") || roles.none { it.assignable } -> false
        m.bannedUntil?.isAfter(OffsetDateTime.now()) == true -> false
        m.isAdmin -> m.appointedBy == me && roles.any { it.id == m.roleId && it.assignable }
        else -> true
    }
    val comments: Boolean get() = can("gizle") || can("sil") || can("engel")
    val reports: Boolean get() = comments || can("ad") || can("foto")
    fun tabs(): List<AdminTab> = AdminTab.entries.filter {
        when (it) {
            AdminTab.REPORTS -> reports
            AdminTab.BUGS -> can("istek")
            AdminTab.MEMBERS -> can("uyeler") || can("atama")
            AdminTab.BANNED -> can("engel") || can("uyeler")
            AdminTab.COMMENTS -> comments
            AdminTab.ROLES, AdminTab.STAFF, AdminTab.MEDIA -> supervisor
        }
    }
}

private val LocalAdminScope = androidx.compose.runtime.staticCompositionLocalOf { AdminScope(emptySet(), false) }

/** Sekmeler (masaüstü admin.html ve site admin.js ile aynı sıra); Roller yalnızca Supervisor'da */
enum class AdminTab(val title: String) {
    REPORTS("Şikâyetler"), BUGS("İstek, öneri ve hatalar"), MEMBERS("Üyeler"), BANNED("Engelli üyeler"), COMMENTS("Son yorumlar"), ROLES("Roller"), STAFF("Yetkililer"), MEDIA("Görseller")
}

/** Kartlardaki düğmelerin işlemleri (onay / engel pencereleri AdminPage'de) */
class AdminActions(
    val hide: (Long, Boolean) -> Unit = { _, _ -> },
    val deleteComment: (Long) -> Unit = {},
    val clearReports: (Long) -> Unit = {},
    val ban: (uid: String, username: String) -> Unit = { _, _ -> },
    val unban: (String) -> Unit = {},
    /** yetki ver / rolünü değiştir (rol listesi), yetkisini kaldır; rol ekle (null) / düzenle yalnızca Admin */
    val assignRole: (Admin.Member) -> Unit = {},
    val removeAdmin: (uid: String, username: String) -> Unit = { _, _ -> },
    val editRole: (Admin.Role?) -> Unit = {},
    val status: (Long, String) -> Unit = { _, _ -> },
    val note: (Long, String) -> Unit = { _, _ -> },
    val deleteBug: (Admin.Bug) -> Unit = {},
    val openUrl: (String) -> Unit = {},
    /** süreli engelin geri sayımı bitti (anahtar: üye + bitiş): liste bir kez yenilenir, üye Üyeler sekmesine geçer */
    val banExpired: (String) -> Unit = {},
    /** uygunsuz profil fotoğrafını kaldır / uygunsuz adı değiştir (şikâyet sebebine göre kartta görünür) */
    val clearAvatar: (uid: String) -> Unit = {},
    val resetName: (uid: String, username: String) -> Unit = { _, _ -> },
    /** yetkili profilini aç (Yetkililer sekmesi, yalnızca Admin) */
    val openStaff: (uid: String, username: String) -> Unit = { _, _ -> },
    /** görsel anahtarı (Görseller sekmesi, yalnızca Admin): "logos" / "photos" */
    val setMedia: (key: String, on: Boolean) -> Unit = { _, _ -> },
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

/**
 * Yönetim paneli (menü → AYARLAR → Yönetim paneli; yalnızca yöneticiye görünür): şikâyet edilen yorumlar, istek / öneri /
 * hata bildirimleri, üyeler, engelli üyeler, son yorumlar. Masaüstü sitedeki panelle aynı işlemler (data/Admin.kt).
 */
@Composable
fun AdminPage(openStaff: (String, String) -> Unit = { _, _ -> }, openUrl: (String) -> Unit) {
    val scope = rememberCoroutineScope()
    var data by remember { mutableStateOf<AdminData?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    var tab by rememberSaveable { mutableStateOf(0) }
    var reload by remember { mutableStateOf(0) }
    var confirm by remember { mutableStateOf<Pair<String, suspend () -> String>?>(null) }
    var banOf by remember { mutableStateOf<Pair<String, String>?>(null) }
    var assignOf by remember { mutableStateOf<Admin.Member?>(null) }
    var removeOf by remember { mutableStateOf<Pair<String, String>?>(null) }
    // rol düzenleme penceresi: first = açık mı, second = düzenlenen rol (null: yeni rol)
    var roleEdit by remember { mutableStateOf<Pair<Boolean, Admin.Role?>>(false to null) }
    var busy by remember { mutableStateOf(false) }

    if (!Forum.isAdmin) {
        EmptyState(Icons.Filled.Lock, "Erişim yok", "Bu sayfaya erişim yetkin yok.", Modifier.padding(top = 24.dp))
        return
    }

    LaunchedEffect(reload) {
        try {
            Forum.refreshAdmin() // yetkiler değişmiş olabilir (Supervisor rolü değiştirdi)
            data = loadAdmin(AdminScope(Forum.adminPerms, Forum.isSupervisor))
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
        assignRole = { m -> assignOf = m },
        removeAdmin = { uid, name -> removeOf = uid to name },
        editRole = { r -> roleEdit = true to r },
        status = { id, s -> run { Admin.setStatus(id, s); "Durum güncellendi." } },
        note = { id, n -> run { Admin.setNote(id, n); "Not kaydedildi." } },
        deleteBug = { b -> confirm = "Bildirim (ve fotoğrafları) silinsin mi?" to { Admin.deleteBug(b); "Bildirim silindi." } },
        openUrl = openUrl,
        openStaff = openStaff,
        setMedia = { key, on ->
            run {
                Admin.setFlag(key, on)
                with(com.mactahmin.app.data.MediaSwitch) { apply(if (key == "logos") on else remoteLogos, if (key == "photos") on else remotePhotos) }
                val what = if (key == "logos") "Takım ve lig logoları" else "Oyuncu fotoğrafları"
                if (on) "$what açıldı." else "$what gizlendi."
            }
        },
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
    assignOf?.let { m ->
        RoleAssignDialog(m, data?.roles.orEmpty(), onDismiss = { assignOf = null }) { rid ->
            assignOf = null
            run { Admin.setRole(m.id, rid); if (m.isAdmin) "Rolü değiştirildi." else "Üyeye yetki verildi." }
        }
    }
    removeOf?.let { (uid, name) ->
        AdminRoleDialog(name, onDismiss = { removeOf = null }) {
            removeOf = null
            run { Admin.setRole(uid, null); "Yetkisi kaldırıldı." }
        }
    }
    if (roleEdit.first) {
        val r = roleEdit.second
        RoleEditDialog(
            r,
            onDismiss = { roleEdit = false to null },
            onDelete = r?.let { role -> { roleEdit = false to null; confirm = "\"${role.name}\" rolü silinsin mi?" to { Admin.deleteRole(role.id); "Rol silindi." } } },
        ) { name, frame, perms, assignable ->
            roleEdit = false to null
            run { Admin.saveRole(r?.id, name, frame, perms, assignable); if (r == null) "Rol eklendi." else "Rol kaydedildi." }
        }
    }
    banOf?.let { (uid, name) ->
        BanDialog(name, onDismiss = { banOf = null }) { days, reason ->
            banOf = null
            run { Admin.setBan(uid, days, reason); if (days == 0) "Üye kalıcı olarak engellendi." else "Üye $days gün engellendi." }
        }
    }
}

/** Yalnızca yetkili olunan bölümler istenir (diğerlerini sunucu zaten vermez) */
private suspend fun loadAdmin(s: AdminScope): AdminData = coroutineScope {
    val r = async { if (s.reports) Admin.reports() else emptyList() }
    val b = async { if (s.can("istek")) Admin.maintain(Admin.bugs()) else emptyList() }
    val m = async { Admin.members() }
    val c = async { if (s.comments) Admin.comments() else emptyList() }
    // roles_v51.sql uygulanmadan önce bu fonksiyonlar yok: panelin geri kalanı yine açılır
    val ro = async { if (s.can("atama")) runCatching { Admin.roles() }.getOrDefault(emptyList()) else emptyList() }
    val sf = async { if (s.supervisor) runCatching { Admin.staff() }.getOrDefault(emptyList()) else emptyList() }
    if (s.supervisor) runCatching { com.mactahmin.app.data.MediaSwitch.refresh() } // Görseller sekmesi güncel değeri göstersin
    val bugs = b.await()
    val photos = runCatching { Admin.signedUrls(bugs.flatMap { it.attachments }) }.getOrDefault(emptyMap())
    val reports = r.await()
    val authors = Forum.memberStats(reports.map { it.userId }, fresh = true)
    AdminData(reports, bugs, m.await(), c.await(), photos, authors, ro.await(), sf.await())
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
    scope0: AdminScope = AdminScope(Forum.adminPerms, Forum.isSupervisor),
) = androidx.compose.runtime.CompositionLocalProvider(
    LocalAdminScope provides AdminScope(scope0.perms, scope0.supervisor, data?.roles.orEmpty()),
) {
    val tabs = scope0.tabs()
    if (tabs.isEmpty()) {
        EmptyState(Icons.Filled.Lock, "Yetkin yok", "Rolünde henüz bir yetki yok. Admin açabilir.", Modifier.padding(top = 24.dp))
        return@CompositionLocalProvider
    }
    fun count(t: AdminTab, d: AdminData): Int = when (t) {
        AdminTab.REPORTS -> d.reports.size
        AdminTab.BUGS -> d.bugs.count { it.status == "yeni" }
        AdminTab.MEMBERS -> d.members.count { it.bannedUntil == null }
        AdminTab.BANNED -> d.members.count { it.bannedUntil != null }
        else -> 0
    }
    // sekmeler arası yana kaydırma (maç sayfasındaki gibi HorizontalPager)
    val pager = androidx.compose.foundation.pager.rememberPagerState(initialPage = tab.coerceIn(0, tabs.lastIndex)) { tabs.size }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val onTabNow by androidx.compose.runtime.rememberUpdatedState(onTab)
    androidx.compose.runtime.LaunchedEffect(pager) {
        androidx.compose.runtime.snapshotFlow { pager.settledPage }.collect { onTabNow(it) }
    }
    // ilk sekmede değilken kenardan sağa kaydırma panelden çıkmaz, önceki sekmeye geçer (ilk sekmede panelden çıkar)
    val edgeYield = LocalEdgeYield.current
    androidx.compose.runtime.DisposableEffect(pager, edgeYield) {
        edgeYield.page = Page.Admin
        edgeYield.test = { pager.currentPage > 0 }
        onDispose {
            if (edgeYield.page == Page.Admin) {
                edgeYield.page = null
                edgeYield.test = { false }
            }
        }
    }
    Column(Modifier.fillMaxSize()) {
        PillTabRow(
            pager.currentPage,
            tabs.map { t -> data?.let { count(t, it) }?.takeIf { it > 0 }?.let { "${t.title} ($it)" } ?: t.title },
            { i -> scope.launch { pager.animateScrollToPage(i) } },
        )
        androidx.compose.foundation.pager.HorizontalPager(
            state = pager,
            modifier = Modifier.fillMaxSize(),
            verticalAlignment = Alignment.Top,
            beyondViewportPageCount = 1,
        ) { page ->
        val tab = tabs[page.coerceIn(0, tabs.lastIndex)]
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
            // sınırlı yetkili yönetici neler yapabildiğini görür
            if (!scope0.supervisor && !AdminPerm.ALL.all { it.key in scope0.perms }) item(key = "yetki") {
                InfoCard("Yetkilerin: ${AdminPerm.summary(scope0.perms).lowercase(TR)}. Diğer işleri Admin açabilir.")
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
                tab == AdminTab.ROLES -> {
                    item(key = "roller") { RolesTable(data.roles) { actions.editRole(it) } }

                    item(key = "yeni") {
                        Box(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                                .border(1.5.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
                                .clickable { actions.editRole(null) }.padding(14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("+ Yeni rol", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                tab == AdminTab.MEDIA -> item(key = "gorseller") { MediaSwitches(actions.setMedia) }
                tab == AdminTab.STAFF -> item(key = "yetkililer") { StaffTeams(data.staff, data.roles) { s -> actions.openStaff(s.id, s.username) } }
                else -> {
                    val list: List<Any> = when (tab) {
                        AdminTab.REPORTS -> data.reports
                        AdminTab.BUGS -> data.bugs
                        AdminTab.MEMBERS -> data.members.filter { it.bannedUntil == null } // engelliler yalnızca kendi sekmesinde
                        AdminTab.BANNED -> data.members.filter { it.bannedUntil != null }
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
                                AdminTab.REPORTS -> "Şikâyet edilen yorum yok."
                                AdminTab.BUGS -> "İstek, öneri ya da hata bildirimi yok."
                                AdminTab.MEMBERS -> "Üye yok."
                                AdminTab.BANNED -> "Engelli üye yok."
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
        // yalnızca rolün yetkili olduğu düğmeler (supabase/roles_v51.sql)
        val s = LocalAdminScope.current
        val touch = Admin.canTouch(c.userId, c.authorAdmin, c.authorSupervisor, me)
        val own = c.userId == me
        // gizleme / şikâyet temizleme yetkilinin kendi yorumunda da yalnızca Admin'e (sunucuda "yönetici yorum gizler": yetkili yorumuna yalnızca Admin)
        val hide = (touch || (own && s.supervisor)) && s.can("gizle")
        if (hide) SoftChip(if (c.hidden) "Göster" else "Gizle", { a.hide(c.id, !c.hidden) })
        if (own || (touch && s.can("sil"))) DangerChip("Sil") { a.deleteComment(c.id) }
        if (hide) SoftChip("Şikâyetleri temizle", { a.clearReports(c.id) })
        if (touch && s.can("foto") && REPORT_PHOTO in c.reasons && author?.avatar != null) DangerChip("Fotoğrafı kaldır") { a.clearAvatar(c.userId) }
        if (touch && s.can("ad") && REPORT_NAME in c.reasons) DangerChip("Adı değiştir") { a.resetName(c.userId, c.username) }
        if (touch && s.can("engel")) {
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
            // Admin taçlı Altın, yetkili rolünün renginde çerçeveli ad; rol adı yanında
            MemberName(
                m.username,
                m.frame ?: if (m.isSupervisor) NameFrames.SUPERVISOR else null,
                m.isSupervisor,
                MaterialTheme.typography.titleSmall,
                FontWeight.Bold,
                Modifier.weight(1f, fill = false),
            )
            // Admin'in taçlı rozeti yeter (adı da "Admin"); yetkilide rolünün adı
            if (m.isAdmin && !m.isSupervisor) Pill(m.roleName ?: "yetkili", 1)
            if (m.id == me) Pill("sen")
        }
        // yetki işlemi göze batmasın, yanlışlıkla basılmasın: ⋮ menüsünde (yetki verirken / kaldırırken kullanıcı adı yazılır);
        // Admin herkese, Supervisor ("atama") yalnızca moderatör verir / kaldırır (roles_v51.sql)
        val sc = LocalAdminScope.current
        if (sc.canAssign(m, me)) {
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
                    // verebileceği başka rol yoksa "Rolünü değiştir" çıkmaz
                    val choices = sc.roles.filter { sc.supervisor || it.assignable }
                    if (!m.isAdmin || choices.any { it.id != m.roleId }) androidx.compose.material3.DropdownMenuItem(
                        text = { Text(if (m.isAdmin) "Rolünü değiştir" else "Yetki ver") },
                        onClick = { open = false; a.assignRole(m) },
                    )
                    if (m.isAdmin) androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Yetkisini kaldır", color = MaterialTheme.colorScheme.error) },
                        onClick = { open = false; a.removeAdmin(m.id, m.username) },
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
    if (Admin.canTouch(m.id, m.isAdmin, m.isSupervisor, me) && LocalAdminScope.current.can("engel")) {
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
    val s = LocalAdminScope.current
    val own = c.userId == Forum.myId
    if (own || author == null || Admin.canTouch(c.userId, author.isAdmin, author.isSupervisor)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (s.can("gizle") && (!own || s.supervisor)) SoftChip(if (c.hidden) "Göster" else "Gizle", { a.hide(c.id, !c.hidden) })
            if (own || s.can("sil")) DangerChip("Sil") { a.deleteComment(c.id) }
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

/** Yetkisini kaldırma onayı: üyenin kullanıcı adı aynen yazılmadan onaylanamaz */
@Composable
private fun AdminRoleDialog(username: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    var typed by remember { mutableStateOf("") }
    val ok = typed.trim() == username
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Yetkisini kaldır") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("$username artık bu paneli kullanamayacak; adındaki çerçeve de kalkar.")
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
        confirmButton = { TextButton(enabled = ok, onClick = onConfirm) { Text("Kaldır") } },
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

/**
 * Roller tablosu (yalnızca Admin): satırlarda yetkiler, sütunlarda roller (rengiyle). Kaç kişide olduğu Yetkililer
 * sekmesinin başında, Supervisor'ın verip veremeyeceği yalnızca rol düzenleme penceresinde (kullanıcı kararı).
 * Rol başlığına dokununca düzenlenir. Çok rol olursa tablo yana kayar.
 */
@Composable
private fun RolesTable(roles: List<Admin.Role>, onEdit: (Admin.Role) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val colW = 68.dp
    SoftCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🔒", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.width(6.dp))
                Text("Bu tabloyu yalnızca Admin görür", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            }
            if (roles.isEmpty()) {
                Text("Henüz rol yok.", Modifier.padding(vertical = 12.dp), color = cs.onSurfaceVariant)
                return@Column
            }
            val hs = androidx.compose.foundation.rememberScrollState()
            // rol çok olunca da yetki adlarına en az 120dp kalır (kaydırılan sütunlar önce ölçülür)
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
            val maxCols = (maxWidth - 120.dp).coerceAtLeast(colW)
            Row {
                // yetki adları sabit, rol sütunları yana kayar
                Column(Modifier.weight(1f)) {
                    Box(Modifier.height(64.dp), contentAlignment = Alignment.BottomStart) {
                        Text("YETKİ", Modifier.padding(bottom = 6.dp), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = cs.primary, letterSpacing = 0.8.sp)
                    }
                    AdminPerm.ALL.forEach { p ->
                        Box(Modifier.height(40.dp), contentAlignment = Alignment.CenterStart) {
                            Text(p.label, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                        }
                    }
                }
                Row(Modifier.widthIn(max = maxCols).horizontalScroll(hs)) {
                    roles.forEach { r ->
                        Column(
                            Modifier.width(colW).clip(RoundedCornerShape(12.dp)).clickable { onEdit(r) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Column(Modifier.height(64.dp).padding(bottom = 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                                FrameDot(r.frame, 26.dp)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    r.name,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    maxLines = 2,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                    lineHeight = 12.sp,
                                )
                            }
                            AdminPerm.ALL.forEach { p ->
                                Box(Modifier.height(40.dp), contentAlignment = Alignment.Center) {
                                    if (p.key in r.perms) Text("✓", color = cs.primary, fontWeight = FontWeight.Black)
                                    else Text("—", color = cs.onSurfaceVariant.copy(alpha = 0.45f))
                                }
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

/**
 * Yetkililer sekmesi (yalnızca Admin): hangi Supervisor kime yetki verdi. Admin, her Supervisor kendi kartında ekibiyle
 * (moderatörleri girintili), Admin tarafından seçilenler, eski yetkililer; satıra dokununca yetkili profili (işlem geçmişi).
 * Supervisor = rolünde "atama" yetkisi olan (supabase/roles_v51.sql appointed_by; kullanıcı kararı).
 */
@Composable
private fun StaffTeams(staff: List<Admin.Staff>, roles: List<Admin.Role>, onOpen: (Admin.Staff) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val leadRoles = roles.filter { "atama" in it.perms }.map { it.name }.toSet()
    val active = staff.filter { it.active }
    val top = active.filter { it.isTop }
    val leads = active.filter { !it.isTop && it.roleName in leadRoles }
    val teams = active.filter { it.appointedBy != null }.groupBy { it.appointedBy }
    val leadIds = leads.map { it.id }.toSet()
    val byAdmin = active.filter { !it.isTop && it.id !in leadIds && (it.appointedBy == null || it.appointedBy !in leadIds) }
    val former = staff.filter { !it.active }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (staff.isEmpty()) InfoCard("Henüz yetkili yok.")
        @Composable
        fun divider() = androidx.compose.material3.HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = cs.outlineVariant.copy(alpha = 0.5f))
        top.forEach { a -> SoftCard(Modifier.fillMaxWidth()) { StaffRow(a) { onOpen(a) } } }
        // rollere göre kaç kişi (en yetkili rol başta); Admin tek kişi, sayılmaz
        val counted = active.filter { !it.isTop }
        if (roles.isNotEmpty()) ThemedSection("Rollere göre", padding = 6.dp, trailing = "${counted.size} yetkili") {
            roles.sortedByDescending { it.perms.size }.forEachIndexed { i, r ->
                if (i > 0) divider()
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    FrameDot(r.frame, 22.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(r.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    Text("${counted.count { it.roleName == r.name }} kişi", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
        leads.forEach { l ->
            val mods = teams[l.id].orEmpty()
            ThemedSection("${l.username} ekibi", padding = 6.dp, trailing = "${mods.size} kişi") {
                StaffRow(l) { onOpen(l) }
                mods.forEach { m -> divider(); StaffRow(m, indent = true) { onOpen(m) } }
                if (mods.isEmpty()) Text(
                    "Henüz kimseye yetki vermedi.",
                    Modifier.padding(start = 32.dp, end = 16.dp, bottom = 10.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }
        if (byAdmin.isNotEmpty()) ThemedSection("Admin tarafından seçilenler", padding = 6.dp, trailing = "${byAdmin.size} kişi") {
            byAdmin.forEachIndexed { i, m -> if (i > 0) divider(); StaffRow(m) { onOpen(m) } }
        }
        if (former.isNotEmpty()) ThemedSection("Eski yetkililer", padding = 6.dp, trailing = "${former.size} kişi") {
            former.forEachIndexed { i, m -> if (i > 0) divider(); StaffRow(m) { onOpen(m) } }
        }
    }
}

/**
 * Görseller sekmesi (yalnızca Admin; supabase/media_v52.sql): API'den gelen resmi görseller sürüm çıkarmadan gizlenir /
 * açılır. Uygulama ve site birkaç dakika içinde uyar (data/MediaSwitch.kt); üyelerin profil fotoğrafları etkilenmez.
 */
@Composable
private fun MediaSwitches(onSet: (String, Boolean) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val m = com.mactahmin.app.data.MediaSwitch
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        ThemedSection("Resmi görseller", padding = 6.dp) {
            listOf(
                Triple("logos", "Takım ve lig logoları", if (m.remoteLogos) "Gösteriliyor" else "Gizli: takımlarda baş harfli arma"),
                Triple("photos", "Oyuncu fotoğrafları", if (m.remotePhotos) "Gösteriliyor" else "Gizli: baş harfler"),
            ).forEachIndexed { i, (key, title, sub) ->
                if (i > 0) androidx.compose.material3.HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = cs.outlineVariant.copy(alpha = 0.5f))
                val on = if (key == "logos") m.remoteLogos else m.remotePhotos
                Row(
                    Modifier.fillMaxWidth().clickable { onSet(key, !on) }.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
                        Text(sub, style = MaterialTheme.typography.bodySmall, color = if (on) cs.onSurfaceVariant else cs.error)
                    }
                    Spacer(Modifier.width(12.dp))
                    androidx.compose.material3.Switch(on, { onSet(key, it) })
                }
            }
        }
        InfoCard("Uygulamada ve sitede sürüm çıkarmadan, birkaç dakika içinde değişir. Üyelerin profil fotoğrafları etkilenmez.")
    }
}

/** Rolün renginde küçük kalkanlı daire (tablo başlığı) */
@Composable
private fun FrameDot(frame: String, size: androidx.compose.ui.unit.Dp) {
    val f = NameFrames.of(frame) ?: return
    Box(
        Modifier.size(size).clip(androidx.compose.foundation.shape.CircleShape)
            .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(f.light), Color(f.dark)))),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Icon(ThemeIcons.Shield, contentDescription = null, tint = Color(f.text), modifier = Modifier.size(size * 0.55f))
    }
}

/** Renk seçici: rollere verilebilen renkler (Altın yalnızca Supervisor'ın) */
@Composable
private fun FrameSwatches(selected: String, onPick: (String) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        NameFrames.ROLES.forEach { f ->
            val on = f.id == selected
            Box(
                Modifier.size(32.dp)
                    .border(2.dp, if (on) MaterialTheme.colorScheme.primary else Color.Transparent, androidx.compose.foundation.shape.CircleShape)
                    .padding(4.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(f.light), Color(f.dark))))
                    .clickable { onPick(f.id) }
                    .semantics { contentDescription = f.label; this.selected = on },
            )
        }
    }
}

@Composable
private fun SectionCap(text: String) {
    Text(
        text,
        Modifier.padding(top = 4.dp),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.ExtraBold,
        letterSpacing = 0.8.sp,
        color = MaterialTheme.colorScheme.primary,
    )
}

/**
 * Yönetici yap / rolünü değiştir: listeden rol seçilir (rolün adı kendi renginde rozetle, altında yetkileri).
 * Yönetici yaparken kullanıcı adı aynen yazılmadan onaylanamaz.
 */
@Composable
private fun RoleAssignDialog(m: Admin.Member, roles: List<Admin.Role>, onDismiss: () -> Unit, onConfirm: (Long) -> Unit) {
    val make = !m.isAdmin
    var pick by remember { mutableStateOf(m.roleId?.takeIf { id -> roles.any { it.id == id } } ?: roles.firstOrNull()?.id) }
    var typed by remember { mutableStateOf("") }
    val ok = pick != null && (!make || typed.trim() == m.username) && (make || pick != m.roleId)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (make) "Yetki ver" else "Rolünü değiştir") },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (roles.isEmpty()) {
                    Text("Önce Roller sekmesinden bir rol ekle.")
                    return@Column
                }
                Text("${m.username} için bir rol seç:")
                roles.forEach { r ->
                    val on = r.id == pick
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                            .background(if (on) MaterialTheme.colorScheme.surfaceContainerHigh else Color.Transparent)
                            .clickable { pick = r.id }.padding(horizontal = 6.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        androidx.compose.material3.RadioButton(on, { pick = r.id }, Modifier.size(32.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) {
                            MemberName(r.name, r.frame, false, MaterialTheme.typography.labelLarge, FontWeight.Bold)
                            Text(AdminPerm.summary(r.perms), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (make) {
                    OutlinedTextField(
                        typed,
                        { typed = it.take(40) },
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        label = { Text("Onaylamak için kullanıcı adını yaz") },
                        placeholder = { Text(m.username) },
                        singleLine = true,
                    )
                }
            }
        },
        confirmButton = { TextButton(enabled = ok, onClick = { pick?.let(onConfirm) }) { Text(if (make) "Yetki ver" else "Kaydet") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}

/** Rol ekle / düzenle: ad, renk (ön izlemeli), yetkiler; kullanılmayan rol silinebilir */
@Composable
private fun RoleEditDialog(
    role: Admin.Role?,
    onDismiss: () -> Unit,
    onDelete: (() -> Unit)?,
    onSave: (String, String, Set<String>, Boolean) -> Unit,
) {
    var name by remember { mutableStateOf(role?.name.orEmpty()) }
    var frame by remember { mutableStateOf(role?.frame ?: NameFrames.ROLES.first { it.id == "safir" }.id) }
    var perms by remember { mutableStateOf(role?.perms ?: setOf("gizle", "sil")) }
    var assignable by remember { mutableStateOf(role?.assignable ?: false) }
    val ok = name.trim().length in 2..30
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (role == null) "Yeni rol" else "Rolü düzenle") },
        text = {
            Column(Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name,
                    { name = it.take(30) },
                    Modifier.fillMaxWidth(),
                    label = { Text("Rolün adı") },
                    placeholder = { Text("Moderatör") },
                    singleLine = true,
                    supportingText = { Text("Forumda üye kartında görünür") },
                )
                SectionCap("RENGİ")
                FrameSwatches(frame) { frame = it }
                MemberName(name.trim().ifEmpty { "Örnek ad" }, frame, false, MaterialTheme.typography.labelLarge, FontWeight.Bold)
                SectionCap("YETKİLER")
                AdminPerm.ALL.forEach { p ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .clickable { perms = if (p.key in perms) perms - p.key else perms + p.key }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(p.label, style = MaterialTheme.typography.bodyMedium)
                            p.note?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        }
                        androidx.compose.material3.Switch(p.key in perms, { on -> perms = if (on) perms + p.key else perms - p.key })
                    }
                }
                SectionCap("KİM VEREBİLİR")
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { assignable = !assignable }.padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Supervisor bu rolü verebilir", style = MaterialTheme.typography.bodyMedium)
                        Text("kapalıysa yalnızca Admin verir", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.Switch(assignable, { assignable = it })
                }
                if (role != null) {
                    if (role.members > 0) Meta("Bu rolde ${role.members} kişi var; silmek için önce rollerini değiştir.")
                    else if (onDelete != null) Box(Modifier.padding(top = 4.dp)) { DangerChip("Rolü sil", onDelete) }
                }
            }
        },
        confirmButton = { TextButton(enabled = ok, onClick = { onSave(name.trim(), frame, perms, assignable) }) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}
