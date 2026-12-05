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
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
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

/**
 * Şu an ekranda görünen maçlar (maç satırları ve açık maç sayfası kaydeder). Görünen maçın golü alttan tabelayla
 * gösterilmez; efekt o maçın kendi satırında / skor kartında oynar.
 */
object OnScreen {
    private val shown = java.util.concurrent.ConcurrentHashMap<Any, String>()
    fun set(token: Any, key: String?) { if (key == null) shown.remove(token) else shown[token] = key }
    fun has(key: String): Boolean = shown.containsValue(key)
}

/** Bu öğe ekranda (kırpılmış hâliyle bile) görünüyorsa [key] maçı görünür sayılır */
@Composable
fun Modifier.markOnScreen(key: String): Modifier {
    val token = remember { Any() }
    androidx.compose.runtime.DisposableEffect(key) { onDispose { OnScreen.set(token, null) } }
    return onGloballyPositioned {
        val b = it.boundsInWindow()
        OnScreen.set(token, if (it.isAttached && b.width > 0f && b.height > 0f) key else null)
    }
}

/** Tabela ekranda kalma süresi (kayarak gelişten sonra) */
private const val SHOW_MS = 1500L

/**
 * Uygulamanın her sayfasında, herhangi bir canlı maçta gol olunca alttan küçük bir skor tabelası çıkar (gol efektiyle),
 * 1,5 saniye sonra kayarak kapanır. Aynı anda birden çok gol varsa sırayla gösterilir; her gol bir kez.
 * Açık olan maçın kendi golü gösterilmez (o sayfadaki skor kartı kutlar). Dokununca maç açılır.
 */
@Composable
fun BoxScope.GoalToast(
    engine: Engine,
    goals: Map<String, GoalEvent>,
    live: Map<String, LiveScore>,
    /** şu an açık olan maçın anahtarı (onun golü tabelada gösterilmez) */
    skip: String?,
    onOpen: (com.mactahmin.app.core.Match) -> Unit,
) {
    val queue = remember { mutableStateListOf<Pair<String, GoalEvent>>() }
    LaunchedEffect(goals) {
        val now = System.currentTimeMillis()
        // başka sayfadayken olmuş eski goller sonradan gösterilmez
        goals.entries.filter { now - it.value.at < 20_000 }.sortedBy { it.value.at }.forEach { (k, g) ->
            // ekranda görünen maç (satırı ya da açık sayfası): tabela yok, efekt kendi yerinde
            if (GoalSeen.first("toast|$k|${g.at}") && k != skip && !OnScreen.has(k)) queue.add(k to g)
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
    val parts = key.split('|')
    val m = runCatching {
        engine.calendar[java.time.LocalDate.parse(parts[1])]?.firstOrNull { it.key == key }
    }.getOrNull()
    val home = m?.home ?: parts.takeIf { it.size == 4 }?.get(2) ?: return
    val away = m?.away ?: parts.takeIf { it.size == 4 }?.get(3) ?: return
    val comp = m?.comp
    val lv = live[key]
    GoalBoard(home, away, comp, lv, goal, slide.value, pop.value, burst.value, m?.let { mm -> { onOpen(mm) } })
}

/** Gol tabelasının kendisi (canlandırma değerleri dışarıdan: [slide] 1 = gizli, [pop] 0..1, [burst] 0..1) */
@Composable
internal fun BoxScope.GoalBoard(
    home: String,
    away: String,
    comp: com.mactahmin.app.core.Competition?,
    lv: LiveScore?,
    goal: GoalEvent,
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
                    contentDescription = "Gol! $hName ${hs ?: ""} - ${aws ?: ""} $aName"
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
            }
        }
        // gol efekti: golü atan tarafın skorundan dışarı saçılan konfeti
        val seed = goal.at
        Canvas(Modifier.matchParentSize()) {
            drawConfetti(Offset(size.width / 2 + (if (goal.homeScored) -1 else 1) * 20.dp.toPx(), 62.dp.toPx()), burst, seed)
        }
    }
}

