package com.mactahmin.app.ui

import androidx.compose.foundation.background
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.CupTableRow
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.Names
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.CircularProgressIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Card
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.sp
import com.mactahmin.app.core.Stages
import com.mactahmin.app.core.Tie
import com.mactahmin.app.core.Zones
import com.mactahmin.app.core.LeagueStats
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Lig başlığına dokununca açılan puan durumu sayfası. Lig adı üst çubukta; tablonun üstünde ortalı, büyük ve kalın
 * "PUAN DURUMU (13. HAFTA)". Avrupa kupalarında "Lig aşaması" ve "Turnuva ağacı" sekmeleri; yerel kupalarda
 * (lig aşaması yok) yalnızca turnuva ağacı.
 */
/** [StandingsPage] yarışma seçicisinin listesi (veri yenilenince yeni Engine gelir, eskisi bırakılır) */
private val compsCache = java.util.Collections.synchronizedMap(java.util.WeakHashMap<Engine, List<Competition>>())

@Composable
fun StandingsPage(
    engine: Engine,
    comp: Competition,
    live: Map<String, LiveScore>,
    onTeam: ((String) -> Unit)? = null,
    /** üstteki yarışma seçicisinden başka lig / kupa seçildi */
    onComp: ((Competition) -> Unit)? = null,
    /** gol krallığında oyuncuya dokunuldu (kimlik, takım kimliği, ad) */
    onPlayer: ((String, String, String) -> Unit)? = null,
    /** ligde ilk görünüm (0 genel, 1 iç saha, 2 deplasman; ekran görüntüsü testleri) */
    initialView: Int = 0,
) {
    val leaders = rememberLeaders(engine, comp)
    // verisi olan yarışmalar (seçici için). Veri başına bir kez hesaplanır: yarışma değişince sayfa yeniden
    // kurulduğunda çip satırı kaybolup sayfa zıplamasın
    val comps by produceState(compsCache[engine].orEmpty(), engine) {
        if (compsCache[engine] == null) {
            value = withContext(Dispatchers.Default) {
                // seçicide ligler ve Avrupa kupaları (iki grup); yerel kupaların turnuva ağacı maç listesindeki
                // kupa başlığından açılır
                Competition.entries.filter { c ->
                    when {
                        c.domestic -> engine.standings(c).isNotEmpty()
                        c.euro -> engine.cups[c]?.let { it.ties.isNotEmpty() || it.table.isNotEmpty() } == true
                        // milli turnuvalar: grubu ya da eşleşmesi olanlar (hazırlık maçlarının tablosu yok)
                        c.national && c != Competition.FRI -> engine.cups[c]?.let { it.ties.isNotEmpty() || it.groups.isNotEmpty() } == true
                        else -> false
                    }
                }
            }.also { compsCache[engine] = it }
        }
    }
    // oynanan en fazla maç = geldiğimiz hafta; kupada eleme turları başladıysa ağaç önce açılır
    val info by produceState<Pair<Int?, Boolean>?>(null, engine, comp, live) {
        value = withContext(Dispatchers.Default) {
            val week = engine.liveTable(comp, live).maxOfOrNull { it.played }?.takeIf { it > 0 }
            week to (!comp.domestic && engine.cups[comp]?.ties.orEmpty().isNotEmpty())
        }
    }
    // milli turnuva: gruplar ve eleme turları (ikisi de varsa sekmeli)
    val natParts by produceState<Pair<Boolean, Boolean>?>(null, engine, comp) {
        value = if (!comp.national) null else withContext(Dispatchers.Default) {
            engine.cups[comp].let { (it?.groups.orEmpty().isNotEmpty()) to (it?.ties.orEmpty().isNotEmpty()) }
        }
    }
    val natTabs = comp.national && natParts?.let { it.first && it.second } == true
    var chosen by rememberSaveable(comp) { mutableStateOf<Int?>(null) }
    val tab = when {
        comp.localCup -> 1
        comp.national -> if (natParts?.first == false) 1 else chosen ?: if (natTabs && info?.second == true) 1 else 0
        else -> chosen ?: if (info?.second == true) 1 else 0
    }
    val week = info?.first?.let { " · $it. hafta" }.orEmpty()
    // ligde tablo görünümü: genel, iç saha, deplasman
    var view by rememberSaveable(comp) { mutableStateOf(initialView) }
    val heading = when {
        comp.domestic && view == 1 -> "İç saha puan durumu"
        comp.domestic && view == 2 -> "Deplasman puan durumu"
        comp.domestic -> "Puan durumu$week"
        comp.national -> if (tab == 1) "Eleme turları" else "Gruplar"
        tab == 1 -> "Turnuva ağacı"
        else -> "Lig aşaması$week"
    }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
        // üst satır: seçili yarışma bültendeki gibi "bayrak Ülke - logo Lig"; dokununca bütün ligler ve Avrupa
        // kupaları tek açılır listeden seçilir
        item(key = "secici") {
            CompPicker(comp, comps.takeIf { onComp != null && (comp.domestic || comp.euro || comp.national) }.orEmpty()) { c -> if (c != comp) onComp?.invoke(c) }
        }
        if (comp.euro) {
            item {
                PillTabRow(tab, listOf("Lig aşaması", "Turnuva ağacı"), { chosen = it }, scrollable = false)
            }
        }
        if (natTabs) {
            item {
                PillTabRow(tab, listOf("Gruplar", "Eleme turları"), { chosen = it }, scrollable = false)
            }
        }
        // sekmeler yalnızca bu sezon oynanmış lig maçı varsa (site table.js split ile aynı)
        if (comp.domestic && engine.splitTable(comp, true).isNotEmpty()) {
            item(key = "gorunum") {
                PillTabRow(view, listOf("Genel", "İç saha", "Deplasman"), { view = it }, scrollable = false)
            }
        }
        item {
            Text(
                heading,
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp, start = 4.dp),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }
        item {
            SoftCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    when {
                        comp.national && natParts == null ->
                            Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                        tab == 1 -> CupTree(engine, comp, onTeam)
                        comp.national -> NationalGroups(engine, comp, onTeam)
                        comp.domestic && view != 0 -> SplitTable(engine, comp, view == 1, onTeam)
                        else -> LeagueTable(engine, comp, emptySet(), live, onTeam)
                    }
                }
            }
        }
        if (comp.domestic) {
            item(key = "istatistik") { LeagueStatsCard(engine, comp, onTeam) }
        }
        if (!leaders.isNullOrEmpty()) {
            item { Spacer(Modifier.height(12.dp)) }
            item(key = "leaders") { LeadersCard(engine, leaders, onPlayer, onTeam) }
        }
    }
}

