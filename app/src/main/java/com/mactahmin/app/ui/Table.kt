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
import com.mactahmin.app.core.Names

/** Lig başlığına dokununca açılan puan durumu sayfası. */
@Composable
fun StandingsPage(engine: Engine, comp: Competition) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(12.dp)) {
        item { SectionCard(tableTitle(comp)) { LeagueTable(engine, comp, emptySet()) } }
    }
}

fun tableTitle(comp: Competition): String =
    if (comp.domestic) "${comp.title} Puan Durumu" else "${comp.title} · Lig Aşaması"

/** Ligin güncel puan durumu; [highlight] takımları vurgulanır. Takım adının yanında küçük yazıyla Elo. */
@Composable
fun LeagueTable(engine: Engine, comp: Competition, highlight: Set<String>) {
    data class Line(val rank: Int, val team: String, val played: Int, val gd: Int, val pts: Int)
    val lines: List<Line>
    val elo: (String) -> Double
    if (comp.domestic) {
        lines = engine.standings(comp).mapIndexed { i, r -> Line(i + 1, r.team, r.played, r.goalDiff, r.points) }
        elo = { engine.leagueElo[it] }
    } else {
        val cup = engine.cups[comp] ?: return
        lines = cup.table.map { Line(it.rank, it.team, it.played, it.goalDiff, it.points) }
        elo = { engine.euroElo[it] }
    }
    if (lines.isEmpty()) {
        Text("Bu sezon için puan durumu henüz yok.", style = MaterialTheme.typography.bodyMedium)
        return
    }
    val hl = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    Column {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp, horizontal = 4.dp)) {
            Text("#", Modifier.width(26.dp), style = MaterialTheme.typography.labelMedium)
            Text("Takım (Elo)", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            Text("O", Modifier.width(26.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
            Text("AV", Modifier.width(36.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
            Text("P", Modifier.width(32.dp), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.End)
        }
        HorizontalDivider()
        lines.forEach { l ->
            val mine = l.team in highlight
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(if (mine) hl else Color.Transparent, RoundedCornerShape(6.dp))
                    .padding(vertical = 5.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val zone = if (comp.domestic) Color.Transparent else when {
                    l.rank <= 8 -> ResultColors.win
                    l.rank <= 24 -> Color(0xFF3F88C5)
                    else -> Color.Transparent
                }
                Row(Modifier.width(26.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(3.dp).height(16.dp).background(zone))
                    Text(" ${l.rank}", style = MaterialTheme.typography.bodySmall)
                }
                Text(
                    teamWithRating(Names.display(l.team), elo(l.team)),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (mine) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text("${l.played}", Modifier.width(26.dp), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
                Text(if (l.gd > 0) "+${l.gd}" else "${l.gd}", Modifier.width(36.dp), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End)
                Text("${l.pts}", Modifier.width(32.dp), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.End, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            if (comp.domestic) "Güncel puan durumu. Parantez içindeki sayı lig Elo puanıdır."
            else "UEFA resmi sıralaması. Yeşil: doğrudan Son 16, mavi: play-off. Parantez içi Avrupa Elo puanıdır.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
