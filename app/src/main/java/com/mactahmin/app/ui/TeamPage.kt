package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.sp
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.filled.Star
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.Match
import com.mactahmin.app.core.Names
import com.mactahmin.app.core.Stages
import com.mactahmin.app.core.TeamStats
import com.mactahmin.app.core.LeagueStats
import kotlin.math.roundToInt

private val LIVE_RED_T = Color(0xFFE53935)

/** "2627" -> "2026/27" */
fun seasonLabel(code: String): String = "20${code.take(2)}/${code.takeLast(2)}"

/**
 * Takım sayfası: seçili sezonun bütün maçları tek liste hâlinde (oynanmışlar skoruyla, devam eden maç
 * canlı skoruyla, oynanacaklar saatiyle). Sezon sağ üstten seçilir.
 */
@Composable
fun TeamPage(
    engine: Engine,
    team: String,
    season: String,
    live: Map<String, LiveScore>,
    /** favori takım mı (maçları favorilere kendiliğinden eklenir, bildirimleri hep açık); null ise düğme gösterilmez */
    followed: Boolean? = null,
    onFollow: () -> Unit = {},
    /** takımın tribünü (null ise kart gösterilmez) */
    onTribune: (() -> Unit)? = null,
    /** kadrodan oyuncu seçildi: (oyuncu, takım kimliği) */
    onPlayer: (com.mactahmin.app.data.PlayerInfo, String) -> Unit = { _, _ -> },
    /** açılışta gösterilen sekme (0 maçlar, 1 kadro) */
    initialTab: Int = 0,
    /** arşiv sezonunun maçları (uygulamanın açılışta okumadığı eski sezonlar; indirilemezse null) */
    loadArchive: suspend (String) -> List<Match>? = { null },
    /** güncel teknik direktör (bu sezonun son maçındaki) */
    loadCoach: suspend () -> String? = { null },
    onMatch: (Match) -> Unit,
) {
    val archived = remember(engine, season) { season !in com.mactahmin.app.core.DataAssembler.plan(engine.today).seasons }
    // arşiv sezonu istenince indirilir: null yükleniyor, boş liste alınamadı ya da maç yok
    var archiveFailed by remember(team, season) { mutableStateOf(false) }
    val archiveMatches by androidx.compose.runtime.produceState<List<Match>?>(null, team, season) {
        if (archived) value = loadArchive(season) ?: emptyList<Match>().also { archiveFailed = true }
    }
    val matches = if (archived) archiveMatches.orEmpty() else remember(engine, team, season) { engine.teamSeasonMatches(team, season) }
    val isCurrent = season == engine.currentSeason
    val league = remember(engine, team) { engine.teamLeague(team) }
    // kadro sekmesi: oyuncu verisi yalnızca güncel sezon için var
    val teamId = engine.data.teamInfo[team]?.id
    // milli takımın kadro verisi yok (oyuncu verisi kulüplerden)
    val national = remember(engine, team) { engine.isNationalTeam(team) }
    val hasSquad = isCurrent && teamId != null && !national
    var tab by androidx.compose.runtime.saveable.rememberSaveable(team, season) { mutableStateOf(initialTab) }
    val squad = if (hasSquad && tab == 1) rememberSquad(season, teamId).value else null
    val teamApi = engine.data.teamInfo[team]?.let { it.apiId ?: it.id?.toIntOrNull() }
    val appCtx = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val nextAbsences by androidx.compose.runtime.produceState<Pair<com.mactahmin.app.data.MatchExtra, List<com.mactahmin.app.data.Absence>>?>(null, team, hasSquad && tab == 1) {
        if (hasSquad && tab == 1 && teamApi != null) value = runCatching {
            com.mactahmin.app.data.MatchData.nextAbsences(appCtx, season, teamApi, engine.today)
        }.getOrNull()
    }

    // oynanmış (veri ya da canlı sonuç) maçlar
    fun scoreOf(m: Match): Pair<Int, Int>? = when {
        m.played -> m.homeGoals!! to m.awayGoals!!
        live[m.key]?.state == "post" -> live[m.key]!!.home?.let { h -> live[m.key]!!.away?.let { a -> h to a } }
        else -> null
    }
    val done = matches.mapNotNull { m -> scoreOf(m)?.let { m to it } }

    val listState = rememberLazyListState()
    // turnuvalara göre bölümler (ana sayfadaki gibi): önce lig, sonra Avrupa kupaları
    val groups = remember(matches) { matches.groupBy { it.comp }.toSortedMap(compareBy { it.ordinal }) }
    var closed by remember(team, season) { mutableStateOf(emptySet<com.mactahmin.app.core.Competition>()) }
    // süzgeç: null = bütün turnuvalar tarih sırasıyla tek listede (kupa maçları lig maçlarının arasında görünür)
    var only by rememberSaveable(team, season) { mutableStateOf<String?>(null) }
    val onlyComp = groups.keys.firstOrNull { it.code == only }
    // lig sıralaması grafiği (İstatistik sekmesi): yalnızca bu sezon
    val rankData = remember(engine, team, isCurrent) {
        engine.teamLeague(team)?.takeIf { isCurrent }?.let { lg ->
            val pts = engine.rankHistory(lg)[team].orEmpty()
            val table = engine.standings(lg)
            if (pts.size < 2) null else RankData(lg, pts, table.size, table.indexOfFirst { it.team == team } + 1)
        }
    }
    // sayfa her zaman en üstten (takım özeti) açılır
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        item(key = "summary") {
            SoftCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                // üst bant (teknik direktör profilindeki gibi): logo, ad, lig ve sıra, favori yıldızı, reytingler
                Column(Modifier.fillMaxWidth().background(BrandGradient).padding(horizontal = 16.dp, vertical = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(60.dp).clip(androidx.compose.foundation.shape.CircleShape).background(Color.White.copy(alpha = 0.94f)),
                            contentAlignment = Alignment.Center,
                        ) { TeamLogo(team, 42.dp) }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            val rank = if (isCurrent) league?.let { c -> engine.standings(c).indexOfFirst { it.team == team }.takeIf { it >= 0 }?.plus(1) } else null
                            val over = if (national) "Milli takım"
                            else listOfNotNull(league?.title?.substringBefore(" ("), rank?.let { "$it. sırada" }).joinToString(" · ")
                            if (over.isNotEmpty()) {
                                Text(
                                    over.uppercase(java.util.Locale.forLanguageTag("tr")),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp,
                                    color = Color.White.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            TeamNameText(team, style = TeamType.hero, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, preferFull = true)
                            // güncel teknik direktör: takım adının altında küçük yazı; dokununca profili açılır
                            if (isCurrent) {
                                val coach by androidx.compose.runtime.produceState<String?>(null, team) { value = loadCoach() }
                                val openCoach = LocalOpenCoach.current
                                coach?.let { c ->
                                    Text(
                                        androidx.compose.ui.text.buildAnnotatedString {
                                            withStyle(androidx.compose.ui.text.SpanStyle(color = Color.White.copy(alpha = 0.72f))) { append("Teknik direktör  ") }
                                            withStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.SemiBold)) { append(c) }
                                        },
                                        Modifier
                                            .padding(top = 2.dp)
                                            .then(if (openCoach != null) Modifier.clickable { openCoach(c, team) } else Modifier),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        if (followed != null) {
                            // favori: yalnızca yıldız (favori takımken dolu sarı)
                            Spacer(Modifier.width(8.dp))
                            Box(
                                Modifier
                                    .size(44.dp)
                                    .clip(androidx.compose.foundation.shape.CircleShape)
                                    .background(Color.White.copy(alpha = if (followed) 0.24f else 0.14f))
                                    .clickable(onClick = onFollow)
                                    .semantics { contentDescription = if (followed) "Favori takımlarımdan çıkar" else "Favorilerime ekle" },
                                contentAlignment = Alignment.Center,
                            ) {
                                androidx.compose.material3.Icon(
                                    androidx.compose.material.icons.Icons.Filled.Star,
                                    contentDescription = null,
                                    tint = if (followed) Color(0xFFFFC107) else Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(24.dp),
                                )
                            }
                        }
                    }
                    val ratings = if (!isCurrent) emptyList() else listOfNotNull(
                        engine.leagueRating(team)?.let { "Lig" to it.roundToInt() },
                        if (engine.euroElo.has(team)) "Avrupa" to engine.euroElo[team].roundToInt() else null,
                        if (engine.cupElo.has(team)) "Kupa" to engine.cupElo[team].roundToInt() else null,
                        if (national && engine.nationalElo.has(team)) "Milli" to engine.nationalElo[team].roundToInt() else null,
                    )
                    if (ratings.isNotEmpty()) {
                        Spacer(Modifier.height(12.dp))
                        // reytingler: üstte "REYTİNG" başlığı, altında yarışma türüne göre kutucuklar
                        Text(
                            "REYTİNG",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            color = Color.White.copy(alpha = 0.72f),
                        )
                        Spacer(Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ratings.forEach { (label, v) ->
                                Column(
                                    Modifier.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.14f)).padding(horizontal = 10.dp, vertical = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                ) {
                                    Text("$v", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                                    Text(label, style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = Color.White.copy(alpha = 0.75f), maxLines = 1)
                                }
                            }
                        }
                    }
                }
                Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp)) {
                    if (followed == true) {
                        Text(
                            "Maçları Favorilerim'e kendiliğinden eklenir; ilk 11, gol, kırmızı kart, kaçan penaltı ve sonuç bildirimleri hep açık.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(bottom = 4.dp),
                        )
                    }
                    var w = 0; var d = 0; var l = 0; var gf = 0; var ga = 0
                    for ((m, sc) in done) {
                        val home = m.home == team
                        val f = if (home) sc.first else sc.second
                        val a = if (home) sc.second else sc.first
                        gf += f; ga += a
                        when {
                            f > a -> w++
                            f == a -> d++
                            else -> l++
                        }
                    }
                    // bölüm başlığı: renkli çizgi + büyük harf
                    Row(Modifier.padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.width(18.dp).height(3.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "${seasonLabel(season)} SEZONU · BÜTÜN TURNUVALAR",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.2.sp,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 2,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TeamStat("Maç", "${done.size}", Modifier.weight(1f))
                        TeamStat("G", "$w", Modifier.weight(1f))
                        TeamStat("B", "$d", Modifier.weight(1f))
                        TeamStat("M", "$l", Modifier.weight(1f))
                        TeamStat("Attı-Yedi", "$gf-$ga", Modifier.weight(1.5f))
                    }
                    if (done.isNotEmpty()) {
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Son 5", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(8.dp))
                            FormRow(done.takeLast(5).reversed().map { (m, sc) -> resultOf(m, team, sc) })
                        }
                    }
                }
            }
        }
        // takım tribünü (forumda takıma özel sohbet)
        onTribune?.let { open -> item(key = "tribun") { TribuneEntry(team, open, Modifier.padding(bottom = 10.dp)) } }
        // sekmeler: Maçlar, Kadro (güncel sezon kulüp takımı), İstatistik (oynanmış maç varsa)
        val hasStats = done.isNotEmpty()
        // seçili sekme bu sezonda / takımda yoksa (kadrosuz sezon, oynanmış maçı olmayan sezon) Maçlar seçili görünür
        val shown = when {
            tab == 1 && !hasSquad -> 0
            tab == 2 && !hasStats -> 0
            else -> tab
        }
        if (hasSquad || hasStats) item(key = "tabs") {
            Row(Modifier.padding(start = 2.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftChip("Maçlar", { tab = 0 }, selected = shown == 0)
                if (hasSquad) SoftChip("Kadro", { tab = 1 }, selected = shown == 1)
                if (hasStats) SoftChip("İstatistik", { tab = 2 }, selected = shown == 2)
            }
        }
        if (squad != null) {
            // sıradaki maçta sakat / cezalı / şüpheli oyuncular: kadroda kendi yerlerinde işaretlenir
            val next = nextAbsences?.takeIf { it.second.isNotEmpty() }
            squadItems(squad, next?.second.orEmpty()) { p -> onPlayer(p, teamId!!) }
            return@LazyColumn
        }
        // turnuva seçici: tek düğme, dokununca açılan listeden Tümü ya da bir turnuva
        val compChip: (@Composable () -> Unit)? = if (groups.size <= 1) null else { {
            var open by remember { mutableStateOf(false) }
            Box(Modifier.padding(bottom = 4.dp, top = 4.dp)) {
                SoftChip(
                    onlyComp?.let { "${it.title.removePrefix("UEFA ")} (${groups[it]?.size ?: 0})" } ?: "Tümü (${matches.size})",
                    { open = true },
                    leading = onlyComp?.let { c -> { CompLogo(c, 18.dp) } },
                    trailing = { Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(20.dp)) },
                    description = "Turnuva seç",
                )
                androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("Tümü (${matches.size})", fontWeight = if (onlyComp == null) FontWeight.Bold else null) },
                        onClick = { only = null; open = false },
                    )
                    groups.forEach { (c, l) ->
                        androidx.compose.material3.DropdownMenuItem(
                            leadingIcon = { CompLogo(c, 22.dp) },
                            text = { Text("${c.title.removePrefix("UEFA ")} (${l.size})", fontWeight = if (onlyComp == c) FontWeight.Bold else null) },
                            onClick = { only = c.code; open = false },
                        )
                    }
                }
            }
        } }
        if (tab == 2 && hasStats) {
            // takımın sezon istatistikleri (turnuva seçiciyle tek turnuvaya daraltılır)
            if (compChip != null) item(key = "sfilter") { compChip() }
            val sel = done.filter { onlyComp == null || it.first.comp == onlyComp }
            val st = TeamStats.compute(team, sel)
            val rank = rankData?.takeIf { onlyComp == null || onlyComp == it.comp }
            if (st != null) teamStatsItems(team, st, live, onMatch, rank, done)
            else item(key = "snone") { InfoCard("Bu turnuvada henüz oynanmış maç yok.") }
            return@LazyColumn
        }
        item(key = "title") {
            Text(
                "${seasonLabel(season)} · ${matches.size} maç (${done.size} oynandı, ${matches.size - done.size} kaldı)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
            )
        }
        if (archived && archiveMatches == null) {
            item(key = "loading") { InfoCard("Arşivden yükleniyor…") }
        } else if (matches.isEmpty()) {
            item(key = "empty") {
                InfoCard(if (archiveFailed) "Arşiv indirilemedi (internet bağlantısını kontrol et)." else "Bu sezon için kayıtlı maç yok.")
            }
        }
        if (compChip != null) {
            item(key = "filter") { compChip() }
        }
        // Tümü: her turnuva / lig kendi başlığıyla alt alta; seçiliyse yalnızca o turnuva
        groups.filterKeys { onlyComp == null || it == onlyComp }.forEach { (comp, list) ->
            val isClosed = comp in closed
            val played = list.count { scoreOf(it) != null }
            item(key = "h${comp.code}") {
                Surface(
                    onClick = { closed = if (isClosed) closed - comp else closed + comp },
                    shape = if (isClosed) RoundedCornerShape(12.dp) else RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                    color = if (comp.domestic) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = if (comp.domestic) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                        // Avrupa kupası: logo + ad; ülke yarışması: "bayrak Ülke - logo Lig"; sayılar alt satırda (başlık kısalmasın)
                        if (comp.country == null) {
                            CompLogo(comp, 20.dp)
                            if (com.mactahmin.app.data.MediaSwitch.logos) Spacer(Modifier.width(6.dp))
                        }
                        Column(Modifier.weight(1f)) {
                            CompTitle(comp, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${list.size} maç · $played oynandı",
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                            )
                        }
                        Spacer(Modifier.width(6.dp))
                        ExpandChevron(isClosed)
                    }
                }
            }
            if (!isClosed) {
                itemsIndexed(list, key = { _, m -> m.key }) { i, m ->
                    val shape = if (i == list.lastIndex) RoundedCornerShape(bottomStart = 12.dp, bottomEnd = 12.dp) else RoundedCornerShape(0.dp)
                    Surface(shape = shape, color = MaterialTheme.colorScheme.surfaceContainer) {
                        Column {
                            if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 12.dp))
                            SeasonRow(m, team, live[m.key]) { onMatch(m) }
                        }
                    }
                }
            }
        }
    }
}

