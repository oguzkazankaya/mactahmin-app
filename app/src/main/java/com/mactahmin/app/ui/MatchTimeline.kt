package com.mactahmin.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.EventKind
import com.mactahmin.app.core.MatchEvent

/**
 * Maç akışı: goller ve kartlar 90 dakikalık (uzarsa daha uzun) bir şerit üzerinde; ev sahibininkiler üstte,
 * konuk takımınkiler altta. Canlı maçta oynanan süre şeritte dolu gösterilir.
 */
@Composable
fun MatchTimeline(home: String, away: String, events: List<MatchEvent>, liveSeconds: Int?) {
    val marks = events.filter { it.kind != EventKind.SUB }
    if (marks.isEmpty() && liveSeconds == null) return
    val total = maxOf(90 * 60, (marks.maxOfOrNull { it.seconds } ?: 0) + 60, (liveSeconds ?: 0)).toFloat()
    val track = MaterialTheme.colorScheme.outlineVariant
    val played = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)
    val tick = MaterialTheme.colorScheme.outline
    val goal = MaterialTheme.colorScheme.primary
    val surface = MaterialTheme.colorScheme.surface
    val goals = marks.count { it.kind == EventKind.GOAL || it.kind == EventKind.PENALTY || it.kind == EventKind.OWN_GOAL }
    val cards = marks.size - goals
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // hangi tarafın hangi takım olduğu: armalar şeridin solunda
            Column(Modifier.width(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                TeamLogo(home, 16.dp)
                Spacer(Modifier.height(14.dp))
                TeamLogo(away, 16.dp)
            }
            Spacer(Modifier.width(6.dp))
            Canvas(
                Modifier.weight(1f).height(52.dp).semantics {
                    contentDescription = "Maç akışı: $goals gol, $cards kart"
                },
            ) {
                val mid = size.height / 2
                val pad = 6.dp.toPx()
                val w = size.width - 2 * pad
                fun x(sec: Int) = pad + w * (sec / total).coerceIn(0f, 1f)
                val th = 4.dp.toPx()
                drawLine(track, Offset(pad, mid), Offset(pad + w, mid), strokeWidth = th, cap = StrokeCap.Round)
                if (liveSeconds != null) drawLine(played, Offset(pad, mid), Offset(x(liveSeconds), mid), strokeWidth = th, cap = StrokeCap.Round)
                // devre arası ve 90. dakika çizgileri
                for (m in listOf(45, 90)) {
                    val tx = x(m * 60)
                    drawLine(tick, Offset(tx, mid - 6.dp.toPx()), Offset(tx, mid + 6.dp.toPx()), strokeWidth = 1.dp.toPx())
                }
                val off = 15.dp.toPx()
                for (e in marks) {
                    val ex = x(e.seconds)
                    val y = if (e.home) mid - off else mid + off
                    drawLine(tick.copy(alpha = 0.5f), Offset(ex, mid), Offset(ex, y), strokeWidth = 1.dp.toPx())
                    when (e.kind) {
                        EventKind.GOAL, EventKind.PENALTY -> {
                            drawCircle(goal, 6.dp.toPx(), Offset(ex, y))
                            drawCircle(surface, 2.dp.toPx(), Offset(ex, y))
                        }
                        EventKind.OWN_GOAL -> {
                            drawCircle(surface, 6.dp.toPx(), Offset(ex, y))
                            drawCircle(ResultColors.loss, 5.dp.toPx(), Offset(ex, y), style = Stroke(2.dp.toPx()))
                        }
                        EventKind.YELLOW, EventKind.RED -> {
                            val cw = 7.dp.toPx()
                            val ch = 10.dp.toPx()
                            drawRoundRect(
                                if (e.kind == EventKind.RED) ResultColors.loss else ResultColors.value,
                                Offset(ex - cw / 2, y - ch / 2), Size(cw, ch), CornerRadius(1.5.dp.toPx()),
                            )
                        }
                        else -> {}
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().padding(start = 28.dp)) {
            val lab = MaterialTheme.typography.labelSmall
            val c = MaterialTheme.colorScheme.onSurfaceVariant
            Text("0'", Modifier.align(Alignment.CenterStart), style = lab, color = c)
            Text("İY", Modifier.align(androidx.compose.ui.BiasAlignment(-1f + 2f * (45 * 60 / total), 0f)), style = lab, color = c)
            Text("90'", Modifier.align(androidx.compose.ui.BiasAlignment(-1f + 2f * (90 * 60 / total), 0f)), style = lab, color = c)
        }
    }
}
