package com.mactahmin.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mactahmin.app.core.Analysis
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.EventKind
import com.mactahmin.app.core.LiveScore
import com.mactahmin.app.core.Names
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private val SPARK = Color(0xFFFFD54F)
private val CONFETTI = listOf(SPARK, Color.White, Color(0xFFB7F0CB), Color(0xFF7BE0A5), Color(0xFFFFB74D))

/** Tabela ekranda kalma süresi (kayarak gelişten sonra) */
private const val SHOW_MS = 1500L

/**
 * Maç listesindeyken herhangi bir canlı maçta gol olunca alttan küçük bir skor tabelası çıkar (gol efektiyle),
 * 1,5 saniye sonra kayarak kapanır. Aynı anda birden çok gol varsa sırayla gösterilir; her gol bir kez.
 * Dokununca maç açılır.
 */
@Composable
fun BoxScope.GoalToast(
    engine: Engine,
    goals: Map<String, GoalEvent>,
    live: Map<String, LiveScore>,
    /** listede görünen maçlar (dokununca açmak için) */
    known: List<Analysis>,
    onOpen: (Analysis) -> Unit,
) {
    val queue = remember { mutableStateListOf<Pair<String, GoalEvent>>() }
    LaunchedEffect(goals) {
        val now = System.currentTimeMillis()
        // başka sayfadayken olmuş eski goller sonradan gösterilmez
        goals.entries.filter { now - it.value.at < 20_000 }.sortedBy { it.value.at }.forEach { (k, g) ->
            if (GoalSeen.first("toast|$k|${g.at}")) queue.add(k to g)
        }
    }
    var current by remember { mutableStateOf<Pair<String, GoalEvent>?>(null) }
    // 1 = ekranın altında gizli, 0 = yerinde
    val slide = remember { Animatable(1f) }
    val pop = remember { Animatable(0f) }
    val burst = remember { Animatable(0f) }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(Unit) {
        while (true) {
            val next = snapshotFlow { queue.firstOrNull() }.filterNotNull().first()
            queue.remove(next)
            current = next
            slide.snapTo(1f); pop.snapTo(0f); burst.snapTo(0f)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { slide.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 420f)) }
            launch { delay(120); pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 380f)) }
            launch { delay(120); burst.animateTo(1f, tween(1100, easing = LinearEasing)) }
            delay(250 + SHOW_MS)
            slide.animateTo(1f, tween(260, easing = FastOutLinearInEasing))
            current = null
        }
    }
    val c = current ?: return
    val (key, goal) = c
    val a = known.firstOrNull { it.key == key }
    val parts = key.split('|')
    val m = a?.match ?: runCatching {
        engine.calendar[java.time.LocalDate.parse(parts[1])]?.firstOrNull { it.key == key }
    }.getOrNull()
    val home = m?.home ?: a?.home ?: parts.takeIf { it.size == 4 }?.get(2) ?: return
    val away = m?.away ?: a?.away ?: parts.takeIf { it.size == 4 }?.get(3) ?: return
    val comp = m?.comp ?: a?.comp
    val lv = live[key]
    // golü atan: canlı verideki son gol olayı (olay listesi skordan geç gelebilir: o zaman yalnızca "GOL!")
    val scorer = lv?.events?.lastOrNull {
        it.kind == EventKind.GOAL || it.kind == EventKind.PENALTY || it.kind == EventKind.OWN_GOAL
    }?.takeIf { it.kind == EventKind.OWN_GOAL || it.home == goal.homeScored }

    GoalBoard(home, away, comp, lv, goal, scorer, slide.value, pop.value, burst.value, a?.let { an -> { onOpen(an) } })
}