private fun resultOf(m: Match, team: String, sc: Pair<Int, Int>): Char {
    val home = m.home == team
    val f = if (home) sc.first else sc.second
    val a = if (home) sc.second else sc.first
    return if (f > a) 'G' else if (f == a) 'B' else 'M'
}

@Composable
internal fun TeamStat(label: String, value: String, modifier: Modifier) {
    Surface(shape = RoundedCornerShape(8.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = modifier) {
        Column(Modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}

/** Kupa maçlarında kısa tur adı (lig maçlarında null; turnuva bölüm başlığında yazar) */
private fun shortStage(m: Match): String? = when (val st = m.cup?.stage) {
    null, "" -> null
    "league-phase" -> "Lig A."
    "preliminary-round" -> "Ön T."
    "qualifying-round" -> "Eleme"
    "first-round" -> "1. Tur"
    "second-round" -> "2. Tur"
    "third-round" -> "3. Tur"
    "fourth-round" -> "4. Tur"
    "fifth-round" -> "5. Tur"
    "sixth-round" -> "6. Tur"
    "seventh-round" -> "7. Tur"
    "eighth-round" -> "8. Tur"
    "round-of-64" -> "Son 64"
    "round-of-32" -> "Son 32"
    "knockout-round-playoffs" -> "PO"
    "round-of-16" -> "Son 16"
    "quarterfinals" -> "ÇF"
    "semifinals" -> "YF"
    "final" -> "Final"
    else -> Stages.label(st)
}

private val SHORT_DATE = java.time.format.DateTimeFormatter.ofPattern("dd.MM", TR)

/** Sezon listesindeki kompakt maç satırı: tarih + turnuva, ev - deplasman, skor (canlıda kırmızı) ya da saat, G/B/M */
@Composable
internal fun SeasonRow(m: Match, team: String, live: LiveScore?, showComp: Boolean = false, onClick: () -> Unit) {
    val isLive = !m.played && live?.state == "in"
    val liveDone = !m.played && live?.state == "post"
    val sc: Pair<Int, Int>? = when {
        m.played -> m.homeGoals!! to m.awayGoals!!
        (isLive || liveDone) && live!!.home != null && live.away != null -> live.home!! to live.away!!
        else -> null
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // tarih sütunu yazı boyutuyla genişler (büyük yazıda tarih takım adına yapışmasın)
        val fs = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.6f)
        Column(Modifier.width((40f * fs).dp).padding(end = 4.dp)) {
            Text(m.kickoff.format(SHORT_DATE), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold)
            if (showComp) {
                // bütün turnuvalar listesinde kupa maçı: kupanın logosu + kısa adı (ŞL, TK…)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CupLogo(m.comp, 12.dp)
                    Spacer(Modifier.width(2.dp))
                    Text(m.comp.short, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.tertiary, maxLines = 1, softWrap = false)
                }
            } else shortStage(m)?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        TeamNameText(
            m.home,
            Modifier.weight(1f),
            style = TeamType.compact,
            fontWeight = if (m.home == team) TeamType.emphasis else FontWeight.Normal,
            textAlign = TextAlign.End,
        )
        Spacer(Modifier.width(4.dp))
        TeamLogo(m.home, 14.dp)
        Column(Modifier.width((50f * fs).dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                when {
                    sc != null -> "${sc.first}-${sc.second}"
                    else -> kickoffTime(m)
                },
                // saat de skorla aynı boyutta (gelecek maçlar küçük görünmesin)
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                softWrap = false,
                fontWeight = if (sc != null) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    isLive -> LIVE_RED_T
                    sc == null -> MaterialTheme.colorScheme.onSurfaceVariant
                    else -> Color.Unspecified
                },
            )
            if (isLive) Text(live!!.clock, style = MaterialTheme.typography.labelSmall, color = LIVE_RED_T, fontWeight = FontWeight.Bold)
        }
        TeamLogo(m.away, 14.dp)
        Spacer(Modifier.width(4.dp))
        TeamNameText(
            m.away,
            Modifier.weight(1f),
            style = TeamType.compact,
            fontWeight = if (m.away == team) TeamType.emphasis else FontWeight.Normal,
        )
        // rozet yokken de aynı yükseklik: oynanmış ve oynanacak maç satırları eşit
        Box(Modifier.width(22.dp).height(17.dp), contentAlignment = Alignment.CenterEnd) {
            if (sc != null && !isLive) FormBadge(resultOf(m, team, sc), 17.dp)
        }
    }
}



/** Takım sayfasının "İstatistik" sekmesi (site `team.js` statsHtml): sezon dökümü, maç başına, seriler, öne çıkan maçlar */
private fun androidx.compose.foundation.lazy.LazyListScope.teamStatsItems(
    team: String,
    st: TeamStats.Result,
    live: Map<String, LiveScore>,
    onMatch: (Match) -> Unit,
    rank: RankData? = null,
    done: List<Pair<Match, Pair<Int, Int>>> = emptyList(),
) {
    if (rank != null) item(key = "st_rank") {
        val byDate = remember(done, rank) { done.map { it.first }.filter { it.comp == rank.comp }.associateBy { it.date } }
        RankChart(rank) { d -> byDate[d]?.let { m -> { SeasonRow(m, team, live[m.key], showComp = false) { onMatch(m) } } } }
    }
    item(key = "st_rec") {
        ThemedSection("Sezon dökümü", Modifier.padding(bottom = 10.dp), trailing = "${st.all.games} maç", padding = 14.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                RecordLine(null, null)
                RecordLine("Toplam", st.all, bold = true)
                if (st.home.games > 0) RecordLine("İç saha", st.home)
                if (st.away.games > 0) RecordLine("Deplasman", st.away)
                Spacer(Modifier.height(10.dp))
                val g = st.all.games
                ShareRow("Gol yemeden biten maçlar", st.cleanSheets, g)
                ShareRow("Gol atamadan biten maçlar", st.failedToScore, g)
                ShareRow("İki takımın da gol attığı maçlar", st.bothScored, g)
                ShareRow("3 ve üzeri gollü maçlar", st.threePlus, g)
            }
        }
    }
    item(key = "st_avg") {
        ThemedSection("Maç başına", Modifier.padding(bottom = 10.dp), padding = 14.dp) {
            Column(Modifier.padding(horizontal = 16.dp)) {
                Row(Modifier.padding(bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    TeamLogo(team, 16.dp)
                    Spacer(Modifier.width(6.dp))
                    TeamNameText(team, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.width(8.dp))
                    Text("Rakipler", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
                st.averages.forEach { AvgLine(it) }
            }
        }
    }
    st.halves?.let { hv ->
        item(key = "st_half") {
            ThemedSection("Yarılar", Modifier.padding(bottom = 10.dp), padding = 14.dp,
                trailing = if (hv.games < st.all.games) "${hv.games} maç" else null) {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    HalfLine(null, null, null)
                    HalfLine("Attığı gol", hv.firstFor, hv.secondFor)
                    HalfLine("Yediği gol", hv.firstAgainst, hv.secondAgainst)
                    Spacer(Modifier.height(6.dp))
                    listOf(
                        "İlk yarıyı önde kapattığı maçlar" to hv.ledAtHalf,
                        "Önde kapatıp kazanamadığı maçlar" to hv.ledNotWon,
                        "İlk yarıda geride olup kazandığı maçlar" to hv.comebacks,
                    ).forEach { (label, n) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                            Spacer(Modifier.width(8.dp))
                            Text("$n maç", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                        }
                    }
                }
            }
        }
    }
    val runs = buildList {
        val unbDup = st.winRun >= 2 && st.winRun == st.unbeaten
        if (st.unbeaten >= 2 && !unbDup) add("Süren yenilmezlik serisi" to st.unbeaten)
        if (st.winRun >= 2) add("Süren galibiyet serisi" to st.winRun)
        if (st.longestWin >= 2 && st.longestWin != st.winRun) add("Sezonun en uzun galibiyet serisi" to st.longestWin)
    }
    if (runs.isNotEmpty() || st.notable.isNotEmpty()) item(key = "st_more") {
        ThemedSection("Seriler ve öne çıkanlar", Modifier.padding(bottom = 10.dp), padding = 14.dp) {
            runs.forEachIndexed { i, (label, n) ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                    Spacer(Modifier.width(8.dp))
                    Text("$n maç", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, maxLines = 1)
                }
            }
            st.notable.forEach { nt ->
                Text(
                    nt.label,
                    Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 2.dp),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Box(Modifier.padding(horizontal = 6.dp)) {
                    SeasonRow(nt.match, team, live[nt.match.key], showComp = !nt.match.comp.domestic) { onMatch(nt.match) }
                }
            }
        }
    }
}

/** Yarılar satırı: başlık, ilk yarı, ikinci yarı ([label] null ise sütun başlıkları) */
@Composable
private fun HalfLine(label: String?, first: Int?, second: Int?) {
    val head = label == null
    val style = if (head) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium
    val color = if (head) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified
    val fs = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    Row(Modifier.fillMaxWidth().padding(vertical = if (head) 2.dp else 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label.orEmpty(), Modifier.weight(1f), style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        listOf(if (head) "İlk yarı" else "$first", if (head) "İkinci yarı" else "$second").forEach { c ->
            Text(c, Modifier.width((84 * fs).dp), style = style, color = color, fontWeight = if (head) FontWeight.SemiBold else FontWeight.Bold,
                textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
        }
    }
}

/** Döküm satırı: başlık, O G B M, gol ("atılan-yenilen"); [r] null ise sütun başlıkları */
@Composable
private fun RecordLine(label: String?, r: TeamStats.Record?, bold: Boolean = false) {
    val head = r == null
    val style = if (head) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodyMedium
    val color = if (head) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified
    val w = if (bold) FontWeight.Bold else if (head) FontWeight.SemiBold else FontWeight.Normal
    val fs = androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.5f)
    Row(Modifier.fillMaxWidth().padding(vertical = if (head) 2.dp else 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label.orEmpty(), Modifier.weight(1f), style = style, fontWeight = w, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
        val cells = if (r == null) listOf("O", "G", "B", "M", "Gol") else listOf("${r.games}", "${r.won}", "${r.drawn}", "${r.lost}", "${r.gf}-${r.ga}")
        cells.forEachIndexed { i, c ->
            Text(c, Modifier.width(((if (i == 4) 52 else 30) * fs).dp), style = style, fontWeight = w, color = color,
                textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
        }
    }
}

/** Maç başına karşılaştırma: takımın değeri solda, rakiplerinki sağda, ortada başlık ve oran çubuğu */
@Composable
private fun AvgLine(a: TeamStats.Avg) = CompareLine(LeagueStats.dec(a.own), a.label, LeagueStats.dec(a.opp), a.own, a.opp)

/**
 * İki tarafı karşılaştıran satır (takım istatistikleri, maç sayfasındaki "Bu sezon" kartı): sol değer marka renginde,
 * sağ değer üçüncül renkte, ortada başlık; [lv] / [rv] verilirse altında oran çubuğu.
 */
@Composable
internal fun CompareLine(left: String, label: String, right: String, lv: Double?, rv: Double?) {
    val primary = MaterialTheme.colorScheme.primary
    val other = MaterialTheme.colorScheme.tertiary
    Column(Modifier.padding(vertical = 5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(left, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = primary, maxLines = 1)
            Text(label, Modifier.weight(1f).padding(horizontal = 6.dp), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(right, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = other, maxLines = 1)
        }
        if (lv != null && rv != null) {
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(50)).background(primary.copy(alpha = 0.12f)),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                // ağırlık hiçbir zaman 0 olmaz: sıfır olan parça çizilmez
                if (lv > 0) Box(Modifier.weight(lv.toFloat()).height(5.dp).background(primary))
                if (rv > 0) Box(Modifier.weight(rv.toFloat()).height(5.dp).background(other))
            }
        }
    }
}

/** Takımın bu sezonki lig sırası ([Engine.rankHistory]); [now] puan durumundaki şu anki sıra */
internal class RankData(val comp: com.mactahmin.app.core.Competition, val points: List<LeagueStats.RankPoint>, val teams: Int, val now: Int)

/**
 * "Lig sıralaması": oynadığı her lig maçından sonraki sıra (1. üstte). Dokunulan noktanın maçı altında satır olarak
 * ([row]); seçili noktanın sırası noktanın üstünde etiket (oyuncu sayfasındaki maç puanı grafiğiyle aynı düzen).
 */
@Composable
private fun RankChart(rank: RankData, row: (java.time.LocalDate) -> (@Composable () -> Unit)?) {
    val pts = rank.points
    var sel by remember(pts) { androidx.compose.runtime.mutableIntStateOf(pts.lastIndex) }
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val surface = MaterialTheme.colorScheme.surface
    val ink = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = MaterialTheme.typography.labelSmall
    val tipStyle = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val n = maxOf(rank.teams, pts.maxOf { it.rank })
    // ızgara: 1., her 5. sıra ve son sıra (son sıraya çok yakın 5'in katı atlanır)
    val ticks = remember(n) { (listOf(1) + (5 until n step 5).filter { n - it >= 4 } + n).distinct() }
    ThemedSection("Lig sıralaması", Modifier.padding(bottom = 10.dp), padding = 14.dp,
        trailing = rank.now.takeIf { it > 0 }?.let { "Şu an $it." }) {
        Column(Modifier.padding(horizontal = 16.dp)) {
            androidx.compose.foundation.Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .semantics { contentDescription = "Lig sıralaması grafiği: ${pts.size} maç, şu an ${rank.now}. sırada" }
                    .pointerInput(pts) {
                        detectTapGestures { pos ->
                            val left = 28.dp.toPx(); val w = size.width - left - 8.dp.toPx()
                            if (pts.size > 1) sel = kotlin.math.round((pos.x - left) / (w / (pts.size - 1))).toInt().coerceIn(0, pts.lastIndex)
                        }
                    },
            ) {
                val left = 28.dp.toPx(); val right = 8.dp.toPx(); val top = 10.dp.toPx(); val bottom = 10.dp.toPx()
                val w = size.width - left - right; val h = size.height - top - bottom
                fun y(r: Int) = top + if (n <= 1) h / 2 else h * (r - 1) / (n - 1)
                fun x(i: Int) = left + if (pts.size == 1) w / 2 else w * i / (pts.size - 1)
                for (t in ticks) {
                    val yy = y(t)
                    drawLine(grid.copy(alpha = 0.6f), androidx.compose.ui.geometry.Offset(left, yy), androidx.compose.ui.geometry.Offset(size.width - right, yy), 1.dp.toPx())
                    val tl = measurer.measure("$t.", labelStyle.copy(color = ink))
                    drawText(tl, topLeft = androidx.compose.ui.geometry.Offset(left - tl.size.width - 6.dp.toPx(), yy - tl.size.height / 2))
                }
                if (sel in pts.indices) drawLine(grid, androidx.compose.ui.geometry.Offset(x(sel), top), androidx.compose.ui.geometry.Offset(x(sel), top + h), 1.dp.toPx())
                val path = androidx.compose.ui.graphics.Path()
                pts.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(i), y(p.rank)) else path.lineTo(x(i), y(p.rank)) }
                drawPath(path, line, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
                pts.forEachIndexed { i, p ->
                    val c = androidx.compose.ui.geometry.Offset(x(i), y(p.rank))
                    val r = (if (i == sel) 6.dp else 4.dp).toPx()
                    drawCircle(surface, r + 2.dp.toPx(), c)
                    drawCircle(line, r, c)
                }
                pts.getOrNull(sel)?.let { p ->
                    val t = measurer.measure("${p.rank}.", tipStyle)
                    val pw = t.size.width + 12.dp.toPx(); val ph = t.size.height + 4.dp.toPx()
                    val cx = x(sel); val cy = y(p.rank)
                    val bx = (cx - pw / 2).coerceIn(0f, (size.width - pw).coerceAtLeast(0f))
                    val by = (cy - 12.dp.toPx() - ph).let { if (it < 0f) cy + 12.dp.toPx() else it }
                    drawRoundRect(line, androidx.compose.ui.geometry.Offset(bx, by), androidx.compose.ui.geometry.Size(pw, ph), androidx.compose.ui.geometry.CornerRadius(ph / 2))
                    drawText(t, topLeft = androidx.compose.ui.geometry.Offset(bx + 6.dp.toPx(), by + 2.dp.toPx()))
                }
            }
            Text(
                "Her lig maçından sonraki sıra · ${rank.teams} takım",
                Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.labelSmall,
                color = ink,
            )
        }
        pts.getOrNull(sel)?.let { p -> row(p.date)?.let { r -> Box(Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) { r() } } }
    }
}