private class TreeData(val ranks: Map<Int, String>, val ties: List<Tie>, val groups: List<Pair<String, List<CupTableRow>>>)

/** UEFA eşleşme düzeni: Son 16'da üst yarıdan alta 1, 8, 4, 5, 2, 7, 3, 6. sıradakiler. */
private val HALF = listOf(1, 8, 4, 5, 2, 7, 3, 6)

/**
 * Turnuva ağacı: eleme turları başladıysa gerçek eşleşmeler (tur tur), yoksa lig aşaması şu an bitse oluşacak ağaç.
 * Kurada yer değiştirebilecek iki takım (ör. 9. ve 10.) aynı satırda "/" ile gösterilir.
 */
@Composable
fun CupTree(engine: Engine, comp: Competition, onTeam: ((String) -> Unit)? = null) {
    val data by produceState<TreeData?>(null, engine, comp) {
        value = withContext(Dispatchers.Default) {
            val cup = engine.cups[comp]
            TreeData(cup?.table.orEmpty().associate { it.rank to it.team }, cup?.ties.orEmpty(), if (comp.localCup) cup?.groups.orEmpty() else emptyList())
        }
    }
    val d = data
    when {
        d == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        // yerel kupa: en son tur üstte (ilk turlarda onlarca eşleşme var)
        d.ties.isNotEmpty() || d.groups.isNotEmpty() ->
            if (comp.localCup) RealBracket(d.ties.sortedByDescending { Stages.order(it.stage) }, collapsible = true, groups = d.groups, onTeam = onTeam)
            else RealBracket(d.ties)
        comp.localCup -> Text("Bu sezonun kupa maçları başlayınca eşleşmeler burada gösterilir.", style = MaterialTheme.typography.bodyMedium)
        comp.national -> Text("Eleme turları başlayınca eşleşmeler burada gösterilir.", style = MaterialTheme.typography.bodyMedium)
        d.ranks[24] == null -> Text("Turnuva ağacı lig aşaması tablosu oluşunca gösterilir.", style = MaterialTheme.typography.bodyMedium)
        else -> ProjectedTree(d.ranks)
    }
}

