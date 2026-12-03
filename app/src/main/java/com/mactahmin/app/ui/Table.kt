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
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.Names
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.CircularProgressIndicator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Lig başlığına dokununca açılan puan durumu sayfası. */
@Composable
fun StandingsPage(engine: Engine, comp: Competition, live: Map<String, LiveScore>) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
        item { SectionCard(tableTitle(comp, live = true)) { LeagueTable(engine, comp, emptySet(), live) } }
    }
}

fun tableTitle(comp: Competition, live: Boolean = false): String {
    val prefix = if (live) "Canlı " else ""
    return if (comp.domestic) "${comp.title} · ${prefix}Puan Durumu" else "${comp.title} · ${prefix}Lig Aşaması"
}

private val LIVE_TEXT = Color(0xFFE53935)

/**
 * Canlı puan durumu: güncel tablo + oynanmakta olan maçların anlık skorları ("şu an bitse").
 * Maçı süren takımların yazıları kırmızı; yanında skor ve dakika, sırası değişenlerde ▲ / ▼.
 * [highlight] takımları (ör. analizdeki maçın takımları) arka planla vurgulanır.
 */
@Composable
fun LeagueTable(engine: Engine, comp: Competition, highlight: Set<String>, live: Map<String, LiveScore>) {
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
    val elo: (String) -> Double = if (comp.domestic) ({ engine.leagueElo[it] }) else ({ engine.euroElo[it] })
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
            Text("O", Modifier.width(26.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
            Text("AV", Modifier.width(36.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
            Text("P", Modifier.width(32.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
        }
        HorizontalDivider()
        lines.forEachIndexed { i, l ->
            val rank = i + 1
            val mine = l.team in highlight
            val color = if (l.playing) LIVE_TEXT else Color.Unspecified
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (mine) hl else Color.Transparent, RoundedCornerShape(6.dp))
                    .padding(vertical = 5.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val zone = if (comp.domestic) Color.Transparent else when {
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
                if (l.playing) {
                    Spacer(Modifier.width(4.dp))
                    PulsingDot(LIVE_TEXT)
                }
                Spacer(Modifier.width(6.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        teamWithRating(Names.display(l.team), elo(l.team)),
                        style = MaterialTheme.typography.bodySmall,
                        color = color,
                        fontWeight = if (mine || l.playing) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (l.deduction != 0) {
                        Text("−${l.deduction} puan ceza", style = MaterialTheme.typography.labelSmall, color = ResultColors.loss, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text("${l.played}", Modifier.width(26.dp), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, color = color)
                Text(if (l.goalDiff > 0) "+${l.goalDiff}" else "${l.goalDiff}", Modifier.width(36.dp), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, color = color)
                Text("${l.points}", Modifier.width(32.dp), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, fontWeight = FontWeight.Bold, color = color)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            buildString {
                if (anyLive) append("Canlı: oynanmakta olan maçlar \"şu an bitse\" gibi işlendi. Kırmızı takımlar şu an sahada; ▲/▼ sıra değişimi. ")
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
