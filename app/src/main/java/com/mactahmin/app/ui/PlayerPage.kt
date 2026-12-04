package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.drawText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.foundation.text.appendInlineContent
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.Match
import com.mactahmin.app.core.Names
import com.mactahmin.app.data.PlayerGame
import com.mactahmin.app.data.PlayerInfo
import com.mactahmin.app.data.Players
import com.mactahmin.app.data.Squad
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.launch

/** Oyuncu sayfasını açar: (oyuncu kimliği, takım kimliği, ad). Kadrolardan ve aramadan kullanılır. */
val LocalOpenPlayer = staticCompositionLocalOf<((String, String?, String) -> Unit)?> { null }

sealed interface SquadLoad {
    data object Loading : SquadLoad
    data object Failed : SquadLoad
    class Ready(val squad: Squad) : SquadLoad
}

/**
 * Takımın oyuncu verisi: önce bellekteki / telefondaki kopya anında gösterilir, sonra (eskimişse) ağdan tazelenir.
 * Tazeleme başarısız olursa eldeki kopya kalır.
 */
@Composable
fun rememberSquad(season: String, teamId: String?): State<SquadLoad> {
    val ctx = LocalContext.current.applicationContext
    val initial = remember(season, teamId) { teamId?.let { Players.peek(season, it) }?.let { SquadLoad.Ready(it) } ?: SquadLoad.Loading }
    return produceState(initial, season, teamId) {
        if (teamId == null) { value = SquadLoad.Failed; return@produceState }
        if (value !is SquadLoad.Ready) Players.squad(ctx, season, teamId, allowNetwork = false)?.let { value = SquadLoad.Ready(it) }
        val fresh = Players.squad(ctx, season, teamId)
        value = when {
            fresh != null -> SquadLoad.Ready(fresh)
            value is SquadLoad.Ready -> value
            else -> SquadLoad.Failed
        }
    }
}

private val GAME_DAY = DateTimeFormatter.ofPattern("dd.MM", TR)

/** Mevki kodu -> Türkçe */
fun positionLabel(pos: String?): String? {
    val p = (pos ?: return null).uppercase()
    return when {
        p.isBlank() -> null
        p == "G" || p.startsWith("G") -> "Kaleci"
        p == "D" -> "Defans"
        p == "M" -> "Orta saha"
        p == "F" -> "Forvet"
        p.startsWith("CD") || p == "SW" -> "Stoper"
        p == "LB" || p == "RB" -> "Bek"
        p.endsWith("WB") -> "Kanat bek"
        p.startsWith("DM") -> "Ön libero"
        p.startsWith("AM") -> "Ofansif orta saha"
        p == "LW" || p == "RW" || p == "LM" || p == "RM" -> "Kanat"
        p == "SUB" -> null
        p.startsWith("CF") || p.endsWith("CF") || p.startsWith("ST") || p == "LF" || p == "RF" -> "Forvet"
        p.startsWith("CM") || p.endsWith("CM") || p == "M" -> "Orta saha"
        else -> null
    }
}

private val NATION_TR = mapOf(
    "England" to "İngiltere", "Scotland" to "İskoçya", "Wales" to "Galler", "Northern Ireland" to "Kuzey İrlanda",
    "Republic of Ireland" to "İrlanda", "Ireland" to "İrlanda", "Turkey" to "Türkiye", "Türkiye" to "Türkiye",
    "Ivory Coast" to "Fildişi Sahili", "Côte d'Ivoire" to "Fildişi Sahili", "Czech Republic" to "Çekya", "Czechia" to "Çekya",
    "DR Congo" to "Demokratik Kongo", "Congo DR" to "Demokratik Kongo", "Bosnia-Herzegovina" to "Bosna-Hersek",
    "Bosnia and Herzegovina" to "Bosna-Hersek", "Cape Verde" to "Yeşil Burun Adaları", "Cape Verde Islands" to "Yeşil Burun Adaları",
    "USA" to "ABD", "United States" to "ABD", "Kosovo" to "Kosova", "Curacao" to "Curaçao", "Korea Republic" to "Güney Kore",
    "North Macedonia" to "Kuzey Makedonya", "The Gambia" to "Gambiya", "Gambia" to "Gambiya", "Guinea-Bissau" to "Gine-Bissau",
)
private val ISO_BY_EN: Map<String, String> by lazy {
    Locale.getISOCountries().associateBy { Locale("", it).getDisplayCountry(Locale.ENGLISH) }
}

/** İngilizce ülke adı -> Türkçe (bilinmiyorsa olduğu gibi) */
fun nationTr(en: String?): String? {
    if (en.isNullOrBlank()) return null
    NATION_TR[en]?.let { return it }
    val iso = ISO_BY_EN[en] ?: return en
    return Locale("", iso).getDisplayCountry(TR).ifBlank { en }
}