/** Gol tabelasının kendisi (canlandırma değerleri dışarıdan: [slide] 1 = gizli, [pop] 0..1, [burst] 0..1) */
@Composable
internal fun BoxScope.GoalBoard(
    home: String,
    away: String,
    comp: com.mactahmin.app.core.Competition?,
    lv: LiveScore?,
    goal: GoalEvent,
    scorer: com.mactahmin.app.core.MatchEvent?,
    slide: Float,
    pop: Float,
    burst: Float,
    onClick: (() -> Unit)?,
) {
    val hs = lv?.home
    val aws = lv?.away
    val hName = Names.display(home)
    val aName = Names.display(away)
    Box(
        Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 14.dp)
            .widthIn(max = 520.dp)
            .graphicsLayer {
                translationY = slide * (size.height + 60.dp.toPx())
                alpha = 1f - slide * 0.4f
            },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .shadow(14.dp, RoundedCornerShape(22.dp), ambientColor = Color(0xFF0B4D2C), spotColor = Color(0xFF0B4D2C))
                .clip(RoundedCornerShape(22.dp))
                .background(BrandGradient)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = "Gol! $hName ${hs ?: ""} - ${aws ?: ""} $aName" +
                        (scorer?.player?.let { ", ${it}" } ?: "")
                }
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "⚽ GOL!",
                        Modifier
                            .graphicsLayer {
                                val s = 0.4f + 0.6f * pop
                                scaleX = s; scaleY = s; alpha = pop.coerceIn(0f, 1f)
                            }
                            .background(SPARK, RoundedCornerShape(50))
                            .padding(horizontal = 9.dp, vertical = 2.dp),
                        color = Color(0xFF0B3A21),
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1,
                    )
                    Spacer(Modifier.width(8.dp))
                    if (comp != null) {
                        CompTitle(
                            comp, Modifier.weight(1f),
                            style = MaterialTheme.typography.labelMedium.copy(color = Color.White.copy(alpha = 0.85f)),
                            fontWeight = FontWeight.SemiBold, showLogo = false,
                        )
                    } else Spacer(Modifier.weight(1f))
                    lv?.clock?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.width(6.dp))
                        Text(it, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = SPARK, maxLines = 1)
                    }
                }
                // takımlar: logo üstte, ad altta (adlara genişlik kalır); takım adı standardı: liste satırı ölçüsü, küçülmez
                Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    @Composable
                    fun Side(team: String, scored: Boolean, m: Modifier) = Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
                        TeamLogo(team, 30.dp)
                        TeamNameText(
                            team, Modifier.padding(top = 3.dp), style = TeamType.row, color = Color.White,
                            fontWeight = if (scored) FontWeight.ExtraBold else FontWeight.SemiBold, textAlign = TextAlign.Center,
                        )
                    }
                    Side(home, goal.homeScored, Modifier.weight(1f))
                    Row(
                        Modifier.padding(horizontal = 6.dp)
                            .background(Color.Black.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 12.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ScoreDigit(hs, goal.homeScored, pop)
                        Text("-", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.7f))
                        ScoreDigit(aws, !goal.homeScored, pop)
                    }
                    Side(away, !goal.homeScored, Modifier.weight(1f))
                }
                scorer?.player?.let { p ->
                    Text(
                        buildString {
                            append("⚽ ").append(p)
                            if (scorer.kind == EventKind.PENALTY) append(" (P)")
                            if (scorer.kind == EventKind.OWN_GOAL) append(" (K.K)")
                        },
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.88f),
                        textAlign = TextAlign.Center,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        // gol efekti: golü atan tarafın skorundan dışarı saçılan konfeti
        val seed = goal.at
        Canvas(Modifier.matchParentSize()) {
            val t = burst
            if (t <= 0f || t >= 1f) return@Canvas
            val origin = Offset(size.width / 2 + (if (goal.homeScored) -1 else 1) * 20.dp.toPx(), 62.dp.toPx())
            val rnd = java.util.Random(seed)
            val secs = t * 1.1f
            repeat(26) { i ->
                val angle = Math.toRadians(-90.0 + (rnd.nextDouble() - 0.5) * 220.0)
                val speed = (140 + rnd.nextInt(170)).dp.toPx()
                val g = 420.dp.toPx()
                val x = origin.x + (kotlin.math.cos(angle) * speed * secs).toFloat()
                val y = origin.y + (kotlin.math.sin(angle) * speed * secs).toFloat() + 0.5f * g * secs * secs
                val w = (3 + rnd.nextInt(3)).dp.toPx()
                val col = CONFETTI[i % CONFETTI.size]
                rotate(degrees = rnd.nextInt(360) + t * 540f, pivot = Offset(x, y)) {
                    drawRect(col.copy(alpha = (1f - t) * 0.95f), Offset(x - w / 2, y - w), Size(w, w * 2f))
                }
            }
        }
    }
}

@Composable
private fun ScoreDigit(v: Int?, scored: Boolean, pop: Float) {
    Text(
        v?.toString() ?: "–",
        Modifier.graphicsLayer {
            if (scored) {
                // yeni gol: sayı büyüyüp yerine oturur
                val s = 1f + 0.6f * (1f - pop.coerceIn(0f, 1f)) + 0.08f * (pop - 1f).coerceAtLeast(0f)
                scaleX = s; scaleY = s
            }
        },
        fontSize = 24.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.ExtraBold,
        color = if (scored) SPARK else Color.White,
        maxLines = 1,
    )
}
