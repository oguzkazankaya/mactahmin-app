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

/**
 * API'nin İngilizce ülke adı -> (Türkçe ad, bayrak kodu). Türkçe adlar milli takımların adlarıyla aynı (veri deposundaki
 * national_names.py): uyruktan milli takım sayfasına geçilebilsin. Listede olmayanlar sistemin ülke adlarından çevrilir.
 */
private val NATION: Map<String, Pair<String, String?>> = mapOf(
    "England" to ("İngiltere" to "gbeng"), "Scotland" to ("İskoçya" to "gbsct"), "Wales" to ("Galler" to "gbwls"),
    "Northern Ireland" to ("Kuzey İrlanda" to null), "Republic of Ireland" to ("İrlanda" to "IE"), "Rep. Of Ireland" to ("İrlanda" to "IE"),
    "Ireland" to ("İrlanda" to "IE"), "Turkey" to ("Türkiye" to "TR"), "Türkiye" to ("Türkiye" to "TR"),
    "Ivory Coast" to ("Fildişi Sahili" to "CI"), "Côte d'Ivoire" to ("Fildişi Sahili" to "CI"), "Czech Republic" to ("Çekya" to "CZ"),
    "Czechia" to ("Çekya" to "CZ"), "DR Congo" to ("Demokratik Kongo" to "CD"), "Congo DR" to ("Demokratik Kongo" to "CD"),
    "Congo" to ("Kongo" to "CG"), "Bosnia-Herzegovina" to ("Bosna-Hersek" to "BA"), "Bosnia and Herzegovina" to ("Bosna-Hersek" to "BA"),
    "Bosnia & Herzegovina" to ("Bosna-Hersek" to "BA"), "Cape Verde" to ("Yeşil Burun Adaları" to "CV"),
    "Cape Verde Islands" to ("Yeşil Burun Adaları" to "CV"), "USA" to ("ABD" to "US"), "United States" to ("ABD" to "US"),
    "Kosovo" to ("Kosova" to "XK"), "Curacao" to ("Curaçao" to "CW"), "Korea Republic" to ("Güney Kore" to "KR"),
    "North Macedonia" to ("Kuzey Makedonya" to "MK"), "FYR Macedonia" to ("Kuzey Makedonya" to "MK"),
    "The Gambia" to ("Gambiya" to "GM"), "Gambia" to ("Gambiya" to "GM"), "Guinea-Bissau" to ("Gine-Bissau" to "GW"),
    "Cyprus" to ("Güney Kıbrıs" to "CY"), "Liechtenstein" to ("Lihtenştayn" to "LI"),
    "Antigua and Barbuda" to ("Antigua ve Barbuda" to "AG"), "St. Kitts and Nevis" to ("Saint Kitts ve Nevis" to "KN"),
    "Saint Kitts and Nevis" to ("Saint Kitts ve Nevis" to "KN"), "St. Vincent / Grenadines" to ("Saint Vincent ve Grenadinler" to "VC"),
    "Saint Vincent and the Grenadines" to ("Saint Vincent ve Grenadinler" to "VC"), "Trinidad and Tobago" to ("Trinidad ve Tobago" to "TT"),
    "Turks and Caicos" to ("Turks ve Caicos Adaları" to "TC"), "US Virgin Islands" to ("ABD Virjin Adaları" to "VI"),
    "Sao Tome and Principe" to ("São Tomé ve Príncipe" to "ST"), "Chinese Taipei" to ("Çin Taipei" to "TW"),
    "Macao" to ("Makao" to "MO"), "Palestine" to ("Filistin" to "PS"), "Timor-Leste" to ("Doğu Timor" to "TL"),
)
private val ISO_BY_EN: Map<String, String> by lazy {
    Locale.getISOCountries().associateBy { Locale("", it).getDisplayCountry(Locale.ENGLISH) }
}

