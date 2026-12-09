package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mactahmin.app.core.ISTANBUL
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.LiveSim
import com.mactahmin.app.core.Match
import com.mactahmin.app.data.Comment
import com.mactahmin.app.data.ForumPick
import java.time.Instant
import java.time.OffsetDateTime
import kotlinx.coroutines.launch

/**
 * Forumda paylaşılan tahmin (supabase/forum_v54.sql; site forum.js `pickHtml` ile aynı görünüm):
 * yorumun başında başlık; maç bitince yeşil "Tuttu" ya da kırmızı "Tutmadı".
 */
class PickView(val label: String, val hit: Boolean?, val void: Boolean = false)

/** Maçın başlama anı (saat belli değilse günün sonu) */
internal fun kickoffInstant(m: Match): Instant =
    if (m.timeTbd) m.date.plusDays(1).atStartOfDay(ISTANBUL).toInstant() else m.kickoff.atZone(ISTANBUL).toInstant()

/** Maçın 90 dakika skoru (bitmediyse null) */
internal fun finalScore(m: Match?, live: LiveScore?): Pair<Int, Int>? = when {
    m?.played == true -> (m.regHomeGoals ?: m.homeGoals!!) to (m.regAwayGoals ?: m.awayGoals!!)
    live?.state == "post" && !live.postponed -> LiveSim.regulationScore(live)
    else -> null
}

/**
 * Yorumun tahmin başlığı: yalnızca ana yorumda ve maç başlamadan yazılmışsa gösterilir (başlama zamanı telefondaki
 * veriden, yoksa sunucunun kaydından; sonradan yazılmış görünen tahmin hiç gösterilmez).
 */
internal fun pickView(c: Comment, m: Match?, live: LiveScore?): PickView? {
    val label = ForumPick.label(c.pick) ?: return null
    if (c.parentId != null) return null
    val written = runCatching { OffsetDateTime.parse(c.createdAt).toInstant() }.getOrNull() ?: return null
    val ko = m?.let(::kickoffInstant) ?: c.pickKo?.let { runCatching { OffsetDateTime.parse(it).toInstant() }.getOrNull() } ?: return null
    if (!written.isBefore(ko)) return null
    // sonucu sunucu yazar (forum_v56.sql pick_hit: 1 tuttu, 0 tutmadı, 2 iade: oyuncu oynamadı / maç iptal / veri yok);
    // yazmadıysa skorla belli olan seçenekte 90 dakika skorundan
    c.pickHit?.let { h -> return PickView(label, when (h) { 1 -> true; 0 -> false; else -> null }, void = h == 2) }
    if (ForumPick.player(c.pick) != null) return PickView(label, null)
    val hit = finalScore(m, live)?.let { (h, a) -> ForumPick.judge(c.pick, h, a) }
    return PickView(label, hit)
}

private val HIT = Color(0xFF13774A)
private val MISS = Color(0xFFC0392B)
private val HIT_DARK = Color(0xFF6FD9A0)
private val MISS_DARK = Color(0xFFFF8A7A)
/** iade (oyuncu oynamadı, maç iptal ya da sonuç verisi yok): gri rozet */
private val VOID = Color(0xFF7A8580)

/** Yorumun başındaki tahmin başlığı ("TAHMİN  MS 1 & KG VAR", maç bitince "✓ Tuttu" / "✕ Tutmadı") */
@Composable
fun PickHeader(p: PickView, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    val dark = isDarkTheme()
    // koyu temada yazı ve zemin açık tonla (koyu yeşil / kırmızı koyu zeminde okunmuyor); rozet hep dolu renk
    val tone = when (p.hit) {
        true -> if (dark) HIT_DARK else HIT
        false -> if (dark) MISS_DARK else MISS
        null -> cs.primary
    }
    val badge = when (p.hit) { true -> HIT; false -> MISS; null -> cs.primary }
    Row(
        modifier.clip(RoundedCornerShape(10.dp)).background(tone.copy(alpha = 0.10f)).padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "TAHMİN",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = tone.copy(alpha = 0.8f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            p.label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.ExtraBold,
            color = if (p.hit == null) cs.primary else tone,
            // uzun pazar adları ("Ev sahibi iki yarıyı da kazanamaz") iki satıra iner
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        if (p.hit != null || p.void) {
            Spacer(Modifier.width(8.dp))
            Text(
                when (p.hit) { true -> "✓ Tuttu"; false -> "✕ Tutmadı"; null -> "İade" },
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(50)).background(if (p.void) VOID else badge).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

/** Yorum kutusunun solundaki + düğmesi (tahmin ekle) */
@Composable
fun PickAddButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    IconButton(onClick = onClick, modifier = modifier.size(40.dp)) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(cs.primary.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Add, contentDescription = "Tahmin ekle", tint = cs.primary, modifier = Modifier.size(20.dp))
        }
    }
}

/** Yazılan yoruma eklenen tahmin: yorum kutusunun üstünde, dokununca değiştirilir, ✕ ile kaldırılır */
@Composable
fun PickAttached(label: String, onEdit: () -> Unit, onRemove: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        PickHeader(PickView(label, null), Modifier.weight(1f, fill = false).clip(RoundedCornerShape(10.dp)).clickable(onClick = onEdit))
        IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Filled.Close, contentDescription = "Tahmini kaldır", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
        }
    }
}

