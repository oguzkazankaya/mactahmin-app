package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import com.mactahmin.app.core.EventKind
import com.mactahmin.app.core.LineupPlayer
import com.mactahmin.app.core.Lineups
import com.mactahmin.app.core.MatchEvent
import com.mactahmin.app.core.Names
import com.mactahmin.app.core.TeamLineup

/** ESPN mevki kısaltmasını Türkçe kısaltmaya çevirir */
private fun posTr(p: String): String {
    val x = p.uppercase()
    return when {
        x.startsWith("G") -> "KL"
        x.endsWith("B") || x.startsWith("CD") || x == "D" || x.startsWith("SW") -> "DF"
        x.contains("W") -> "KN"
        x.startsWith("F") || x.startsWith("CF") || x.startsWith("S") -> "FV"
        x.contains("M") -> "OS"
        else -> x
    }
}

/**
 * Maç kadroları: [state] null = yükleniyor, boş kadro = açıklanmadı.
 * [events] varsa oyuncuların golleri ve kartları yanında gösterilir.
 */
@Composable
fun LineupsSection(
    homeName: String,
    awayName: String,
    loading: Boolean,
    lineups: Lineups?,
    events: List<MatchEvent>,
) {
    when {
        loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        lineups == null -> InfoCard("Kadro bilgisi alınamadı (internet bağlantısını kontrol et).")
        !lineups.announced -> InfoCard("Kadrolar henüz açıklanmadı. Genelde maçtan yaklaşık 1 saat önce açıklanır; açıklanınca burada görünecek.")
        else -> Column {
            TeamLineupCard(Names.display(homeName), lineups.home, events.filter { it.home })
            Spacer(Modifier.height(10.dp))
            TeamLineupCard(Names.display(awayName), lineups.away, events.filter { !it.home })
        }
    }
}

@Composable
private fun TeamLineupCard(team: String, l: TeamLineup, events: List<MatchEvent>) {
    SectionCard(team + (l.formation?.let { "  ·  $it" } ?: "")) {
        if (l.players.isEmpty()) {
            Text("Kadro yok.", style = MaterialTheme.typography.bodySmall)
            return@SectionCard
        }
        Text("İlk 11", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        l.starters.forEach { PlayerRow(it, events) }
        if (l.subs.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Yedekler", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            l.subs.sortedByDescending { it.subbedIn }.forEach { PlayerRow(it, events) }
        }
    }
}

@Composable
private fun PlayerRow(p: LineupPlayer, events: List<MatchEvent>) {
    val mine = events.filter { it.player != null && it.player == p.name }
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(26.dp).background(
                if (p.starter) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                CircleShape,
            ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                p.jersey.ifBlank { "–" },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (p.starter) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            p.name,
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (p.starter) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        // olaylar: gol, kart, oyuna giriş / çıkış
        mine.forEach { e ->
            when (e.kind) {
                EventKind.YELLOW -> Box(Modifier.padding(start = 3.dp).width(8.dp).height(12.dp).background(ResultColors.value, RoundedCornerShape(2.dp)))
                EventKind.RED -> Box(Modifier.padding(start = 3.dp).width(8.dp).height(12.dp).background(ResultColors.loss, RoundedCornerShape(2.dp)))
                EventKind.OWN_GOAL -> Text(" ⚽(K.K.)", style = MaterialTheme.typography.labelSmall)
                else -> Text(" ⚽", style = MaterialTheme.typography.labelSmall)
            }
        }
        if (p.subbedOut) Text(" ▼", style = MaterialTheme.typography.labelSmall, color = ResultColors.loss, fontWeight = FontWeight.Bold)
        if (p.subbedIn) Text(" ▲", style = MaterialTheme.typography.labelSmall, color = ResultColors.win, fontWeight = FontWeight.Bold)
        Spacer(Modifier.width(8.dp))
        Text(
            posTr(p.position),
            Modifier.width(26.dp),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
        )
    }
}

@Suppress("unused")
private val unusedColor = Color.Unspecified