private class Slot(val text: String, val sub: String?, val tbd: Boolean = false)

@Composable
private fun ProjectedTree(at: Map<Int, String>) {
    fun lab(rk: Int): String { val a = if (rk % 2 == 1) rk else rk - 1; return "$a./${a + 1}." }
    fun pair(rk: Int): Slot {
        val a = if (rk % 2 == 1) rk else rk - 1
        return Slot(Names.display(at[a].orEmpty()) + " / " + Names.display(at[a + 1].orEmpty()), lab(rk))
    }
    val rounds = listOf(
        "Play-off" to HALF.map { s -> pair(17 - s) to pair(16 + s) },
        "Son 16" to HALF.map { s -> pair(s) to Slot("Play-off galibi", lab(17 - s) + " – " + lab(16 + s), tbd = true) },
        "Çeyrek Final" to listOf(0, 2, 4, 6).map { i ->
            Slot("Galip", lab(HALF[i]) + " tarafı", true) to Slot("Galip", lab(HALF[i + 1]) + " tarafı", true)
        },
        "Yarı Final" to listOf(0, 4).map { i ->
            Slot("Galip", lab(HALF[i]) + " – " + lab(HALF[i + 1]), true) to Slot("Galip", lab(HALF[i + 2]) + " – " + lab(HALF[i + 3]), true)
        },
        "Final" to listOf(Slot("Galip", "1. yarı", true) to Slot("Galip", "2. yarı", true)),
    )
    Row(
        Modifier.horizontalScroll(rememberScrollState()).height(IntrinsicSize.Max),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        rounds.forEach { (title, boxes) ->
            Column(Modifier.width(196.dp).fillMaxHeight()) {
                Text(
                    title,
                    Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(8.dp))
                Column(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.SpaceAround) {
                    boxes.forEach { (a, b) -> MatchBox(a, b) }
                }
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    Text(
        "Lig aşaması şu an bitse oluşacak ağaç. \"/\" ile ayrılan takımlar kurada birbirinin yerine gelebilir " +
            "(ör. 9./10. – 23./24.). Eleme turları başlayınca gerçek eşleşmeler gösterilir. Yana kaydırabilirsin.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun MatchBox(a: Slot, b: Slot) {
    Surface(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column {
            SlotRow(a)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SlotRow(b)
        }
    }
}

@Composable
private fun SlotRow(s: Slot) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            s.text,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            fontStyle = if (s.tbd) FontStyle.Italic else FontStyle.Normal,
            color = if (s.tbd) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
            lineHeight = 18.sp,
        )
        if (s.sub != null) {
            Spacer(Modifier.width(6.dp))
            Text(s.sub, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val TIE_DAY = DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("tr"))

/**
 * Gerçek eleme eşleşmeleri, tur tur: toplam skor, maçlar ve (bitmediyse) tur atlama olasılığı.
 * collapsible: yerel kupalarda ilk turlarda onlarca eşleşme var; yalnızca bir tur açık tutulur (varsayılan en son tur),
 * diğerleri başlığa dokununca açılır (yüzlerce logo aynı anda çizilmez).
 */
@Composable
private fun RealBracket(
    ties: List<Tie>,
    collapsible: Boolean = false,
    groups: List<Pair<String, List<CupTableRow>>> = emptyList(),
    onTeam: ((String) -> Unit)? = null,
) {
    // grup aşaması (ör. Türkiye Kupası) turlar arasında kendi yerinde tek bölüm olarak
    val rounds: Map<String, List<Tie>> = if (groups.isEmpty()) ties.groupBy { it.stage } else {
        val byStage = ties.groupBy { it.stage }
        val order = Stages.order(GROUP_STAGE)
        val keys = (byStage.keys + GROUP_STAGE).sortedByDescending { if (it == GROUP_STAGE) order else Stages.order(it) }
        keys.associateWith { byStage[it].orEmpty() }
    }
    var open by rememberSaveable(rounds.keys.firstOrNull()) { mutableStateOf(rounds.keys.firstOrNull()) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rounds.forEach { (stage, list) ->
            val shown = !collapsible || open == stage
            if (stage == GROUP_STAGE) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp)
                        .then(if (collapsible) Modifier.clickable { open = if (open == stage) null else stage } else Modifier),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "Grup aşaması",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    if (collapsible) {
                        Text("${groups.size} grup", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        ExpandChevron(!shown, Modifier.padding(start = 4.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                if (shown) groups.forEach { (name, rows) -> GroupTable(name, rows, onTeam) }
                return@forEach
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp)
                    .then(if (collapsible) Modifier.clickable { open = if (open == stage) null else stage } else Modifier),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    Stages.label(stage),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (collapsible) {
                    Text(
                        "${list.size} eşleşme",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    ExpandChevron(!shown, Modifier.padding(start = 4.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (shown) list.forEach { t ->
                Surface(
                    Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                        TieTeam(t.teamA, t.goalsA.takeIf { t.anyPlayed }, t.winner, t.winner == t.teamA)
                        Spacer(Modifier.height(4.dp))
                        TieTeam(t.teamB, t.goalsB.takeIf { t.anyPlayed }, t.winner, t.winner == t.teamB)
                        // tek maçlık eşleşmede (yerel kupalar) takım adları yukarıda: yalnızca tarih ve saat
                        val legs = t.legs.singleOrNull()?.let { m ->
                            if (m.homeGoals != null || m.timeTbd) m.date.format(TIE_DAY) else "${m.date.format(TIE_DAY)} · ${kickoffTime(m)}"
                        } ?: t.legs.joinToString("\n") { m ->
                            val sc = if (m.homeGoals != null && m.awayGoals != null) "${m.homeGoals}-${m.awayGoals}" else "–"
                            "${m.date.format(TIE_DAY)}: ${Names.display(m.home)} $sc ${Names.display(m.away)}"
                        }
                        // tur atlama olasılığı gösterilmez (kullanıcı kuralı: maçın olasılık yüzdeleri yalnızca motorda)
                        Spacer(Modifier.height(6.dp))
                        Text(legs, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private const val GROUP_STAGE = "group-"

/** Milli turnuvanın grupları (resmi tablolar; yoksa oynanmış maçlardan), alt alta */
@Composable
private fun NationalGroups(engine: Engine, comp: Competition, onTeam: ((String) -> Unit)?) {
    val groups by produceState<List<Pair<String, List<CupTableRow>>>?>(null, engine, comp) {
        value = withContext(Dispatchers.Default) { engine.cups[comp]?.groups.orEmpty() }
    }
    val g = groups
    when {
        g == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        g.isEmpty() -> Text("Grup maçları başlayınca puan durumu burada gösterilir.", style = MaterialTheme.typography.bodyMedium)
        else -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            g.forEach { (name, rows) -> GroupTable(name, rows, onTeam) }
            Text(
                "Sıralar ve puanlar resmi puan durumundan.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Puan tablosu sütunları (uygulama ve site aynı): O (oynanan), G, B, M, AV, P; dar ekranda da sığacak genişlikte */
private val STAT_COLS = listOf("O" to 22, "G" to 20, "B" to 20, "M" to 20, "AV" to 30, "P" to 26)

@Composable
private fun StatHeader() {
    STAT_COLS.forEach { (h, w) ->
        Text(h, Modifier.width(w.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
    }
}

@Composable
private fun StatCells(played: Int, won: Int, drawn: Int, lost: Int, goalDiff: Int, points: Int) {
    val v = listOf("$played", "$won", "$drawn", "$lost", if (goalDiff > 0) "+$goalDiff" else "$goalDiff", "$points")
    v.forEachIndexed { i, t ->
        Text(
            t, Modifier.width(STAT_COLS[i].second.dp), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End,
            fontWeight = if (i == v.lastIndex) FontWeight.Bold else null,
            maxLines = 1, softWrap = false,
        )
    }
}

/** İç saha ya da deplasman puan durumu (yalnızca o taraftaki maçlardan; bölge rengi ve reyting yok) */
@Composable
private fun SplitTable(engine: Engine, comp: Competition, home: Boolean, onTeam: ((String) -> Unit)?) {
    val rows by produceState<List<com.mactahmin.app.core.StandingRow>?>(null, engine, comp, home) {
        value = withContext(Dispatchers.Default) { engine.splitTable(comp, home) }
    }
    val list = rows
    when {
        list == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        list.isEmpty() -> Text("Bu sezon için puan durumu henüz yok.", style = MaterialTheme.typography.bodyMedium)
        else -> Column {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 4.dp)) {
                Text("#", Modifier.width(30.dp), style = MaterialTheme.typography.labelMedium)
                Text("Takım", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                StatHeader()
            }
            HorizontalDivider()
            list.forEachIndexed { i, r ->
                Row(
                    Modifier.fillMaxWidth()
                        .then(if (onTeam != null) Modifier.clickable { onTeam(r.team) } else Modifier)
                        .padding(vertical = 5.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(" ${i + 1}", Modifier.width(30.dp), style = MaterialTheme.typography.bodySmall)
                    TeamLogo(r.team, 16.dp)
                    Spacer(Modifier.width(6.dp))
                    TeamNameText(r.team, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    StatCells(r.played, r.won, r.drawn, r.lost, r.goalDiff, r.won * 3 + r.drawn)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (home) "Yalnızca takımların kendi sahasındaki lig maçları." else "Yalnızca takımların deplasmandaki lig maçları.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun pctOf(n: Int, of: Int): String = "%" + if (of == 0) 0 else (100.0 * n / of).roundToInt()

/**
 * Lig istatistikleri (bu sezonun oynanmış lig maçlarından, site table.js statsCard ile aynı): maç başına gol / korner /
 * kart, maç sonuçları dağılımı, gol sıklıkları ve takımların öne çıkanları (dokununca takım sayfası).
 */
@Composable
private fun LeagueStatsCard(engine: Engine, comp: Competition, onTeam: ((String) -> Unit)?) {
    val sum by produceState<Pair<Boolean, LeagueStats.Summary?>>(false to null, engine, comp) {
        value = true to withContext(Dispatchers.Default) { engine.leagueSummary(comp) }
    }
    val s = sum.second ?: return
    Spacer(Modifier.height(12.dp))
    ThemedSection("Lig istatistikleri", padding = 14.dp, trailing = "${s.games} maç") {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TeamStat("Gol / maç", LeagueStats.dec(s.goalsPerGame), Modifier.weight(1f))
                s.cornersPerGame?.let { TeamStat("Korner / maç", LeagueStats.dec(it), Modifier.weight(1f)) }
                s.yellowsPerGame?.let { TeamStat("Sarı kart / maç", LeagueStats.dec(it), Modifier.weight(1f)) }
            }
            Spacer(Modifier.height(12.dp))
            ResultSplit(s.homeWins, s.draws, s.awayWins)
            Spacer(Modifier.height(12.dp))
            ShareRow("3 ve üzeri gollü maçlar", s.threePlus, s.games)
            ShareRow("İki takımın da gol attığı maçlar", s.bothScored, s.games)
            ShareRow("Golsüz biten maçlar", s.goalless, s.games)
            if (s.cardGames > 0 && s.reds > 0) {
                Text(
                    "Bu sezon ${s.reds} kırmızı kart gösterildi.",
                    Modifier.padding(top = 2.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (s.leaders.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(
                "Takımlar",
                Modifier.padding(horizontal = 16.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(2.dp))
            s.leaders.forEachIndexed { i, l ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Row(
                    Modifier.fillMaxWidth()
                        .then(if (onTeam != null) Modifier.clickable { onTeam(l.team) } else Modifier)
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TeamLogo(l.team, 22.dp)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(l.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        TeamNameText(l.team, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(l.value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                }
            }
        }
    }
}

/** "3 ve üzeri gollü maçlar  %60" + ince çubuk */
@Composable
internal fun ShareRow(label: String, n: Int, of: Int) {
    Column(Modifier.padding(bottom = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$n maç · ${pctOf(n, of)}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        Spacer(Modifier.height(4.dp))
        val f = if (of == 0) 0f else (n.toFloat() / of).coerceIn(0f, 1f)
        Box(Modifier.fillMaxWidth().height(5.dp).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), RoundedCornerShape(50))) {
            if (f > 0f) Box(Modifier.fillMaxWidth(f).height(5.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(50)))
        }
    }
}

/** Kupa grubu: sıra, takım, oynanan, galibiyet, beraberlik, mağlubiyet, averaj, puan (oynanmış maçlardan); takıma dokununca takım sayfası */
@Composable
private fun GroupTable(name: String, rows: List<CupTableRow>, onTeam: ((String) -> Unit)? = null) {
    Surface(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(name, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                StatHeader()
            }
            rows.forEach { r ->
                val gd = r.goalsFor - r.goalsAgainst
                Row(
                    Modifier.fillMaxWidth()
                        .then(if (onTeam != null) Modifier.clickable { onTeam(r.team) } else Modifier)
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("${r.rank}", Modifier.width(20.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TeamLogo(r.team, 16.dp)
                    Spacer(Modifier.width(6.dp))
                    TeamNameText(r.team, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    StatCells(r.played, r.won, r.drawn, r.lost, gd, r.points)
                }
            }
        }
    }
}

@Composable
private fun TieTeam(team: String, goals: Int?, winner: String?, won: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        TeamLogo(team, 18.dp)
        Spacer(Modifier.width(8.dp))
        TeamNameText(
            team,
            Modifier.weight(1f),
            fontWeight = if (won) TeamType.emphasis else null,
            color = if (winner != null && !won) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
        )
        Text(goals?.toString().orEmpty(), style = MaterialTheme.typography.bodyMedium, fontWeight = if (won) FontWeight.ExtraBold else FontWeight.Normal)
    }
}

fun tableTitle(comp: Competition, live: Boolean = false): String {
    return when {
        comp.domestic -> "${comp.label} · " + (if (live) "Canlı puan durumu" else "Puan durumu")
        comp.localCup -> "${comp.title} · Turnuva ağacı"
        comp.national -> "${comp.title} · Puan durumu"
        else -> "${comp.title} · " + (if (live) "Canlı lig aşaması" else "Lig aşaması")
    }
}


/**
 * Canlı puan durumu: güncel tablo + oynanmakta olan maçların anlık skorları ("şu an bitse").
 * Maçı süren takımların yazıları kırmızı; yanında skor ve dakika, sırası değişenlerde ▲ / ▼.
 * [highlight] takımları (ör. analizdeki maçın takımları) arka planla vurgulanır.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LeagueTable(
    engine: Engine,
    comp: Competition,
    highlight: Set<String>,
    live: Map<String, LiveScore>,
    /** satıra dokununca takım sayfası */
    onTeam: ((String) -> Unit)? = null,
) {
    // Avrupa kupası tablosu ilk kullanımda binlerce simülasyon çalıştırır: ana iş parçacığını bekletmesin.
    // Lig tablosu hızlı, hemen hesaplanır (sayfa boş açılmasın). Canlı güncellemede eski tablo yenisi gelene dek kalır.
    val state = remember(engine, comp) {
        mutableStateOf(if (comp.domestic) engine.liveTable(comp, live) else null)
    }
    LaunchedEffect(engine, comp, live) {
        state.value = withContext(Dispatchers.Default) { engine.liveTable(comp, live) }
    }
    val lines = state.value
    if (lines == null) {
        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }
    val ratings = if (comp.domestic) engine.leagueElo(comp) else engine.knockoutElo(comp)
    val elo: (String) -> Double = { ratings[it] }
    if (lines.isEmpty()) {
        Text("Bu sezon için puan durumu henüz yok.", style = MaterialTheme.typography.bodyMedium)
        return
    }
    val anyLive = lines.any { it.liveApplied }
    val hl = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 4.dp)) {
            Text("#", Modifier.width(30.dp), style = MaterialTheme.typography.labelMedium)
            Text("Takım (Reyting)", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            StatHeader()
        }
        HorizontalDivider()
        lines.forEachIndexed { i, l ->
            val rank = i + 1
            val mine = l.team in highlight
            // sahadaki takımlar ayrıca işaretlenmez; yalnızca vurgulanan (analizdeki maçın) takımları belirgin
            val color = Color.Unspecified
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (mine) hl else Color.Transparent, RoundedCornerShape(6.dp))
                    .then(if (onTeam != null) Modifier.clickable { onTeam(l.team) } else Modifier)
                    .padding(vertical = 5.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val zone = if (comp.domestic) {
                    engine.zone(comp, rank)?.let { Color(it.color) } ?: Color.Transparent
                } else when {
                    rank <= 8 -> ResultColors.win
                    rank <= 24 -> Color(0xFF3F88C5)
                    else -> Color.Transparent
                }
                Row(Modifier.width(30.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(3.dp).height(16.dp).background(zone))
                    Text(" $rank", style = MaterialTheme.typography.bodySmall, color = color)
                    when {
                        rank < l.baseRank -> Text("▲", style = MaterialTheme.typography.labelSmall, color = ResultColors.win)
                        rank > l.baseRank -> Text("▼", style = MaterialTheme.typography.labelSmall, color = ResultColors.loss)
                    }
                }
                TeamLogo(l.team, 16.dp)
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    // ad sığmazsa kısa ad (TeamNameText), reyting hep görünür
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TeamNameText(
                            l.team, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (mine) FontWeight.Bold else FontWeight.Normal, color = color,
                        )
                        Text(
                            teamWithRating("", elo(l.team)), style = MaterialTheme.typography.bodySmall,
                            maxLines = 1, softWrap = false,
                        )
                    }
                    if (l.deduction != 0) {
                        Text("−${l.deduction} puan ceza", style = MaterialTheme.typography.labelSmall, color = ResultColors.loss, fontWeight = FontWeight.SemiBold)
                    }
                }
                StatCells(l.played, l.won, l.drawn, l.lost, l.goalDiff, l.points)
            }
        }
        Spacer(Modifier.height(6.dp))
        // sıranın anlamı (Avrupa kupaları, küme düşme): tablonun hemen altında
        val zones = if (comp.domestic) engine.zoneLegend(comp) else emptyList()
        if (zones.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                zones.forEach { z ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(4.dp).height(14.dp).background(Color(z.color), RoundedCornerShape(2.dp)))
                        Spacer(Modifier.width(5.dp))
                        Text(z.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Text(Zones.note(comp), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(4.dp))
        }
        Text(
            buildString {
                if (anyLive) append("Canlı: oynanmakta olan maçlar \"şu an bitse\" gibi işlendi; ▲/▼ sıra değişimi. ")
                append(
                    if (comp.domestic) "Parantez içindeki sayı lig reytingidir."
                    else "Yeşil: doğrudan Son 16, mavi: play-off. Parantez içi Avrupa reytingidir."
                )
            },
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Puan durumlarında yarışma seçici: seçili yarışma logolu başlıkla, açılır listede Ligler ve Avrupa grupları */
@Composable
private fun CompPicker(comp: Competition, comps: List<Competition>, onPick: (Competition) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val canPick = comps.size > 1
    Box(Modifier.fillMaxWidth().padding(top = 2.dp, bottom = 6.dp)) {
        SoftCard(Modifier.fillMaxWidth(), onClick = if (canPick) ({ open = true }) else null) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (comp.country == null) {
                    CompLogo(comp, 24.dp)
                    if (com.mactahmin.app.data.MediaSwitch.logos) Spacer(Modifier.width(8.dp))
                }
                CompTitle(comp, Modifier.weight(1f), MaterialTheme.typography.titleMedium, logo = 22.dp)
                if (canPick) {
                    Spacer(Modifier.width(8.dp))
                    // aşağı ok (liste açıkken yukarı döner)
                    ExpandChevron(!open, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
        androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val groups = listOf(
                "LİGLER" to comps.filter { it.domestic },
                "AVRUPA" to comps.filter { it.euro },
                "MİLLİ TAKIMLAR" to comps.filter { it.national },
            )
            groups.filter { it.second.isNotEmpty() }.forEach { (title, list) ->
                Text(
                    title,
                    Modifier.padding(start = 16.dp, top = 10.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
                list.forEach { c ->
                    androidx.compose.material3.DropdownMenuItem(
                        leadingIcon = if (c.country == null) ({ CompLogo(c, 22.dp) }) else null,
                        text = {
                            CompTitle(
                                c, style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (c == comp) FontWeight.Bold else FontWeight.Normal,
                            )
                        },
                        onClick = { open = false; onPick(c) },
                    )
                }
            }
        }
    }
}
