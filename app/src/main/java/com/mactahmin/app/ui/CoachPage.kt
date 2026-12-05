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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.Match
import com.mactahmin.app.core.Names
import kotlin.math.roundToInt

/** Teknik direktörün yönettiği bir maç ([team]: yönettiği takım) */
class CoachGame(val match: Match, val team: String, val coach: String)

/** Skor kartındaki teknik direktör adına dokununca profil açılır: (ad, takım); null ise dokunulamaz */
val LocalOpenCoach = staticCompositionLocalOf<((String, String) -> Unit)?> { null }

object Coaches {
    /**
     * Ad karşılaştırma anahtarı: adın baş harfi + soyadı ("Thomas Frank" ve "T. Frank" aynı kişi). Veri kaynağı aynı
     * teknik direktörü kimi zaman kısaltılmış adla yazıyor.
     */
    fun key(name: String): String {
        val folded = java.text.Normalizer.normalize(name.trim().lowercase(java.util.Locale.ROOT), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "").replace('ı', 'i')
        val parts = folded.split(Regex("[\\s.]+")).filter { it.isNotBlank() }
        if (parts.isEmpty()) return ""
        if (parts.size == 1) return parts[0]
        return parts.first().take(1) + " " + parts.last()
    }

    /** Teknik direktör dosyalarının bulunduğu en eski sezon */
    const val FIRST_SEASON_START = 2011
}

private fun points(g: CoachGame): Int {
    val m = g.match
    val home = m.home == g.team
    val f = (if (home) m.homeGoals else m.awayGoals) ?: return 0
    val a = (if (home) m.awayGoals else m.homeGoals) ?: return 0
    return if (f > a) 3 else if (f == a) 1 else 0
}

private fun resultChar(g: CoachGame): Char = when (points(g)) { 3 -> 'G'; 1 -> 'B'; else -> 'M' }

private class Record(val games: List<CoachGame>) {
    val w = games.count { points(it) == 3 }
    val d = games.count { points(it) == 1 }
    val l = games.size - w - d
    val gf = games.sumOf { g -> (if (g.match.home == g.team) g.match.homeGoals else g.match.awayGoals) ?: 0 }
    val ga = games.sumOf { g -> (if (g.match.home == g.team) g.match.awayGoals else g.match.homeGoals) ?: 0 }
    val winPct = if (games.isEmpty()) 0 else (100.0 * w / games.size).roundToInt()
    /** maç başı puan (yalnızca lig maçlarından) */
    val ppg: Double? = games.filter { it.match.comp.domestic }.takeIf { it.isNotEmpty() }?.let { l -> l.sumOf { points(it) }.toDouble() / l.size }
}

/**
 * Teknik direktör profili: son sezonların maçları (teknik direktör dosyalarından), bu sezonun özeti, sezon sezon kariyeri
 * ve son maçları. Daha eski sezonlar (2011-12'den) istenince arşivden yüklenir.
 */