/** Golü atan tarafın skorundan saçılan konfeti ([t] 0..1 canlandırma ilerlemesi; aynı [seed] hep aynı desen) */
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawConfetti(origin: Offset, t: Float, seed: Long, count: Int = 26, spread: Float = 1f) {
    if (t <= 0f || t >= 1f) return
    val rnd = java.util.Random(seed)
    val secs = t * 1.1f
    repeat(count) { i ->
        val angle = Math.toRadians(-90.0 + (rnd.nextDouble() - 0.5) * 220.0)
        val speed = (140 + rnd.nextInt(170)).dp.toPx() * spread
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

/**
 * Skor kartlarındaki gol kutlaması (maç sayfasındaki büyük ve küçük skor kartı): golü atan tarafın sayısı büyüyüp
 * yerine oturur, kısa süre "GOL!" rozeti görünür, skordan konfeti saçılır. Her gol her kartta bir kez.
 */
@androidx.compose.runtime.Stable
class GoalFx {
    val pop = Animatable(1f)
    val burst = Animatable(0f)
    var active by mutableStateOf(false)
    var homeScored by mutableStateOf(true)
    var seed = 0L

    /** sayının ölçeği (golü atan taraf için) */
    fun scale(home: Boolean): Float =
        if (!active || home != homeScored) 1f else 1f + 0.6f * (1f - pop.value.coerceIn(0f, 1f)) + 0.08f * (pop.value - 1f).coerceAtLeast(0f)
}

@Composable
fun rememberGoalFx(goal: GoalEvent?, tag: String, ready: Boolean = true): GoalFx {
    val fx = remember { GoalFx() }
    LaunchedEffect(goal?.at, ready) {
        if (!ready) return@LaunchedEffect
        val g = goal ?: return@LaunchedEffect
        if (System.currentTimeMillis() - g.at < 60_000 && GoalSeen.first("fx|$tag|${g.at}")) {
            fx.homeScored = g.homeScored
            fx.seed = g.at
            fx.pop.snapTo(0f); fx.burst.snapTo(0f)
            fx.active = true
            try {
                kotlinx.coroutines.coroutineScope {
                    launch { fx.pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 380f)) }
                    launch { fx.burst.animateTo(1f, tween(1100, easing = LinearEasing)) }
                    delay(250 + SHOW_MS)
                }
            } finally {
                fx.active = false
            }
        }
    }
    return fx
}

/** Konfeti bu öğenin üstüne, [origin] noktasından (öğenin boyutuna göre) çizilir */
fun Modifier.goalConfetti(
    fx: GoalFx, count: Int = 22, spread: Float = 0.8f,
    origin: androidx.compose.ui.unit.Density.(Size) -> Offset = { Offset(it.width / 2, it.height / 2) },
): Modifier =
    drawWithContent {
        drawContent()
        if (fx.active) drawConfetti(origin(size), fx.burst.value, fx.seed, count, spread)
    }

/** "⚽ GOL!" rozeti (sarı hap): kutlama sırasında patlar gibi belirir */
@Composable
fun GoalPill(fx: GoalFx, modifier: Modifier = Modifier, small: Boolean = false) {
    Text(
        "⚽ GOL!",
        modifier
            .graphicsLayer {
                val p = fx.pop.value
                val sc = 0.4f + 0.6f * p
                scaleX = sc; scaleY = sc; alpha = p.coerceIn(0f, 1f)
            }
            .background(SPARK, RoundedCornerShape(50))
            .padding(horizontal = if (small) 7.dp else 9.dp, vertical = if (small) 1.dp else 2.dp),
        color = Color(0xFF0B3A21),
        fontSize = if (small) 11.sp else 13.sp,
        lineHeight = if (small) 14.sp else 16.sp,
        fontWeight = FontWeight.ExtraBold,
        maxLines = 1,
        softWrap = false,
    )
}

@Composable
private fun ScoreDigit(v: Int?, scored: Boolean, pop: Float, size: androidx.compose.ui.unit.TextUnit = 24.sp) {
    Text(
        v?.toString() ?: "–",
        Modifier.graphicsLayer {
            if (scored) {
                // yeni gol: sayı büyüyüp yerine oturur
                val s = 1f + 0.6f * (1f - pop.coerceIn(0f, 1f)) + 0.08f * (pop - 1f).coerceAtLeast(0f)
                scaleX = s; scaleY = s
            }
        },
        fontSize = size,
        lineHeight = size * 1.18f,
        fontWeight = FontWeight.ExtraBold,
        color = if (scored) SPARK else Color.White,
        maxLines = 1,
    )
}

/** Golü atan: canlı verideki son gol olayı (olay listesi skordan geç gelebilir: o zaman null, yalnızca "GOL!") */
fun scorerOf(lv: LiveScore?, homeScored: Boolean): com.mactahmin.app.core.MatchEvent? =
    lv?.events?.lastOrNull { it.kind == EventKind.GOAL || it.kind == EventKind.PENALTY || it.kind == EventKind.OWN_GOAL }
        ?.takeIf { it.kind == EventKind.OWN_GOAL || it.home == homeScored }

/**
 * Ekranda görünen maçın golü: alttan çıkan gol kartının aynısı, maçın kendi satırının / skor kartının üstünde, aynı yerde
 * 1,5 saniye görünür (yer kaplamaz, altındaki düzen kaymaz), sonra normal görünüme döner.
 * [compact]: tek satırlık yerler (maç listesi satırı, küçülmüş skor kartı); değilse büyük skor kartı düzeni.
 */
