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
    // sonucu sunucu yazar (forum_v58.sql pick_hit: 1 tuttu, 0 tutmadı, 2 iade: oyuncu oynamadı / maç iptal / veri yok);
    // yazmadıysa skorla belli olan seçenekte 90 dakika skorundan
    c.pickHit?.let { h -> return PickView(label, when (h) { 1 -> true; 0 -> false; else -> null }, void = h == 2) }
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
            // birleşik tahmin ("MS 1 & 2,5 ÜST & … & M. Salah gol atar") alt satırlara iner
            maxLines = 4,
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
 * Tahmin seçme paneli ([tabs]: [pickTabs] ile süzülmüş sekmeler; [players]: maçın oyuncu pazarlarındaki oyuncular; [combine]:
 * sunucu v58'i biliyor: seçenekler dilediğince birleşir, değilse tek seçenek)
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PickSheet(
    home: String, away: String, initial: String?, onDismiss: () -> Unit,
    players: List<ForumPick.PickPlayer> = emptyList(), tabs: List<ForumPick.Category?>, combine: Boolean = false, onPick: (String?) -> Unit,
) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = MaterialTheme.colorScheme.background) {
        PickPicker(home, away, initial, players, tabs, combine, onPick = onPick)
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

/**
 * Seçicinin sekmeleri: [markets] (sunucu v58'i biliyor, maç canlı skor tablosunda) yoksa yalnızca v54 seçenekleri tek sekmede;
 * [all] (sunucu v59'u biliyor) yoksa yalnızca v58'in bildikleri; yalnızca [open]daki (maçta oranı açılmış) seçenekler, boş
 * kalan grup ve sekme gösterilmez; oyuncu varsa sonda "Oyuncu" (null)
 */
internal fun pickTabs(markets: Boolean, players: List<ForumPick.PickPlayer>, open: Set<String>?, all: Boolean = true): List<ForumPick.Category?> {
    fun keep(c: ForumPick.Category, ok: (String) -> Boolean) = ForumPick.Category(
        c.title,
        c.groups.map { g -> ForumPick.Group(g.title, g.options.filter { ok(it.code) }) }.filter { it.options.isNotEmpty() },
    )
    val avail: (String) -> Boolean = { (open == null || it in open) && (all || ForumPick.known58(it)) }
    val cats = if (markets) ForumPick.CATEGORIES.map { keep(it, avail) }
    else listOf(keep(ForumPick.CATEGORIES.first()) { it in ForumPick.BASIC && avail(it) })
    return cats.filter { it.groups.isNotEmpty() } + if (players.isNotEmpty()) listOf(null) else emptyList()
}

/** Oyuncuların pazarları sunucunun bildikleriyle ([all] yoksa yalnızca gol atar / kart görür); pazarı kalmayan oyuncu çıkar */
internal fun pickPlayersFor(players: List<ForumPick.PickPlayer>, all: Boolean): List<ForumPick.PickPlayer> =
    if (all) players.filter { it.markets.isNotEmpty() }
    else players.map { ForumPick.PickPlayer(it.id, it.name, it.home, it.markets.filter { m -> m == "G" || m == "K" }.toSet()) }
        .filter { it.markets.isNotEmpty() }

/** Panelin içeriği (ekran görüntüsü testinde de bu çizilir) */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PickPicker(
    home: String, away: String, initial: String?, players: List<ForumPick.PickPlayer> = emptyList(),
    tabs: List<ForumPick.Category?> = pickTabs(true, players, null),
    combine: Boolean = true, scroll: androidx.compose.foundation.ScrollState = rememberScrollState(), onPick: (String?) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    // seçicide görünenler (sunucunun bilmediği ya da maçta olmayan oyuncunun seçimi bırakılır)
    val shown = remember(tabs, players) {
        tabs.filterNotNull().flatMap { c -> c.groups.flatMap { g -> g.options.map { it.code } } }.toSet() +
            players.flatMap { p -> p.markets.mapNotNull { ForumPick.fromToken(it, p.id, p.name)?.code } }
    }
    // seçim: katalogdaki seçenekler ve oyuncu tahminleri; sunucu hazırsa dilediğince birleşir (kullanıcı kuralı), değilse tek
    var sel by remember { mutableStateOf(ForumPick.parts(initial).orEmpty().map { it.code }.filter { it in shown }.let { if (combine) it else it.take(1) }) }
    fun tap(code: String) {
        sel = if (combine) ForumPick.toggle(sel, code) else if (code in sel) emptyList() else listOf(code)
    }
    // oyuncu pazarları: yalnızca oranı açık olanlar (tür düğmeleri; şut / faul / kurtarışta eşik düğmeleri "1+", "2+" …)
    val modes = remember(players) {
        ForumPick.PLAYER_TYPES.filter { t -> players.any { p -> p.markets.any { ForumPick.tokenType(it) == t.code } } }
    }
    val lastPlayer = sel.asReversed().firstNotNullOfOrNull { ForumPick.player(it) }
    var mode by remember { mutableStateOf(lastPlayer?.type ?: modes.firstOrNull()?.code ?: "G") }
    if (modes.isNotEmpty() && modes.none { it.code == mode }) mode = modes.first().code
    val levels = remember(players, mode) {
        players.flatMap { p -> p.markets.filter { ForumPick.tokenType(it) == mode }.map { ForumPick.tokenLevel(it) } }.distinct().sorted()
    }
    var level by remember { mutableStateOf(lastPlayer?.n ?: 0) }
    if (level !in levels) level = levels.firstOrNull() ?: 0
    var tab by remember {
        mutableStateOf(
            sel.firstOrNull()?.let { c ->
                if (ForumPick.player(c) != null) tabs.lastIndex
                else tabs.indexOfFirst { t -> t?.groups?.any { g -> g.options.any { it.code == c } } == true }
            }?.coerceAtLeast(0) ?: 0,
        )
    }
    // sekmeler panel açıkken değişebilir (oyuncu listesi sonradan gelir): seçili sekme hep listede kalır
    if (tab > tabs.lastIndex) tab = tabs.lastIndex.coerceAtLeast(0)
    val chosen = sel.takeIf { it.isNotEmpty() }?.joinToString("&")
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
                                SoftChip(ForumPick.named(o.chip, home, away), onClick = { tap(o.code) }, selected = o.code in sel)
                            }
                        }
                    }
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    PickGroupTitle("OYUNCU")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        modes.forEach { t ->
                            SoftChip(t.chip, onClick = { mode = t.code }, selected = mode == t.code)
                        }
                    }
                    if (levels.size > 1 || levels.firstOrNull()?.let { it > 0 } == true) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            levels.forEach { n -> SoftChip("$n+", onClick = { level = n }, selected = level == n) }
                        }
                    }
                    val token = ForumPick.token(mode, level)
                    listOf(true to home, false to away).forEach { (isHome, team) ->
                        val list = players.filter { it.home == isHome && token in it.markets }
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
                                    val code = ForumPick.Player(mode, level, pl.id, pl.name).code
                                    SoftChip(pl.name, onClick = { tap(code) }, selected = code in sel)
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
                if (combine) "Dilediğin seçenekleri birleştirebilirsin: her gruptan bir, en çok ${ForumPick.MAX_PARTS}." else "Bir seçenek seç.",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                if (chosen != null) TextButton(onClick = { sel = emptyList() }) { Text("Temizle") }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { onPick(chosen) }, enabled = chosen != null || initial != null) { Text("Ekle") }
            }
        }
    }
}