@Composable
fun CoachPage(
    engine: Engine,
    name: String,
    /** profili açılırken yönettiği takım (veri gelene kadar gösterilir) */
    team: String,
    live: Map<String, LiveScore>,
    loadGames: suspend (List<String>) -> Pair<List<CoachGame>, Int>,
    onTeam: (team: String, season: String) -> Unit,
    onMatch: (Match) -> Unit,
) {
    val recent = remember(engine) { com.mactahmin.app.core.DataAssembler.plan(engine.today).seasons }
    val older = remember(engine) {
        val oldest = recent.minOf { it.take(2).toInt() } + 2000
        (oldest - 1 downTo Coaches.FIRST_SEASON_START).map { com.mactahmin.app.core.Seasons.code(it) }
    }
    var wantOlder by rememberSaveable(name) { mutableStateOf(false) }
    val first by produceState<Pair<List<CoachGame>, Int>?>(null, engine, name) { value = loadGames(recent) }
    val second by produceState<Pair<List<CoachGame>, Int>?>(null, engine, name, wantOlder) { if (wantOlder) value = loadGames(older) }
    val games = remember(first, second) {
        (first?.first.orEmpty() + second?.first.orEmpty()).distinctBy { it.match.key }.sortedBy { it.match.kickoff }
    }
    val failed = (first?.second ?: 0) + (second?.second ?: 0)
    val current = games.lastOrNull()?.team ?: team

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "head") { CoachHeader(name, current, games) { onTeam(current, engine.currentSeason) } }
        if (first == null) {
            item(key = "loading") {
                Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            return@LazyColumn
        }
        if (games.isEmpty()) {
            item(key = "empty") {
                InfoCard(
                    if (failed > 0) "Teknik direktör bilgisi alınamadı (internet bağlantısını kontrol et)."
                    else "Bu teknik direktörün son sezonlarda kayıtlı maçı yok.",
                )
            }
        }
        val season = games.filter { it.match.season == engine.currentSeason }
        if (season.isNotEmpty()) item(key = "season") { CoachSeasonCard(seasonLabel(engine.currentSeason), season) }
        if (games.isNotEmpty()) item(key = "career") {
            CoachCareerCard(
                games,
                loadingOlder = wantOlder && second == null,
                canLoadOlder = !wantOlder && older.isNotEmpty(),
                onLoadOlder = { wantOlder = true },
                onTeam = onTeam,
            )
        }
        if (games.isNotEmpty()) item(key = "matches") {
            val last = games.takeLast(10).reversed()
            SectionCard("Son maçları") {
                last.forEachIndexed { i, g ->
                    if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 6.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    SeasonRow(g.match, g.team, live[g.match.key], showComp = !g.match.comp.domestic) { onMatch(g.match) }
                }
            }
        }
        item(key = "note") {
            Text(
                "Maçlar kadro kayıtlarındaki teknik direktörden derlenir; kaydı olmayan maçlar sayılmaz.",
                Modifier.padding(horizontal = 6.dp),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Baş harfler (avatar): "Unai Emery" -> "UE", "T. Frank" -> "TF" */
private fun initials(name: String): String {
    val parts = name.split(Regex("[\\s.]+")).filter { it.isNotBlank() }
    return when {
        parts.isEmpty() -> "?"
        parts.size == 1 -> parts[0].take(2).uppercase()
        else -> (parts.first().take(1) + parts.last().take(1)).uppercase()
    }
}

@Composable
private fun CoachHeader(name: String, team: String, games: List<CoachGame>, onTeam: () -> Unit) {
    // dosyalardaki en uzun yazım (kısaltılmış ad yerine tam ad)
    val shown = remember(name, games) { games.map { it.coach }.plus(name).maxByOrNull { it.length } ?: name }
    SoftCard(Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().background(BrandGradient).padding(horizontal = 16.dp, vertical = 18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(64.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(initials(shown), color = Color.White, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "TEKNİK DİREKTÖR",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp,
                        color = Color.White.copy(alpha = 0.8f),
                    )
                    Text(
                        shown,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().clickable(onClick = onTeam).padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TeamLogo(team, 28.dp)
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("Takımı", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                TeamNameText(team, style = TeamType.title, preferFull = true)
            }
            Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun CoachSeasonCard(label: String, games: List<CoachGame>) {
    val r = remember(games) { Record(games) }
    SectionCard("$label sezonu (bütün turnuvalar)") {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TeamStat("Maç", "${games.size}", Modifier.weight(1f))
            TeamStat("G", "${r.w}", Modifier.weight(1f))
            TeamStat("B", "${r.d}", Modifier.weight(1f))
            TeamStat("M", "${r.l}", Modifier.weight(1f))
            TeamStat("Attı-Yedi", "${r.gf}-${r.ga}", Modifier.weight(1.5f))
        }
        Spacer(Modifier.height(10.dp))
        // galibiyet oranı çubuğu
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Galibiyet", style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(72.dp))
            Box(
                Modifier.weight(1f).height(8.dp).clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
            ) {
                if (r.winPct > 0) Box(
                    Modifier.fillMaxWidth(r.winPct / 100f).height(8.dp).clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.primary),
                )
            }
            Text("%${r.winPct}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                modifier = Modifier.width(48.dp), textAlign = TextAlign.End)
        }
        r.ppg?.let {
            Spacer(Modifier.height(6.dp))
            Text(
                "Ligde maç başı ${"%.2f".format(java.util.Locale.forLanguageTag("tr"), it)} puan",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Son 5: ", style = MaterialTheme.typography.labelMedium)
            FormRow(games.takeLast(5).reversed().map(::resultChar))
        }
    }
}

@Composable
private fun CoachCareerCard(
    games: List<CoachGame>,
    loadingOlder: Boolean,
    canLoadOlder: Boolean,
    onLoadOlder: () -> Unit,
    onTeam: (String, String) -> Unit,
) {
    // sezon + takım başına bir satır, en yeni üstte
    val rows = remember(games) {
        games.groupBy { it.match.season to it.team }.entries
            .sortedWith(compareByDescending<Map.Entry<Pair<String, String>, List<CoachGame>>> { it.key.first.take(2).toIntOrNull() ?: 0 }
                .thenByDescending { e -> e.value.maxOf { it.match.kickoff } })
            .map { Triple(it.key.first, it.key.second, Record(it.value)) }
    }
    val total = remember(games) { Record(games) }
    SectionCard("Kariyeri") {
        Text(
            "${games.size} maç · ${total.w} G · ${total.d} B · ${total.l} M · galibiyet %${total.winPct}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(8.dp))
        rows.forEachIndexed { i, (season, team, r) ->
            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { onTeam(team, season) }.padding(vertical = 8.dp, horizontal = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)) {
                    Text(
                        seasonLabel(season),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                TeamLogo(team, 20.dp)
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    TeamNameText(team, style = TeamType.row, fontWeight = TeamType.emphasis)
                    Text(
                        "${r.games.size} maç · ${r.w}G ${r.d}B ${r.l}M · ${r.gf} gol attı, ${r.ga} yedi",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text("%${r.winPct}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
        if (loadingOlder) {
            Spacer(Modifier.height(8.dp))
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp) }
        } else if (canLoadOlder) {
            Spacer(Modifier.height(8.dp))
            SoftChip("Önceki sezonları göster (2011-12'den)", onLoadOlder)
        }
    }
}