/**
 * Tahmin seçme paneli ([players]: maçın oyuncu pazarındaki oyuncular; boşsa oyuncu tahmini yok; [markets]: sunucu
 * forum_v56.sql'i biliyor ve maç canlı skor tablosunda: bütün pazarlar, değilse yalnızca v54 seçenekleri)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickSheet(
    home: String, away: String, initial: String?, onDismiss: () -> Unit,
    players: List<ForumPick.PickPlayer> = emptyList(), markets: Boolean = false, onPick: (String?) -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = MaterialTheme.colorScheme.background) {
        PickPicker(home, away, initial, players, markets, onPick = onPick)
    }
}

@Composable
private fun PickGroupTitle(title: String) {
    val cs = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(3.dp).height(14.dp).clip(RoundedCornerShape(2.dp)).background(cs.primary))
        Spacer(Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp, color = cs.onSurfaceVariant)
    }
}

/** Seçicinin sekmeleri: v56 yoksa yalnızca v54 seçenekleri tek sekmede, oyuncu pazarı varsa sonda "Oyuncu" */
internal fun pickTabs(markets: Boolean, players: Boolean): List<ForumPick.Category?> {
    val cats = if (markets) ForumPick.CATEGORIES else listOf(
        ForumPick.Category(
            "Genel",
            ForumPick.CATEGORIES.first().groups.map { g -> ForumPick.Group(g.title, g.options.filter { it.code in ForumPick.BASIC }) }
                .filter { it.options.isNotEmpty() },
        ),
    )
    return cats + if (players) listOf(null) else emptyList()
}

/** Panelin içeriği (ekran görüntüsü testinde de bu çizilir) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PickPicker(
    home: String, away: String, initial: String?, players: List<ForumPick.PickPlayer> = emptyList(), markets: Boolean = false,
    scroll: androidx.compose.foundation.ScrollState = rememberScrollState(), onPick: (String?) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val tabs = remember(markets, players.isNotEmpty()) { pickTabs(markets, players.isNotEmpty()) }
    val shown = remember(tabs) { tabs.filterNotNull().flatMap { c -> c.groups.flatMap { g -> g.options.map { it.code } } }.toSet() }
    var sel by remember { mutableStateOf(ForumPick.parts(initial).orEmpty().map { it.code }.filter { it in shown }) }
    // oyuncu tahmini: tek başına (oyuncu seçilince skor seçimi kalkar, skor seçilince oyuncu)
    var player by remember { mutableStateOf(ForumPick.player(initial)?.takeIf { p -> players.any { it.id == p.id } }) }
    var goalMode by remember { mutableStateOf(player?.goal ?: true) }
    var tab by remember {
        mutableStateOf(
            if (player != null) tabs.lastIndex
            else sel.firstOrNull()?.let { c -> tabs.indexOfFirst { t -> t?.groups?.any { g -> g.options.any { it.code == c } } == true } }?.coerceAtLeast(0) ?: 0,
        )
    }
    val chosen = player?.code ?: sel.takeIf { it.isNotEmpty() }?.joinToString("&")
    // seçenekler kaydırılır, başlık + sekmeler üstte, önizleme + düğmeler altta sabit ("Ekle" hep görünür; site forum.js pickSheet)
    Column(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
            Text("Tahminini ekle", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "$home - $away",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (tabs.size > 1) {
            Spacer(Modifier.height(6.dp))
            PillTabRow(tab, tabs.map { it?.title ?: "Oyuncu" }, { i ->
                if (i != tab) { tab = i; scope.launch { scroll.scrollTo(0) } }
            })
        }
        Column(
            Modifier.fillMaxWidth().weight(1f, fill = false).verticalScroll(scroll).padding(horizontal = 20.dp).padding(top = 10.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val cat = tabs.getOrNull(tab)
            if (cat != null) {
                cat.groups.forEach { g ->
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        PickGroupTitle(ForumPick.named(g.title, home.uppercase(TR), away.uppercase(TR)))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            g.options.forEach { o ->
                                SoftChip(ForumPick.named(o.chip, home, away), onClick = {
                                    sel = ForumPick.toggle(sel, o.code)
                                    player = null
                                }, selected = player == null && o.code in sel)
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PickGroupTitle("OYUNCU")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(true to "Gol atar", false to "Kart görür").forEach { (g, t) ->
                            SoftChip(t, onClick = {
                                if (goalMode != g) { goalMode = g; player = player?.let { ForumPick.Player(g, it.id, it.name) } }
                            }, selected = goalMode == g)
                        }
                    }
                    listOf(true to home, false to away).forEach { (isHome, team) ->
                        val list = players.filter { it.home == isHome }
                        if (list.isNotEmpty()) {
                            Text(
                                team,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = cs.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                list.forEach { pl ->
                                    val on = player?.id == pl.id
                                    SoftChip(pl.name, onClick = {
                                        player = if (on) null else ForumPick.Player(goalMode, pl.id, pl.name)
                                        sel = emptyList()
                                    }, selected = on)
                                }
                            }
                        }
                    }
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().background(cs.background).padding(horizontal = 20.dp).padding(top = 10.dp, bottom = 16.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // önizleme kendi satırında (birleşik tahmin de kesilmeden sığar), altında düğmeler
            val label = ForumPick.label(chosen)
            if (label != null) PickHeader(PickView(label, null))
            else Text(
                "Yalnızca İddaa'da açılan tahminler. Birleşik: MS & KG, MS & 1,5 / 2,5 / 3,5 Alt-Üst, 2,5 Alt-Üst & KG; öteki seçenekler tek başına.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (chosen != null) TextButton(onClick = { sel = emptyList(); player = null }) { Text("Temizle") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { onPick(chosen) }, enabled = chosen != null || initial != null) { Text("Ekle") }
            }
        }
    }
}
