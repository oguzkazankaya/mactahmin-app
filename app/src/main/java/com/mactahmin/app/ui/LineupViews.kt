package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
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
import androidx.compose.ui.unit.sp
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
            val hr = lineups.home.pitchRows()
            val ar = lineups.away.pitchRows()
            if (hr != null && ar != null) {
                PitchView(homeName, awayName, lineups, hr, ar, events)
                Spacer(Modifier.height(10.dp))
                SubsCard(Names.display(homeName), lineups.home, playerEvents(events, true))
                Spacer(Modifier.height(10.dp))
                SubsCard(Names.display(awayName), lineups.away, playerEvents(events, false))
            } else {
                // diziliş bilgisi yoksa liste
                TeamLineupCard(Names.display(homeName), lineups.home, playerEvents(events, true))
                Spacer(Modifier.height(10.dp))
                TeamLineupCard(Names.display(awayName), lineups.away, playerEvents(events, false))
            }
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
        l.starters.forEach { PlayerRow(it, l.teamId, events) }
        if (l.subs.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text("Yedekler", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            l.subs.sortedByDescending { it.subbedIn }.forEach { PlayerRow(it, l.teamId, events) }
        }
    }
}

@Composable
private fun PlayerRow(p: LineupPlayer, teamId: String?, events: List<MatchEvent>) {
    val mine = events.filter { it.player != null && it.player == p.name }
    val open = LocalOpenPlayer.current
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (open != null && p.id.isNotBlank()) Modifier.clickable { open(p.id, teamId, p.name) } else Modifier)
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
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

private val PITCH_GREEN = Color(0xFF2F7D3A)
private val PITCH_STRIPE = Color(0xFF358A41)
private val HOME_KIT = Color(0xFF13804A)
private val AWAY_KIT = Color(0xFF2F6378)

/**
 * Saha görünümü: ev sahibi üst yarıda (aşağı doğru hücum eder), deplasman alt yarıda (yukarı doğru).
 * Oyuncular dizilişe göre çizgiler hâlinde; forma numarası, kısa ad, gol / kart / oyundan çıkış işaretleri.
 */
@Composable
private fun PitchView(
    homeName: String,
    awayName: String,
    lineups: Lineups,
    homeRows: List<List<LineupPlayer>>,
    awayRows: List<List<LineupPlayer>>,
    events: List<MatchEvent>,
) {
    SoftCard(Modifier.fillMaxWidth()) {
        Column {
            TeamStrip(homeName, lineups.home.formation, HOME_KIT)
            androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
                val w = maxWidth
                val h = w * 1.75f
                Box(Modifier.fillMaxWidth().height(h)) {
                    PitchCanvas(Modifier.fillMaxWidth().height(h))
                    // ev sahibi: kaleci en üstte; takım aşağı hücum ettiği için oyuncunun solu ekranın sağında
                    homeRows.forEachIndexed { r, row ->
                        val y = h * (0.045f + r * (0.375f / (homeRows.size - 1).coerceAtLeast(1)))
                        row.reversed().forEachIndexed { i, p ->
                            val x = w * ((i + 1f) / (row.size + 1f))
                            PlayerMarker(p, lineups.home.teamId, playerEvents(events, true), HOME_KIT, x, y, slotWidth(w, row.size), row.size >= 4)
                        }
                    }
                    // deplasman: kaleci en altta; yukarı hücum eder, oyuncunun solu ekranın solunda
                    awayRows.forEachIndexed { r, row ->
                        val y = h * (0.955f - r * (0.375f / (awayRows.size - 1).coerceAtLeast(1)))
                        row.forEachIndexed { i, p ->
                            val x = w * ((i + 1f) / (row.size + 1f))
                            PlayerMarker(p, lineups.away.teamId, playerEvents(events, false), AWAY_KIT, x, y, slotWidth(w, row.size), row.size >= 4)
                        }
                    }
                }
            }
            TeamStrip(awayName, lineups.away.formation, AWAY_KIT)
        }
    }
}

@Composable
private fun TeamStrip(team: String, formation: String?, kit: Color) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(12.dp).background(kit, CircleShape))
        Spacer(Modifier.width(8.dp))
        TeamLogo(team, 20.dp)
        Spacer(Modifier.width(6.dp))
        Text(Names.display(team), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        formation?.let { Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary) }
    }
}