private fun resultTr(c: Char) = when (c) { 'W' -> 'G'; 'D' -> 'B'; else -> 'M' }

/**
 * Oyuncu sayfası: kimlik bilgisi, sezon özeti, son maçların form grafiği, turnuvalara göre döküm ve maç listesi.
 * Veri takım dosyasından gelir (oyuncunun bu sezonki bütün maçları, takım değiştirdiyse eski takımıyla da).
 */
@Composable
fun PlayerPage(
    engine: Engine,
    playerId: String,
    teamId: String?,
    fallbackName: String,
    onTeam: (String) -> Unit,
    onMatch: (Match) -> Unit,
) {
    val season = engine.currentSeason
    val load = rememberSquad(season, teamId).value
    val player = (load as? SquadLoad.Ready)?.squad?.player(playerId)
    val teamName = teamId?.let { engine.teamById[it] }
    when {
        player != null -> PlayerContent(engine, player, teamId, teamName, onTeam, onMatch)
        load is SquadLoad.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        else -> Column(Modifier.fillMaxSize().padding(12.dp)) {
            InfoCard(
                if (load is SquadLoad.Failed) {
                    if (teamId == null) "$fallbackName için oyuncu bilgisi yok."
                    else "$fallbackName için oyuncu bilgisi bulunamadı: bu takımın oyuncu verisi henüz yok ya da internet bağlantısı kesik."
                }
                else "$fallbackName için bu sezon kayıtlı maç yok."
            )
        }
    }
}

@Composable
private fun PlayerContent(
    engine: Engine,
    p: PlayerInfo,
    teamId: String?,
    teamName: String?,
    onTeam: (String) -> Unit,
    onMatch: (Match) -> Unit,
) {
    val games = p.games
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    fun matchOf(g: PlayerGame): Match? {
        val team = engine.teamById[g.team] ?: return null
        val opp = engine.teamById[g.opp] ?: return null
        return engine.teamSeasonMatches(team, engine.currentSeason).firstOrNull { m ->
            m.date == g.date && (m.home == opp || m.away == opp)
        } ?: engine.teamSeasonMatches(team, engine.currentSeason).firstOrNull { m ->
            // tarih saat farkıyla bir gün kaymış olabilir
            (m.home == opp || m.away == opp) && kotlin.math.abs(m.date.toEpochDay() - g.date.toEpochDay()) <= 1 && m.comp.code == g.compCode
        }
    }
    // maç araması arka planda (sezonun bütün maçları taranır; dokunuşta takılma olmasın)
    fun open(g: PlayerGame) {
        scope.launch {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { matchOf(g) }?.let(onMatch)
        }
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "head") { PlayerHeader(p, teamName, onTeam) }
        item(key = "status") { PlayerStatus(engine, p) }
        item(key = "season") { SeasonCard(engine, p) }
        if (games.any { it.detail != null }) item(key = "detail") { DetailStatsCard(p) }
        if (games.isNotEmpty()) {
            if (games.count { it.rating != null } >= 2) item(key = "rating") { RatingChart(engine, games) { g -> open(g) } }
            item(key = "form") { FormChart(engine, games.takeLast(10)) { g -> open(g) } }
            val byComp = games.groupBy { it.compCode }
            if (byComp.size > 1) item(key = "comps") {
                SectionCard("Turnuvalara göre") {
                    StatHeader(if (p.isKeeper) listOf("Maç", "Dk", "Kurt.", "Yedi") else listOf("Maç", "Dk", "Gol", "Asist"))
                    byComp.entries.sortedBy { (c, _) -> com.mactahmin.app.core.Competition.entries.indexOfFirst { it.code == c } }.forEach { (c, list) ->
                        val comp = list.first().comp
                        StatLine(
                            comp?.title?.substringBefore(" (") ?: c,
                            listOf("${list.size}", "${list.sumOf { it.minutes ?: 0 }}") + if (p.isKeeper) listOf("${list.sumOf { it.saves }}", "${list.sumOf { it.conceded }}")
                            else listOf("${list.sumOf { it.goals }}", "${list.sumOf { it.assists }}"),
                        )
                    }
                }
            }
            item(key = "games-title") {
                Text(
                    "Maçlar",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(start = 4.dp, top = 4.dp),
                )
            }
            item(key = "games") {
                SoftCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(vertical = 4.dp)) {
                        val rev = games.asReversed()
                        rev.forEachIndexed { i, g ->
                            GameRow(engine, g) { open(g) }
                            if (i < rev.lastIndex) HorizontalDivider(Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                        }
                    }
                }
            }
        } else item(key = "none") { InfoCard("Bu sezon henüz maça çıkmadı.") }
    }
}