/** Ülkenin bayrağı (emoji); İngiltere / İskoçya / Galler alt bölge bayrağıyla, bilinmiyorsa null */
fun nationFlag(en: String?): String? {
    if (en.isNullOrBlank()) return null
    val code = if (en in NATION) NATION[en]?.second else ISO_BY_EN[en]
    return flagOfCode(code)
}

/** Türkçe ülke adının (milli takım adı, " Milli Takımı" eki atılır) bayrağı, bilinmiyorsa null */
fun flagOfTr(name: String): String? {
    val tr = name.removeSuffix(" Milli Takımı")
    val code = NATION.values.firstOrNull { it.first == tr }?.let { it.second ?: return null } ?: ISO_BY_TR[tr]
    return flagOfCode(code)
}
private val ISO_BY_TR: Map<String, String> by lazy {
    Locale.getISOCountries().associateBy { Locale("", it).getDisplayCountry(TR) }
}

private fun flagOfCode(code: String?): String? {
    code ?: return null
    if (code.length == 2) return code.uppercase(Locale.ROOT).map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
    // alt bölge bayrağı: siyah bayrak + etiket harfleri + bitiş etiketi
    return String(Character.toChars(0x1F3F4)) + code.lowercase(Locale.ROOT).map { String(Character.toChars(0xE0000 + it.code)) }.joinToString("") +
        String(Character.toChars(0xE007F))
}