@Composable
private fun PitchCanvas(modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val w = size.width
        val h = size.height
        // çim şeritleri
        val stripes = 12
        for (i in 0 until stripes) {
            drawRect(
                if (i % 2 == 0) PITCH_GREEN else PITCH_STRIPE,
                topLeft = androidx.compose.ui.geometry.Offset(0f, h * i / stripes),
                size = androidx.compose.ui.geometry.Size(w, h / stripes + 1f),
            )
        }
        val line = Color.White.copy(alpha = 0.55f)
        val sw = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx())
        val m = 6.dp.toPx()
        drawRect(line, topLeft = androidx.compose.ui.geometry.Offset(m, m), size = androidx.compose.ui.geometry.Size(w - 2 * m, h - 2 * m), style = sw)
        drawLine(line, androidx.compose.ui.geometry.Offset(m, h / 2), androidx.compose.ui.geometry.Offset(w - m, h / 2), strokeWidth = 2.dp.toPx())
        drawCircle(line, radius = w * 0.13f, center = androidx.compose.ui.geometry.Offset(w / 2, h / 2), style = sw)
        drawCircle(line, radius = 3.dp.toPx(), center = androidx.compose.ui.geometry.Offset(w / 2, h / 2))
        // ceza ve kale alanları
        for (top in listOf(true, false)) {
            val pbW = w * 0.58f; val pbH = h * 0.13f
            val gbW = w * 0.28f; val gbH = h * 0.05f
            val yPb = if (top) m else h - m - pbH
            val yGb = if (top) m else h - m - gbH
            drawRect(line, topLeft = androidx.compose.ui.geometry.Offset((w - pbW) / 2, yPb), size = androidx.compose.ui.geometry.Size(pbW, pbH), style = sw)
            drawRect(line, topLeft = androidx.compose.ui.geometry.Offset((w - gbW) / 2, yGb), size = androidx.compose.ui.geometry.Size(gbW, gbH), style = sw)
        }
    }
}

/** Sahadaki oyuncu: forma numaralı daire, altında kısa ad; gol / kart / çıkış işaretleri */
@Composable
private fun PlayerMarker(
    p: LineupPlayer,
    teamId: String?,
    events: List<MatchEvent>,
    kit: Color,
    x: androidx.compose.ui.unit.Dp,
    y: androidx.compose.ui.unit.Dp,
    slot: androidx.compose.ui.unit.Dp,
    crowded: Boolean,
) {
    val mine = events.filter { it.player != null && it.player == p.name }
    val goals = mine.count { it.kind == EventKind.GOAL || it.kind == EventKind.PENALTY }
    val yellow = mine.any { it.kind == EventKind.YELLOW }
    val red = mine.any { it.kind == EventKind.RED }
    // isim kutusu hattaki oyuncu sayısına göre daralır: komşu isimler birbirine girmez
    val boxW = slot
    val open = LocalOpenPlayer.current
    Column(
        Modifier
            .offset(x = x - boxW / 2, y = y - 16.dp)
            .width(boxW)
            .then(if (open != null && p.id.isNotBlank()) Modifier.clickable { open(p.id, teamId, p.name) } else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            Box(
                Modifier.size(30.dp).background(kit, CircleShape).padding(1.dp).background(kit, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text(p.jersey.ifBlank { "–" }, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
            }
            when {
                red -> Box(Modifier.align(Alignment.TopEnd).padding(start = 22.dp).width(8.dp).height(11.dp).background(ResultColors.loss, RoundedCornerShape(1.dp)))
                yellow -> Box(Modifier.align(Alignment.TopEnd).padding(start = 22.dp).width(8.dp).height(11.dp).background(ResultColors.value, RoundedCornerShape(1.dp)))
            }
        }
        Spacer(Modifier.height(2.dp))
        Box(Modifier.background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(4.dp)).padding(horizontal = 4.dp, vertical = 1.dp)) {
            Text(
                buildString {
                    // kalabalık hatlarda yalnızca soyadı
                    append(if (crowded) surname(p.shortName) else p.shortName)
                    if (goals > 0) append(" " + "⚽".repeat(goals.coerceAtMost(3)))
                    if (p.subbedOut) append(" ▼")
                },
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp, lineHeight = 12.sp),
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Hatta n oyuncu varken bir oyuncuya düşen genişlik (en fazla 92dp, aralarında 4dp boşluk) */
private fun slotWidth(w: androidx.compose.ui.unit.Dp, n: Int): androidx.compose.ui.unit.Dp =
    minOf(92.dp, w / (n + 1f) - 4.dp)

/** "J. Pickford" -> "Pickford"; "M. van Ewijk" -> "van Ewijk" */
private fun surname(short: String): String =
    short.substringAfter(". ", short).ifBlank { short }

/** Yedekler (oyuna girenler ▲ önce) */
@Composable
private fun SubsCard(team: String, l: TeamLineup, events: List<MatchEvent>) {
    if (l.subs.isEmpty()) return
    SectionCard("$team · Yedekler") {
        l.subs.sortedByDescending { it.subbedIn }.forEach { PlayerRow(it, l.teamId, events) }
    }
}

/**
 * Bir takımın oyuncularına ait olaylar. Kendi kalesine gol, golden yararlanan takımın hanesine yazılır;
 * golü atan oyuncu ise karşı takımdadır.
 */
private fun playerEvents(events: List<MatchEvent>, home: Boolean): List<MatchEvent> =
    events.filter { if (it.kind == EventKind.OWN_GOAL) it.home != home else it.home == home }
