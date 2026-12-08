package com.mactahmin.app.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mactahmin.app.data.Admin
import com.mactahmin.app.data.AdminAction

import kotlinx.coroutines.launch
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val STAFF_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", TR)
private val STAFF_DAY: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", TR)
private val STAFF_ZONE: ZoneId = ZoneId.of("Europe/Istanbul")
internal fun OffsetDateTime.staffTime(): String = atZoneSameInstant(STAFF_ZONE).format(STAFF_TIME)
internal fun OffsetDateTime.staffDay(): String = atZoneSameInstant(STAFF_ZONE).format(STAFF_DAY)

/** Yetkili profilinin verisi (testte doğrudan verilir) */
class StaffProfileData(
    val staff: Admin.Staff?,
    /** bütün yetkililer (ekibini bulmak için) */
    val all: List<Admin.Staff>,
    /** ona yapılan yetki işlemleri (kim, ne zaman yetki verdi / değiştirdi / kaldırdı) */
    val received: List<Admin.LogEntry>,
    val log: List<Admin.LogEntry>,
)

/**
 * Yetkili profili (yalnızca Admin; panel → Yetkililer): rozetli ad, rolü, yetkiyi kim ne zaman verdi, ekibi (Supervisor'sa),
 * son 30 günün işlem sayıları, yetki geçmişi ve işlem geçmişi (sayfalı). Veri supabase/roles_v51.sql admin_staff / admin_staff_log.
 * Site karşılığı assets/m/admin.js `yetkili` sayfası.
 */
@Composable
fun StaffPage(uid: String, onStaff: (String, String) -> Unit, preview: StaffProfileData? = null) {
    var data by remember(uid) { mutableStateOf(preview) }
    var error by remember(uid) { mutableStateOf<String?>(null) }
    var more by remember(uid) { mutableStateOf(preview?.log?.size == 50) }
    var loadingMore by remember(uid) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    if (preview == null) LaunchedEffect(uid) {
        try {
            val all = Admin.staff()
            val received = Admin.staffLog(uid, received = true)
            val log = Admin.staffLog(uid)
            data = StaffProfileData(all.firstOrNull { it.id == uid }, all, received, log)
            more = log.size == 50
            error = null
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            error = (e as? com.mactahmin.app.data.ForumException)?.message ?: "Profil yüklenemedi, biraz sonra tekrar dene"
        }
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val d = data
        if (d == null) {
            item(key = "yukleniyor") {
                if (error != null) InfoCard(error.orEmpty())
                else Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            return@LazyColumn
        }
        val s = d.staff
        if (s == null) {
            item(key = "yok") { InfoCard("Bu yetkilinin kaydı bulunamadı.") }
            return@LazyColumn
        }
        item(key = "bas") { StaffHeader(s) }
        item(key = "sayilar") {
            ThemedSection("Son 30 gün", padding = 14.dp, trailing = "${s.last30} işlem") {
                val g = AdminAction.grouped(s.counts)
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AdminAction.GROUPS.forEachIndexed { i, label -> TeamStat(label, g[i].toString(), Modifier.weight(1f)) }
                }
                Text(
                    listOfNotNull("Toplam ${s.total} işlem", s.lastAt?.let { "son işlem " + it.staffTime() }).joinToString(" · "),
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val team = d.all.filter { it.active && it.appointedBy == s.id }
        if (team.isNotEmpty()) item(key = "ekip") {
            ThemedSection("Ekibi", padding = 14.dp, trailing = "${team.size} moderatör") {
                team.forEachIndexed { i, m ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    StaffRow(m) { onStaff(m.id, m.username) }
                }
            }
        }
        if (d.received.isNotEmpty()) item(key = "yetki") {
            ThemedSection("Yetki geçmişi", padding = 14.dp) {
                d.received.forEachIndexed { i, e ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    LogRow(e, byActor = true)
                }
            }
        }
        item(key = "gecmis-baslik") {
            Row(Modifier.padding(start = 6.dp, top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(18.dp).height(3.dp).background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(8.dp))
                Text(
                    "İŞLEM GEÇMİŞİ",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
        if (d.log.isEmpty()) item(key = "bos") { InfoCard("Henüz bir işlem yapmadı.") }
        else item(key = "gecmis") {
            SoftCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 6.dp)) {
                    d.log.forEachIndexed { i, e ->
                        if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        LogRow(e, byActor = false)
                    }
                }
            }
        }
        if (more) item(key = "daha") {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                if (loadingMore) CircularProgressIndicator(Modifier.padding(8.dp))
                else SoftChip("Daha eski işlemler", {
                    loadingMore = true
                    scope.launch {
                        try {
                            val next = Admin.staffLog(uid, before = d.log.lastOrNull()?.id)
                            data = StaffProfileData(d.staff, d.all, d.received, d.log + next)
                            more = next.size == 50
                        } catch (e: kotlinx.coroutines.CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            // bir sonraki dokunuşta yeniden denenir
                        } finally {
                            loadingMore = false
                        }
                    }
                })
            }
        }
    }
}

@Composable
private fun StaffHeader(s: Admin.Staff) {
    SoftCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().background(BrandGradient).padding(horizontal = 16.dp, vertical = 18.dp)) {
            Text(
                if (s.isTop) "ADMİN" else "YETKİLİ",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                color = Color.White.copy(alpha = 0.8f),
            )
            Spacer(Modifier.height(8.dp))
            MemberName(s.username, s.frame, s.isTop, MaterialTheme.typography.titleLarge, FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            val sub = when {
                !s.active -> "Artık yetkili değil"
                s.isTop -> "Bütün yetkiler"
                else -> listOfNotNull(
                    s.roleName,
                    (s.appointedByName ?: "Admin") + " verdi",
                    s.appointedAt?.staffDay(),
                ).joinToString(" · ")
            }
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.9f))
        }
    }
}