@Composable
fun GoalOverlay(
    fx: GoalFx,
    home: String,
    away: String,
    live: LiveScore?,
    compact: Boolean,
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(if (compact) 14.dp else 22.dp),
) {
    val shown by androidx.compose.animation.core.animateFloatAsState(
        if (fx.active) 1f else 0f, tween(if (fx.active) 180 else 260), label = "gol kartı",
    )
    if (shown <= 0f) return
    val home1 = fx.homeScored
    val scorer = scorerOf(live, home1)
    val pop = fx.pop.value
    Box(
        modifier
            .graphicsLayer {
                alpha = shown
                val s = 0.94f + 0.06f * shown
                scaleX = s; scaleY = s
            }
            .shadow(if (compact) 0.dp else 12.dp, shape, ambientColor = Color(0xFF0B4D2C), spotColor = Color(0xFF0B4D2C))
            .clip(shape)
            .background(BrandGradient)
            .goalConfetti(fx, count = if (compact) 18 else 26, spread = if (compact) 0.55f else 0.9f) { sz ->
                Offset(sz.width / 2 + (if (home1) -1 else 1) * (if (compact) 14 else 20).dp.toPx(), sz.height * (if (compact) 0.62f else 0.52f))
            }
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = "Gol! ${Names.display(home)} ${live?.home ?: ""} - ${live?.away ?: ""} ${Names.display(away)}"
            }
            .padding(horizontal = if (compact) 12.dp else 14.dp, vertical = if (compact) 4.dp else 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) {
            if (compact) {
                // kartın içi tamamen dolar: alçak yerde (küçülmüş skor kartı) tek satır, satır yüksekliği yetiyorsa iki satır
                // (üstte GOL! ve dakika, altta logolar, adlar, skor), satırlar yüksekliğe eşit yayılır; golcü yalnızca büyük kartta
                androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
                    val oneLine = maxHeight < 50.dp
                    @Composable
                    fun Score(sz: Int) = Row(
                        Modifier.padding(horizontal = 6.dp).background(Color.Black.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 9.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ScoreDigit(live?.home, home1, pop, sz.sp)
                        Text(" - ", fontSize = (sz - 3).sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.7f))
                        ScoreDigit(live?.away, !home1, pop, sz.sp)
                    }
                    @Composable
                    fun Teams(logo: androidx.compose.ui.unit.Dp, sz: Int, m: Modifier) = Row(m, verticalAlignment = Alignment.CenterVertically) {
                        TeamLogo(home, logo)
                        Spacer(Modifier.width(6.dp))
                        TeamNameText(home, Modifier.weight(1f), style = TeamType.row, color = Color.White,
                            fontWeight = if (home1) FontWeight.ExtraBold else FontWeight.SemiBold)
                        Score(sz)
                        TeamNameText(away, Modifier.weight(1f), style = TeamType.row, color = Color.White, textAlign = TextAlign.End,
                            fontWeight = if (!home1) FontWeight.ExtraBold else FontWeight.SemiBold)
                        Spacer(Modifier.width(6.dp))
                        TeamLogo(away, logo)
                    }
                    @Composable
                    fun Clock() = live?.clock?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = SPARK, maxLines = 1)
                    }
                    if (oneLine) {
                        // tek satırda iki ad sığmaz (kesilirdi): logolar skorun yanında, kalan yerde golü atan takım
                        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                            GoalPill(fx, small = true)
                            Spacer(Modifier.width(8.dp))
                            TeamLogo(home, 22.dp)
                            Score(18)
                            TeamLogo(away, 22.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                Names.display(if (home1) home else away),
                                Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold,
                                color = Color.White.copy(alpha = 0.95f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.width(6.dp))
                            Clock()
                        }
                    } else {
                        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                GoalPill(fx, small = true)
                                Spacer(Modifier.weight(1f))
                                Clock()
                            }
                            Teams(22.dp, 19, Modifier.fillMaxWidth())
                        }
                    }
                }
            } else {
                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GoalPill(fx)
                        live?.clock?.takeIf { it.isNotBlank() }?.let {
                            Spacer(Modifier.width(8.dp))
                            Text(it, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = SPARK, maxLines = 1)
                        }
                    }
                    Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        @Composable
                        fun Side(team: String, scored: Boolean, m: Modifier) = Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
                            TeamLogo(team, 40.dp)
                            // büyük yazı ayarında başlık ölçüsü tek kelimelik adı keserdi: liste ölçüsü (ad küçülmez, kesilmez)
                            val big = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
                            TeamNameText(team, Modifier.padding(top = 4.dp), style = if (big) TeamType.row else TeamType.title, color = Color.White, maxLines = 2,
                                fontWeight = if (scored) FontWeight.ExtraBold else FontWeight.SemiBold, textAlign = TextAlign.Center)
                        }
                        Side(home, home1, Modifier.weight(1f))
                        Row(
                            Modifier.padding(horizontal = 6.dp).background(Color.Black.copy(alpha = 0.22f), RoundedCornerShape(12.dp))
                                .padding(horizontal = 12.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            ScoreDigit(live?.home, home1, pop, 30.sp)
                            Text(" - ", fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.7f))
                            ScoreDigit(live?.away, !home1, pop, 30.sp)
                        }
                        Side(away, !home1, Modifier.weight(1f))
                    }
                    scorer?.player?.let { p ->
                        Text(
                            "⚽ $p" + scorerTag(scorer.kind), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.labelLarge,
                            color = Color.White.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

private fun scorerTag(k: EventKind) = when (k) {
    EventKind.PENALTY -> " (P)"
    EventKind.OWN_GOAL -> " (K.K)"
    else -> ""
}