/** İngilizce ülke adı -> Türkçe (bilinmiyorsa olduğu gibi) */
fun nationTr(en: String?): String? {
    if (en.isNullOrBlank()) return null
    NATION[en]?.let { return it.first }
    val iso = ISO_BY_EN[en] ?: return en
    return Locale("", iso).getDisplayCountry(TR).ifBlank { en }
}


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
        item(key = "head") { PlayerHeader(p, teamName, onTeam, nationalTeamOf(engine, p.nation)) }
        item(key = "status") { PlayerStatus(engine, p) }
        item(key = "season") { SeasonCard(engine, p) }
        if (games.count { it.rating != null } >= 2) item(key = "rating") { RatingChart(engine, games) { g -> open(g) } }
        if (games.any { it.detail != null }) item(key = "detail") { DetailStatsCard(p) }
        if (games.isNotEmpty()) {
            val byComp = games.groupBy { it.compCode }
            if (byComp.size > 1) item(key = "comps") {
                ThemedSection("Turnuvalara göre") {
                  Column(Modifier.padding(horizontal = 16.dp)) {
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
            }
            item(key = "games") {
                ThemedSection("Maçlar", trailing = "${games.size}", padding = 14.dp) {
                    Column {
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
private fun PlayerHeader(p: PlayerInfo, teamName: String?, onTeam: (String) -> Unit, nationalTeam: String? = null) {
    SoftCard(Modifier.fillMaxWidth()) {
        // üst bant (takım ve teknik direktör sayfalarındaki gibi): fotoğraf, forma numarası, mevki, ad, takım
        Row(
            Modifier.fillMaxWidth().background(BrandGradient).padding(horizontal = 16.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                PlayerAvatar(
                    p.photo, initialsOf(p.name), 72.dp,
                    background = Color.White.copy(alpha = 0.16f),
                    content = Color.White,
                    ring = Color.White.copy(alpha = 0.85f),
                )
                p.no?.takeIf { it.isNotBlank() }?.let { no ->
                    Box(
                        Modifier.align(Alignment.BottomEnd).size(26.dp).background(Color.White, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(no, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = BAND_INK, maxLines = 1)
                    }
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                positionLabel(p.pos)?.let {
                    Text(
                        it.uppercase(TR),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                }
                Text(
                    p.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = Color.White,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (teamName != null) {
                    Row(
                        Modifier.padding(top = 6.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f))
                            .clickable { onTeam(teamName) }.padding(start = 6.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.size(22.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) { TeamLogo(teamName, 16.dp) }
                        Spacer(Modifier.width(6.dp))
                        TeamNameText(
                            teamName,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            suffix = if (p.left) " (ayrıldı)" else "",
                        )
                    }
                }
            }
        }
        // kimlik bilgileri: kısa kutucuklar (yaş / doğum, boy, kilo, uyruk)
        val facts = listOfNotNull(
            p.age?.let { Triple("Yaş", "$it", p.dob?.format(DateTimeFormatter.ofPattern("d MMM yyyy", TR))) },
            p.heightCm?.let { Triple("Boy", "$it cm", null) },
            p.weightKg?.let { Triple("Kilo", "$it kg", null) },
            nationTr(p.nation)?.let { Triple("Uyruk", listOfNotNull(nationFlag(p.nation), it).joinToString(" "), null) },
        )
        if (facts.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                facts.forEach { (label, value, sub) ->
                    // uyruk: milli takımı verideyse dokununca milli takım sayfası açılır
                    val link = if (label == "Uyruk") nationalTeam else null
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.weight(if (label == "Uyruk") 1.4f else 1f)
                            .then(if (link != null) Modifier.clip(RoundedCornerShape(10.dp)).clickable { onTeam(link) } else Modifier),
                    ) {
                        Column(Modifier.padding(vertical = 8.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            Text(
                                value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                color = if (link != null) MaterialTheme.colorScheme.primary else Color.Unspecified,
                            )
                            sub?.let { Text(it, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
                        }
                    }
                }
            }
        }
    }
}

/** Oyuncunun uyruğuna karşılık gelen milli takım (verideki milli maçlarda oynamışsa), yoksa null */
private fun nationalTeamOf(engine: Engine, nation: String?): String? {
    val tr = nationTr(nation) ?: return null
    return listOf(tr, "$tr Milli Takımı").firstOrNull { engine.isNationalTeam(it) }
}

/** yeşil bant üzerindeki beyaz rozetlerin yazı rengi (koyu yeşil) */
private val BAND_INK = Color(0xFF0B4D2C)

@Composable
private fun SeasonCard(engine: Engine, p: PlayerInfo) {
    ThemedSection("${seasonLabel(engine.currentSeason)} sezonu", trailing = "bütün turnuvalar") {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tile("Maç", "${p.apps}", Modifier.weight(1f))
            Tile("Dakika", "${p.minutes}", Modifier.weight(1.2f))
            if (p.isKeeper) {
                val clean = p.games.count { it.starter && it.ga == 0 && (it.minutes ?: 0) >= 60 }
                Tile("Kurtarış", "${p.games.sumOf { it.saves }}", Modifier.weight(1.2f))
                Tile("Gol yemedi", "$clean", Modifier.weight(1.3f))
            } else {
                Tile("Gol", "${p.goals}", Modifier.weight(1f), accent = p.goals > 0)
                Tile("Asist", "${p.assists}", Modifier.weight(1f), accent = p.assists > 0)
            }
        }
        if (p.apps > 0) {
            // alt satır: ilk 11 / yedek ve kartlar (kısa)
            Row(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                MiniFact("İlk 11", "${p.starts}")
                MiniFact("Yedekten", "${p.apps - p.starts}")
                if (p.yellow > 0) CardFact(ResultColors.value, p.yellow)
                if (p.red > 0) CardFact(ResultColors.loss, p.red)
            }
        }
    }
}

@Composable
private fun MiniFact(label: String, value: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(5.dp))
        Text(value, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CardFact(color: Color, n: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(9.dp).height(13.dp).background(color, RoundedCornerShape(2.dp)))
        Spacer(Modifier.width(5.dp))
        Text("$n", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun Tile(label: String, value: String, modifier: Modifier, accent: Boolean = false) {
    Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier) {
        Column(Modifier.padding(vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, color = if (accent) MaterialTheme.colorScheme.primary else Color.Unspecified)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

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
    val tipStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    ThemedSection("Maç puanı") {
      Column(Modifier.padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                form?.let { fmt1(it) } ?: "",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.width(8.dp))
            Column(Modifier.padding(bottom = 4.dp)) {
                Text("son 5 maç", style = MaterialTheme.typography.labelMedium, color = ink)
                val diff = form?.let { it - season }
                Text(
                    "sezon ort. ${fmt1(season)}" + when {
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
            // seçili maçın puanı noktanın üstünde (yer yoksa altında) etiket olarak
            games.getOrNull(sel)?.let { g ->
                val t = measurer.measure(fmt1(g.rating!!), tipStyle)
                val pw = t.size.width + 12.dp.toPx(); val ph = t.size.height + 4.dp.toPx()
                val cx = x(sel); val cy = y(g.rating!!.toFloat())
                val bx = (cx - pw / 2).coerceIn(0f, (size.width - pw).coerceAtLeast(0f))
                val by = (cy - 12.dp.toPx() - ph).let { if (it < 0f) cy + 12.dp.toPx() else it }
                drawRoundRect(line, androidx.compose.ui.geometry.Offset(bx, by), androidx.compose.ui.geometry.Size(pw, ph), androidx.compose.ui.geometry.CornerRadius(ph / 2))
                drawText(t, topLeft = androidx.compose.ui.geometry.Offset(bx + 6.dp.toPx(), by + 2.dp.toPx()))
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
                        (if (g.home) "" else "@ ") + (opp?.let { "$it  " } ?: "") + "${g.gf}-${g.ga}",
                        style = MaterialTheme.typography.bodyMedium, maxLines = 1,
                    )
                    Text(
                        g.date.format(GAME_DAY) + " · " + (g.comp?.short ?: g.compCode) + (g.minutes?.let { " · $it dk" } ?: ""),
                        style = MaterialTheme.typography.labelSmall, color = ink,
                    )
                }
            }
        }
        Text(
            "0-10 arası maç puanı · kesik çizgi: sezon ortalaması",
            style = MaterialTheme.typography.labelSmall,
            color = ink,
        )
      }
    }
}

private fun fmt1(x: Double): String = String.format(java.util.Locale.forLanguageTag("tr"), "%.1f", x)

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
            team ?: "",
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

/**
 * Sezonun ayrıntılı istatistikleri (maç maç kayıtlardan). Önce mevkiye göre birkaç öne çıkan değer (yüzdeler
 * çubukla, sayılar 90 dakikada), bütün tablo "Tüm istatistikler"e dokununca açılır.
 */
@Composable
private fun DetailStatsCard(p: PlayerInfo) {
    val gs = p.games.filter { it.detail != null }
    if (gs.isEmpty()) return
    val mins = gs.sumOf { it.minutes ?: 0 }
    fun sum(i: Int): Int? = gs.mapNotNull { it.d(i) }.takeIf { it.isNotEmpty() }?.sum()
    fun per90(v: Int?): String = if (v == null || mins < 90) "" else String.format(java.util.Locale.forLanguageTag("tr"), "%.1f", v * 90.0 / mins)
    fun pct(a: Int?, b: Int?): String = if (a == null || b == null || b == 0) "" else "%${(a * 100 + b / 2) / b}"
    fun frac(a: Int?, b: Int?): Float? = if (a == null || b == null || b < 3) null else (a.toFloat() / b).coerceIn(0f, 1f)
    val passes = sum(0); val acc = sum(2)
    val duels = sum(6); val won = sum(7)
    val drb = sum(8); val drbOk = sum(9)
    var all by androidx.compose.runtime.saveable.rememberSaveable(p.id) { androidx.compose.runtime.mutableStateOf(false) }
    ThemedSection("Öne çıkanlar", trailing = "${gs.size} maç") {
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // yüzdeler: çubuk
            val bars = buildList {
                frac(acc, passes)?.let { add(Triple("İsabetli pas", it, "$acc / $passes")) }
                if (p.isKeeper) {
                    val saves = p.games.sumOf { it.saves }; val conc = p.games.sumOf { it.conceded }
                    frac(saves, saves + conc)?.let { add(Triple("Kurtarış oranı", it, "$saves / ${saves + conc}")) }
                } else {
                    frac(drbOk, drb)?.let { add(Triple("Başarılı çalım", it, "$drbOk / $drb")) }
                }
                frac(won, duels)?.let { add(Triple("Kazanılan ikili", it, "$won / $duels")) }
            }
            bars.forEach { (label, f, detail) -> PercentBar(label, f, detail) }
            // 90 dakikada: kutucuk
            if (!p.isKeeper && mins >= 90) {
                val shots = p.games.sumOf { it.shots }
                val tiles = listOfNotNull(
                    sum(1)?.let { "Kilit pas" to per90(it) },
                    listOfNotNull(sum(3), sum(5)).takeIf { it.isNotEmpty() }?.sum()?.let { "Top kazanma" to per90(it) },
                    ("Şut" to per90(shots)).takeIf { shots > 0 },
                )
                if (tiles.isNotEmpty()) {
                    Column {
                        Text("90 dakikada", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            tiles.forEach { (label, v) -> Tile(label, v, Modifier.weight(1f)) }
                        }
                    }
                }
            }
            // bütün tablo istenince
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { all = !all }.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (all) "Daha az göster" else "Tüm istatistikler",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
                ExpandChevron(!all, tint = MaterialTheme.colorScheme.primary)
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = all,
                enter = androidx.compose.animation.expandVertically(Motion.softSpring()) + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.shrinkVertically(Motion.softSpring()) + androidx.compose.animation.fadeOut(),
            ) {
                Column {
                    StatHeader(listOf("Toplam", "90 dk", "Oran"))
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
                }
            }
        }
    }
}

/** Yüzde çubuğu: solda ad, sağda yüzde; altında ince çubuk (marka yeşili) ve küçük "a / b" */
@Composable
private fun PercentBar(label: String, f: Float, detail: String) {
    Column {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(detail, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            Spacer(Modifier.width(8.dp))
            Text("%${kotlin.math.round(f * 100).toInt()}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1)
        }
        Spacer(Modifier.height(5.dp))
        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f))) {
            Box(Modifier.fillMaxWidth(f.coerceAtLeast(0.02f)).fillMaxHeight().clip(RoundedCornerShape(3.dp)).background(MaterialTheme.colorScheme.primary))
        }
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
 * (mevkisinin grubunda, aynı sırada) eksik bilgisiyle birlikte gösterilir (ayrı "Sıradaki maç" kartı yok).
 */
fun LazyListScope.squadItems(
    load: SquadLoad,
    absences: List<com.mactahmin.app.data.Absence> = emptyList(),
    onPlayer: (PlayerInfo) -> Unit,
) {
    when (load) {
        SquadLoad.Loading -> item(key = "squad-loading") {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        }
        SquadLoad.Failed -> {
            item(key = "squad-failed") { InfoCard("Kadro bilgisi bulunamadı: bu takımın oyuncu verisi henüz yok ya da internet bağlantısı kesik.") }
        }
        is SquadLoad.Ready -> {
            val all = load.squad.players
            if (all.isEmpty()) {
                item(key = "squad-empty") { InfoCard("Bu takımın kadro bilgisi yok.") }
                return
            }
            val current = all.filter { !it.left }
            val order = compareByDescending<PlayerInfo> { it.minutes }.thenBy { it.name }
            val absent = absences.associateBy { it.id }
            if (current.any { it.apps > 0 }) item(key = "squad-top") { SquadHighlights(current, onPlayer) }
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

/** Ekran görüntüsü testleri için: kadro listesini doğrudan çizer */
internal object SquadPreview {
    fun LazyListScope.items(squad: com.mactahmin.app.data.Squad, absences: List<com.mactahmin.app.data.Absence>) =
        squadItems(SquadLoad.Ready(squad), absences) {}
}