/** Yetkili satırı: rozetli ad, altında rolü, sağda son 30 günün işlem sayısı */
@Composable
internal fun StaffRow(s: Admin.Staff, indent: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(start = if (indent) 32.dp else 16.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            MemberName(s.username, s.frame.takeIf { s.active }, s.isTop, MaterialTheme.typography.labelLarge, FontWeight.Bold)
            // yalnızca rol (kimin ne zaman verdiği yalnızca profilde; kullanıcı kararı: listede ekipler zaten gruplu)
            val lines = when {
                !s.active -> listOf("eski yetkili")
                s.isTop -> emptyList()
                else -> listOfNotNull(s.roleName)
            }
            lines.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Text("${s.last30}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("işlem / 30 gün", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("›", Modifier.padding(start = 8.dp), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** İşlem kaydının satırı: fiil + hedef üye; altında ayrıntı (yorumun metni, rol, süre) ve maç; sağda zaman */
@Composable
private fun LogRow(e: Admin.LogEntry, byActor: Boolean) {
    val cs = MaterialTheme.colorScheme
    val verb = AdminAction.of(e.action)?.verb ?: e.action
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Text(
                buildString {
                    if (byActor) append((e.actorName ?: "Admin") + ": ")
                    append(verb)
                    e.targetName?.takeIf { !byActor }?.let { append(" · $it") }
                },
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            e.at?.let { Text(it.staffTime(), Modifier.padding(start = 8.dp), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant) }
        }
        val quoted = e.action.startsWith("yorum_") || e.action == "sikayet_temizle"
        e.detail?.takeIf { it.isNotBlank() }?.let {
            Text(
                if (quoted) "“$it”" else it,
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
        e.ref?.takeIf { it.isNotBlank() }?.let { Text(Admin.matchName(it), style = MaterialTheme.typography.labelSmall, color = cs.onSurfaceVariant) }
    }
}