@Composable
private fun PlayerHeader(p: PlayerInfo, teamName: String?, onTeam: (String) -> Unit) {
    SoftCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box {
                PlayerAvatar(
                    p.photo, initialsOf(p.name), 68.dp,
                    background = MaterialTheme.colorScheme.primaryContainer,
                    content = MaterialTheme.colorScheme.onPrimaryContainer,
                    ring = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                )
                // forma numarası rozeti
                p.no?.takeIf { it.isNotBlank() }?.let { no ->
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(24.dp)
                            .background(MaterialTheme.colorScheme.primary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(no, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(p.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                if (teamName != null) {
                    Row(
                        Modifier.clickable { onTeam(teamName) }.padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TeamLogo(teamName, 18.dp)
                        Spacer(Modifier.width(6.dp))
                        TeamNameText(
                            teamName,
                            color = MaterialTheme.colorScheme.primary,
                            suffix = if (p.left) " (artık kadroda değil)" else "",
                        )
                    }
                }
                val info = listOfNotNull(
                    positionLabel(p.pos),
                    p.age?.let { "$it yaş" },
                    p.heightCm?.let { "$it cm" },
                    nationTr(p.nation),
                )
                if (info.isNotEmpty()) {
                    Text(info.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // doğum tarihi ve kilo (profil verisi)
                val born = listOfNotNull(
                    p.dob?.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM yyyy", java.util.Locale.forLanguageTag("tr"))),
                    p.birthPlace,
                    p.birthCountry?.takeIf { it != p.nation }?.let { nationTr(it) },
                )
                val body = listOfNotNull(
                    born.takeIf { it.isNotEmpty() }?.let { "Doğum: " + it.joinToString(", ") },
                    p.weightKg?.let { "$it kg" },
                )
                if (body.isNotEmpty()) {
                    Text(body.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SeasonCard(engine: Engine, p: PlayerInfo) {
    SectionCard("${seasonLabel(engine.currentSeason)} sezonu (bütün turnuvalar)") {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tile("Maç", "${p.apps}", Modifier.weight(1f))
            Tile("Dakika", "${p.minutes}", Modifier.weight(1.2f))
            if (p.isKeeper) {
                val clean = p.games.count { it.starter && it.ga == 0 && (it.minutes ?: 0) >= 60 }
                Tile("Kurtarış", "${p.games.sumOf { it.saves }}", Modifier.weight(1.2f))
                Tile("Gol yemedi", "$clean", Modifier.weight(1.3f))
            } else {
                Tile("Gol", "${p.goals}", Modifier.weight(1f))
                Tile("Asist", "${p.assists}", Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(8.dp))
        val parts = ArrayList<String>()
        if (p.apps > 0) parts += "${p.starts} maçta ilk 11, ${p.apps - p.starts} maçta sonradan girdi"
        val mins = p.minutes
        if (!p.isKeeper && mins >= 270 && p.goals + p.assists > 0) {
            parts += "her ${mins / (p.goals + p.assists)} dakikada bir gol katkısı"
        }
        if (!p.isKeeper) {
            val shots = p.games.sumOf { it.shots }
            if (shots > 0) parts += "$shots şut (${p.games.sumOf { it.onTarget }} isabetli)"
        } else {
            val conceded = p.games.sumOf { it.conceded }
            parts += "$conceded gol yedi"
        }
        if (p.yellow + p.red > 0) parts += "${p.yellow} sarı" + if (p.red > 0) ", ${p.red} kırmızı kart" else " kart"
        if (parts.isNotEmpty()) {
            Text(
                parts.joinToString(" · ").replaceFirstChar { it.uppercase(TR) } + ".",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Tile(label: String, value: String, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier) {
        Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

/** Son maçlar: çubuk oynadığı dakikayı gösterir (ilk 11 koyu, sonradan girdiği maç açık); üstünde gol ve asist */
/**
 * Form grafiği: son 15 maçın maç puanı (0-10) çizgi olarak; kesik çizgi sezon ortalaması. Noktaya dokununca o maçın
 * bilgisi altta görünür, bilgiye dokununca maç açılır. Üstte form puanı (son 5 maç, dakikayla ağırlıklı).
 */
@Composable
private fun RatingChart(engine: Engine, all: List<PlayerGame>, onGame: (PlayerGame) -> Unit) {
    val rated = all.filter { it.rating != null }
    val games = rated.takeLast(15)
    val season = rated.sumOf { it.rating!! } / rated.size
    val form = com.mactahmin.app.data.formOf(all)
    var sel by androidx.compose.runtime.remember(games) { androidx.compose.runtime.mutableIntStateOf(games.lastIndex) }
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surface
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val lo = kotlin.math.floor(minOf(5.5, games.minOf { it.rating!! } - 0.2)).toFloat()
    val hi = kotlin.math.ceil(maxOf(8.5, games.maxOf { it.rating!! } + 0.2)).toFloat()
    val labelStyle = MaterialTheme.typography.labelSmall
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    SectionCard("Form grafiği") {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                form?.let { fmt1(it) } ?: "–",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.padding(bottom = 4.dp)) {
                Text("form puanı (son 5 maç)", style = MaterialTheme.typography.labelMedium, color = ink)
                val diff = form?.let { it - season }
                Text(
                    "sezon ortalaması ${fmt1(season)}" + when {
                        diff == null -> ""
                        diff >= 0.15 -> " · yükselişte"
                        diff <= -0.15 -> " · düşüşte"
                        else -> " · istikrarlı"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = ink,
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        androidx.compose.foundation.Canvas(
            Modifier
                .fillMaxWidth()
                .height(140.dp)
                .pointerInput(games) {
                    detectTapGestures { pos ->
                        val left = 28.dp.toPx(); val w = size.width - left - 8.dp.toPx()
                        if (games.size > 1) {
                            val i = ((pos.x - left) / (w / (games.size - 1))).let { kotlin.math.round(it).toInt() }
                            sel = i.coerceIn(0, games.lastIndex)
                        }
                    }
                },
        ) {
            val left = 28.dp.toPx(); val right = 8.dp.toPx(); val top = 8.dp.toPx(); val bottom = 8.dp.toPx()
            val w = size.width - left - right; val h = size.height - top - bottom
            fun y(v: Float) = top + h * (1f - (v - lo) / (hi - lo))
            fun x(i: Int) = left + if (games.size == 1) w / 2 else w * i / (games.size - 1)
            // yatay ızgara: tam puanlarda, solda etiket
            var v = kotlin.math.ceil(lo).toInt()
            while (v <= hi) {
                val yy = y(v.toFloat())
                drawLine(grid.copy(alpha = 0.6f), androidx.compose.ui.geometry.Offset(left, yy), androidx.compose.ui.geometry.Offset(size.width - right, yy), 1.dp.toPx())
                val t = measurer.measure("$v", labelStyle.copy(color = ink))
                drawText(t, topLeft = androidx.compose.ui.geometry.Offset(left - t.size.width - 6.dp.toPx(), yy - t.size.height / 2))
                v++
            }
            // sezon ortalaması: kesik çizgi
            val ya = y(season.toFloat())
            drawLine(
                ink.copy(alpha = 0.7f), androidx.compose.ui.geometry.Offset(left, ya), androidx.compose.ui.geometry.Offset(size.width - right, ya),
                1.5.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())),
            )
            // seçili maç: dikey çizgi
            if (sel in games.indices) drawLine(grid, androidx.compose.ui.geometry.Offset(x(sel), top), androidx.compose.ui.geometry.Offset(x(sel), top + h), 1.dp.toPx())
            val path = androidx.compose.ui.graphics.Path()
            games.forEachIndexed { i, g -> val p = androidx.compose.ui.geometry.Offset(x(i), y(g.rating!!.toFloat())); if (i == 0) path.moveTo(p.x, p.y) else path.lineTo(p.x, p.y) }
            drawPath(path, line, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
            games.forEachIndexed { i, g ->
                val c = androidx.compose.ui.geometry.Offset(x(i), y(g.rating!!.toFloat()))
                val r = (if (i == sel) 6.dp else 4.dp).toPx()
                drawCircle(surface, r + 2.dp.toPx(), c)   // nokta çevresinde yüzey halkası
                drawCircle(line, r, c)
            }
        }
        Spacer(Modifier.height(6.dp))
        games.getOrNull(sel)?.let { g ->
            val opp = engine.teamById[g.opp]
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onGame(g) }.padding(horizontal = 4.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (opp != null) TeamLogo(opp, 20.dp) else Spacer(Modifier.width(20.dp))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        (if (g.home) "" else "@ ") + (opp ?: "Rakip") + "  ${g.gf}-${g.ga}",
                        style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                    )
                    Text(
                        g.date.format(GAME_DAY) + " · " + (g.comp?.short ?: g.compCode) + " · " + (g.minutes?.let { "$it dk" } ?: "–"),
                        style = MaterialTheme.typography.labelSmall, color = ink,
                    )
                }
                Text(fmt1(g.rating!!), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            "Maç puanı 0-10 (oyuncunun maçtaki performansı). Kesik çizgi: sezon ortalaması. Noktaya dokunun, maç bilgisi altta görünür.",
            style = MaterialTheme.typography.labelSmall,
            color = ink,
        )
    }
}

private fun fmt1(x: Double): String = String.format(java.util.Locale.forLanguageTag("tr"), "%.1f", x)

@Composable
private fun FormChart(engine: Engine, games: List<PlayerGame>, onGame: (PlayerGame) -> Unit) {
    SectionCard("Son ${games.size} maç") {
        val barMax = 64.dp
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            games.forEach { g ->
                Column(
                    Modifier.weight(1f).clickable { onGame(g) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.height(14.dp), contentAlignment = Alignment.Center) {
                        GoalAssistMarks(g.goals, g.assists, 10.dp, compact = true)
                    }
                    Spacer(Modifier.height(2.dp))
                    Box(Modifier.height(barMax).fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        val frac = ((g.minutes ?: 45) / 90f).coerceIn(0.06f, 1f)
                        Box(
                            Modifier
                                .fillMaxWidth(0.62f)
                                .fillMaxHeight(frac)
                                .background(
                                    MaterialTheme.colorScheme.primary.copy(alpha = if (g.starter) 0.9f else 0.4f),
                                    RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp),
                                ),
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(g.minutes?.let { "$it'" } ?: "–", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    Spacer(Modifier.height(3.dp))
                    val opp = engine.teamById[g.opp]
                    if (opp != null) TeamLogo(opp, 18.dp) else Spacer(Modifier.height(18.dp))
                    Spacer(Modifier.height(3.dp))
                    FormBadge(resultTr(g.result))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        val ball = { color: Color ->
            androidx.compose.foundation.text.InlineTextContent(
                androidx.compose.ui.text.Placeholder(1.1.em, 1.1.em, androidx.compose.ui.text.PlaceholderVerticalAlign.Center),
            ) { SoccerBall(11.dp, color) }
        }
        Text(
            androidx.compose.ui.text.buildAnnotatedString {
                append("Çubuk: oynadığı dakika (açık renk: sonradan girdi) · ")
                appendInlineContent("gol", "⚽"); append(" gol · ")
                appendInlineContent("asist", "⚽"); append(" asist")
            },
            inlineContent = mapOf("gol" to ball(BALL_GOAL), "asist" to ball(BALL_ASSIST)),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Oynadığı maç: "Ev sahibi  skor  Deplasman", iki takım logosuyla; oyuncunun takımı kalın. Alt satırda ilk 11 /
 * sonradan girdi, dakika, gol (siyah-beyaz top), asist (yeşil-beyaz top) ve kartlar. Skorun rengi oyuncunun
 * takımına göre: kazandı yeşil, berabere gri, kaybetti kırmızı.
 */
@Composable
private fun GameRow(engine: Engine, g: PlayerGame, onClick: () -> Unit) {
    val mine = engine.teamById[g.team]
    val opp = engine.teamById[g.opp]
    val home = if (g.home) mine else opp
    val away = if (g.home) opp else mine
    val hg = if (g.home) g.gf else g.ga
    val ag = if (g.home) g.ga else g.gf
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.width(44.dp)) {
            Text(g.date.format(GAME_DAY), style = MaterialTheme.typography.labelMedium)
            Text(g.comp?.short ?: g.compCode, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameSide(home, own = g.home, start = false, Modifier.weight(1f))
                val color = when (g.result) { 'W' -> ResultColors.win; 'D' -> ResultColors.draw; else -> ResultColors.loss }
                Box(
                    Modifier.padding(horizontal = 6.dp).width(44.dp)
                        .background(color.copy(alpha = 0.14f), RoundedCornerShape(6.dp)).padding(vertical = 3.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("$hg-$ag", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1)
                }
                GameSide(away, own = !g.home, start = true, Modifier.weight(1f))
            }
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                val sub = listOfNotNull(if (g.starter) "İlk 11" else "Sonradan girdi", g.minutes?.let { "$it dk" })
                Text(
                    sub.joinToString(" · "), Modifier.weight(1f, fill = false),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                GoalAssistMarks(g.goals, g.assists, 14.dp)
                if (g.yellow > 0 && g.red == 0) Box(Modifier.width(8.dp).height(12.dp).background(ResultColors.value, RoundedCornerShape(2.dp)))
                if (g.red > 0) Box(Modifier.width(8.dp).height(12.dp).background(ResultColors.loss, RoundedCornerShape(2.dp)))
            }
        }
    }
}

/** Maç satırında bir takım: ev sahibi sağa yaslı (ad, logo), deplasman sola yaslı (logo, ad) */
@Composable
private fun GameSide(team: String?, own: Boolean, start: Boolean, modifier: Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        val logo: @Composable () -> Unit = {
            if (team != null) TeamLogo(team, 18.dp) else Spacer(Modifier.width(18.dp))
        }
        if (start) { logo(); Spacer(Modifier.width(6.dp)) }
        TeamNameText(
            team ?: "Rakip",
            Modifier.weight(1f),
            style = TeamType.row,
            fontWeight = if (own) TeamType.emphasis else null,
            textAlign = if (start) TextAlign.Start else TextAlign.End,
            maxLines = 2,
        )
        if (!start) { Spacer(Modifier.width(6.dp)); logo() }
    }
}

/** Sıradaki maçta sakat / cezalı / şüpheli ise uyarı kartı (veri deposundaki maç bilgisi; yoksa hiçbir şey) */
@Composable
private fun PlayerStatus(engine: Engine, p: PlayerInfo) {
    val ctx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val st by androidx.compose.runtime.produceState<Pair<com.mactahmin.app.data.MatchExtra, com.mactahmin.app.data.Absence>?>(null, p.id) {
        value = runCatching { com.mactahmin.app.data.MatchData.playerStatus(ctx, engine.currentSeason, p.id, engine.today) }.getOrNull()
    }
    val (x, ab) = st ?: return
    val opp = engine.apiTeams[x.homeApi]?.let { h -> engine.apiTeams[x.awayApi]?.let { a -> h to a } }
    val fmt = java.time.format.DateTimeFormatter.ofPattern("d MMMM EEEE", java.util.Locale.forLanguageTag("tr"))
    SoftCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (ab.suspended) "🟥" else if (ab.doubtful) "⚠️" else "🩹", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    when {
                        ab.doubtful -> "Sıradaki maçta oynaması şüpheli"
                        ab.suspended -> "Sıradaki maçta cezalı"
                        else -> "Sıradaki maçta yok"
                    },
                    style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold,
                )
                Text(
                    ab.reasonTr + " · " + fmt.format(x.date) + (opp?.let { (h, a) -> " · ${Names.display(h)} - ${Names.display(a)}" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            AbsenceChip(ab)
        }
    }
}

/** Sezonun ayrıntılı istatistikleri (maç maç kayıtlardan): toplam ve 90 dakikada */
@Composable
private fun DetailStatsCard(p: PlayerInfo) {
    val gs = p.games.filter { it.detail != null }
    if (gs.isEmpty()) return
    val mins = gs.sumOf { it.minutes ?: 0 }
    fun sum(i: Int): Int? = gs.mapNotNull { it.d(i) }.takeIf { it.isNotEmpty() }?.sum()
    fun per90(v: Int?): String = if (v == null || mins < 90) "–" else String.format(java.util.Locale.forLanguageTag("tr"), "%.1f", v * 90.0 / mins)
    fun pct(a: Int?, b: Int?): String = if (a == null || b == null || b == 0) "–" else "%${(a * 100 + b / 2) / b}"
    SectionCard("Ayrıntılı istatistikler") {
        Text(
            "${gs.size} maç, $mins dakika (bu sezon, ayrıntılı kaydı olan maçlar)",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(8.dp))
        StatHeader(listOf("Toplam", "90 dk", "Oran"))
        val passes = sum(0); val acc = sum(2)
        val duels = sum(6); val won = sum(7)
        val drb = sum(8); val drbOk = sum(9)
        val rows = listOf(
            Triple("Pas", passes, pct(acc, passes)),
            Triple("Kilit pas", sum(1), ""),
            Triple("Başarılı çalım", drbOk, pct(drbOk, drb)),
            Triple("Kazanılan ikili", won, pct(won, duels)),
            Triple("Top kapma", sum(3), ""),
            Triple("Pas arası", sum(5), ""),
            Triple("Şut engelleme", sum(4), ""),
            Triple("Çalımla geçildi", sum(10), ""),
            Triple("Maruz kaldığı faul", sum(11), ""),
            Triple("Yaptığı faul", sum(12), ""),
            Triple("Ofsayt", sum(13), ""),
        )
        rows.forEach { (label, v, ratio) -> if (v != null) StatLine(label, listOf(v.toString(), per90(v), ratio)) }
        val pens = listOf(
            "Kazandırdığı penaltı" to sum(14), "Yaptırdığı penaltı" to sum(15), "Penaltı golü" to sum(16),
            "Kaçırdığı penaltı" to sum(17), "Kurtardığı penaltı" to sum(18),
        ).filter { (it.second ?: 0) > 0 }
        pens.forEach { (label, v) -> StatLine(label, listOf(v.toString(), "", "")) }
        val cap = gs.count { it.d(19) == 1 }
        if (cap > 0) StatLine("Kaptanlık", listOf("$cap maç", "", ""))
        Spacer(Modifier.height(4.dp))
        Text(
            "Oran: isabetli pas, başarılı çalım ve kazanılan ikili mücadele yüzdesi.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** sayı sütunu genişliği: büyük yazı boyutunda sütun başlıkları bölünmesin diye yazıyla birlikte büyür */
@Composable
private fun statColW() = 46.dp * androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.6f)

@Composable
private fun StatHeader(cols: List<String>) {
    val w = statColW()
    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Spacer(Modifier.weight(1f))
        cols.forEach {
            Text(it, Modifier.width(w), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
private fun StatLine(label: String, values: List<String>) {
    val w = statColW()
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        values.forEach {
            Text(it, Modifier.width(w), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End, maxLines = 1)
        }
    }
}

private val GROUP_TITLES = listOf("Kaleciler", "Defans", "Orta saha", "Forvet")
/** grup başlığıyla aynıysa mevki ayrıca yazılmaz */
private val GROUP_SINGULAR = listOf("Kaleci", "Defans", "Orta saha", "Forvet")

/** Takım sayfasındaki kadro: mevkilere göre gruplar, her oyuncuda maç / gol / asist; dokununca oyuncu sayfası */
/**
 * Takım kadrosu. absences: sıradaki maçın eksikleri; her biri kadroda normalde olacağı yerde
 * (mevkisinin grubunda, aynı sırada) eksik bilgisiyle birlikte gösterilir. nextTitle: o maç ("Rakip, 5 Aralık").
 */
fun LazyListScope.squadItems(
    load: SquadLoad,
    absences: List<com.mactahmin.app.data.Absence> = emptyList(),
    nextTitle: String? = null,
    onPlayer: (PlayerInfo) -> Unit,
) {
    when (load) {
        SquadLoad.Loading -> item(key = "squad-loading") {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
        SquadLoad.Failed -> {
            // kadro gelmese de sıradaki maçın eksikleri gösterilir (hepsi ayrı listede)
            if (absences.isNotEmpty()) item(key = "squad-absent-note") { AbsenceNote(absences, nextTitle, absences) }
            item(key = "squad-failed") { InfoCard("Kadro bilgisi bulunamadı: bu takımın oyuncu verisi henüz yok ya da internet bağlantısı kesik.") }
        }
        is SquadLoad.Ready -> {
            val all = load.squad.players
            if (all.isEmpty()) {
                if (absences.isNotEmpty()) item(key = "squad-absent-note") { AbsenceNote(absences, nextTitle, absences) }
                item(key = "squad-empty") { InfoCard("Bu takımın kadro bilgisi yok.") }
                return
            }
            val current = all.filter { !it.left }
            val order = compareByDescending<PlayerInfo> { it.minutes }.thenBy { it.name }
            val absent = absences.associateBy { it.id }
            // kadroda bulunamayan eksikler (ör. kayıtsız genç oyuncu) ayrı küçük listede kalır
            val known = all.mapTo(HashSet()) { it.id }
            val stray = absences.filter { it.id !in known }
            if (current.any { it.apps > 0 }) item(key = "squad-top") { SquadHighlights(current, onPlayer) }
            if (absences.isNotEmpty()) item(key = "squad-absent-note") { AbsenceNote(absences, nextTitle, stray) }
            for (gi in 0..3) {
                val list = current.filter { it.group == gi }.sortedWith(order)
                if (list.isEmpty()) continue
                item(key = "squad-g$gi") { SquadGroup(GROUP_TITLES[gi], list, absent, onPlayer) }
            }
            val gone = all.filter { it.left }.sortedWith(order)
            if (gone.isNotEmpty()) item(key = "squad-left") { SquadGroup("Bu sezon oynayıp ayrılanlar", gone, absent, onPlayer) }
        }
    }
}

/** Kadronun öne çıkanları: en golcü, en çok asist yapan, en çok süre alan (bu sezon, bütün turnuvalar) */
@Composable
private fun SquadHighlights(players: List<PlayerInfo>, onPlayer: (PlayerInfo) -> Unit) {
    val tiles = remember(players) {
        listOfNotNull(
            players.filter { it.goals > 0 }.maxWithOrNull(compareBy<PlayerInfo> { it.goals }.thenBy { -it.minutes })?.let { Triple("En golcü", it, "${it.goals} gol") },
            players.filter { it.assists > 0 }.maxWithOrNull(compareBy<PlayerInfo> { it.assists }.thenBy { -it.minutes })?.let { Triple("En çok asist", it, "${it.assists} asist") },
            players.maxByOrNull { it.minutes }?.takeIf { it.minutes > 0 }?.let { Triple("En çok süre", it, "${it.minutes} dk") },
        )
    }
    if (tiles.isEmpty()) return
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        tiles.forEach { (label, p, value) ->
            SoftCard(Modifier.weight(1f)) {
                Column(
                    Modifier.fillMaxWidth().clickable { onPlayer(p) }.padding(horizontal = 8.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    Spacer(Modifier.height(8.dp))
                    PlayerAvatar(
                        p.photo,
                        p.no?.takeIf { it.isNotBlank() } ?: initialsOf(p.name),
                        48.dp,
                        background = MaterialTheme.colorScheme.secondaryContainer,
                        content = MaterialTheme.colorScheme.onSecondaryContainer,
                        ring = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        p.short?.takeIf { it.length < p.name.length } ?: p.name,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                    Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
private fun SquadGroup(
    title: String,
    list: List<PlayerInfo>,
    absent: Map<String, com.mactahmin.app.data.Absence>,
    onPlayer: (PlayerInfo) -> Unit,
) {
    SoftCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Column(Modifier.padding(vertical = 10.dp)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                listOf("Maç", "Gol", "Asist").forEach {
                    Text(it, Modifier.width(40.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End)
                }
            }
            list.forEach { p -> SquadRow(p, absent[p.id]) { onPlayer(p) } }
        }
    }
}

@Composable
private fun SquadRow(p: PlayerInfo, ab: com.mactahmin.app.data.Absence?, onClick: () -> Unit) {
    val abColor = ab?.let { absenceStyle(it).second }
    Row(
        Modifier.fillMaxWidth()
            .then(if (abColor != null) Modifier.background(abColor.copy(alpha = 0.07f)) else Modifier)
            .clickable(onClick = onClick)
            .then(if (abColor != null) Modifier.drawBehind { drawRect(abColor, size = androidx.compose.ui.geometry.Size(3.dp.toPx(), size.height)) } else Modifier)
            .padding(horizontal = 16.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            PlayerAvatar(
                p.photo,
                p.no?.takeIf { it.isNotBlank() } ?: initialsOf(p.name),
                36.dp,
                background = MaterialTheme.colorScheme.secondaryContainer,
                content = MaterialTheme.colorScheme.onSecondaryContainer,
                ring = abColor,
            )
            // eksik oyuncunun fotoğrafının köşesinde küçük renkli işaret
            if (abColor != null) {
                Box(
                    Modifier.align(Alignment.BottomEnd).size(13.dp)
                        .background(MaterialTheme.colorScheme.surface, androidx.compose.foundation.shape.CircleShape)
                        .padding(2.dp)
                        .background(abColor, androidx.compose.foundation.shape.CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (ab.doubtful) "?" else "!",
                        color = Color.White,
                        fontSize = 7.sp,
                        fontWeight = FontWeight.Bold,
                        lineHeight = 7.sp,
                    )
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(p.name, Modifier.weight(1f, fill = false), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (ab != null) {
                    Spacer(Modifier.width(6.dp))
                    AbsenceChip(ab)
                }
            }
            if (ab != null) AbsenceReason(ab)
            val sub = listOfNotNull(
                p.no?.takeIf { it.isNotBlank() && p.photo != null }?.let { "#$it" },
                positionLabel(p.pos)?.takeIf { it != GROUP_SINGULAR[p.group] },
                p.age?.let { "$it yaş" },
                nationTr(p.nation),
            )
            if (sub.isNotEmpty()) {
                Text(sub.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val dim = MaterialTheme.colorScheme.onSurfaceVariant
        listOf(p.apps, p.goals, p.assists).forEach { v ->
            Text(
                "$v",
                Modifier.width(40.dp),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (v > 0) FontWeight.SemiBold else FontWeight.Normal,
                color = if (v > 0) Color.Unspecified else dim.copy(alpha = 0.6f),
                textAlign = TextAlign.End,
            )
        }
    }
}

/** Kadronun başında kısa not: sıradaki maçta kaç oyuncu eksik; kadroda bulunamayanlar burada listelenir */
@Composable
private fun AbsenceNote(all: List<com.mactahmin.app.data.Absence>, nextTitle: String?, stray: List<com.mactahmin.app.data.Absence>) {
    SoftCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                "Sıradaki maç" + (nextTitle?.let { " · $it" } ?: ""),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            val counts = all.groupingBy { absenceStyle(it).first }.eachCount()
            Text(
                "${all.size} oyuncu eksik ya da şüpheli (" + listOf("Yok", "Cezalı", "Şüpheli").mapNotNull { k -> counts[k]?.let { "$it $k".lowercase(java.util.Locale.forLanguageTag("tr")) } }.joinToString(", ") +
                    "). Kadroda kendi yerlerinde işaretli.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp),
            )
            stray.forEach { ab ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(ab.name, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                        AbsenceReason(ab)
                    }
                    AbsenceChip(ab)
                }
            }
        }
    }
}

/** Ekran görüntüsü testleri için: kadro listesini doğrudan çizer */
internal object SquadPreview {
    fun LazyListScope.items(squad: com.mactahmin.app.data.Squad, absences: List<com.mactahmin.app.data.Absence>) =
        squadItems(SquadLoad.Ready(squad), absences, "Başakşehir, 5 Aralık") {}
}
