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
private val RED_CARD = Color(0xFFD32F2F)
private val PEN_WHITE = Color(0xFFFFFFFF)
private val PEN_INK = Color(0xFF16202B)

/** Maç başına son kırmızı kart / penaltı kararı ([MainViewModel.alerts]); satırlar ve maç sayfası okur */
val LocalMatchAlerts = androidx.compose.runtime.compositionLocalOf<Map<String, MatchAlert>> { emptyMap() }

/**
 * Büyük yazı çekildikten sonra kart, kapanana kadar yanıp söner: üstünde parlayıp sönen açık bir katman ([t] 0..1).
 */
@Composable
private fun BlinkLayer(t: Float, modifier: Modifier) {
    if (t <= 0f) return
    Box(modifier.graphicsLayer { alpha = t * 0.3f }.background(Color.White))
}

/** Yanıp sönme: [ms] boyunca 0 → 1 → 0 (sonsuz canlandırma yok: kart kapanınca biter) */
private suspend fun Animatable<Float, androidx.compose.animation.core.AnimationVector1D>.blinkFor(ms: Long) {
    val end = System.currentTimeMillis() + ms
    while (System.currentTimeMillis() < end - 520) {
        animateTo(1f, tween(260, easing = LinearEasing))
        animateTo(0f, tween(260, easing = LinearEasing))
    }
    snapTo(0f)
}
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

/** Tabela ekranda kalma süresi (büyük "GOL!" yazısı çekildikten sonra) */
private const val SHOW_MS = 3500L

/** Gol olunca önce büyük "GOL!" yazısı kartın tamamını kaplar, sonra çekilip skoru gösterir */
private const val SPLASH_MS = 900L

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
    val splash = remember { Animatable(0f) }
    val blink = remember { Animatable(0f) }
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(Unit) {
        while (true) {
            val next = snapshotFlow { queue.firstOrNull() }.filterNotNull().first()
            queue.remove(next)
            current = next
            slide.snapTo(1f); pop.snapTo(0f); burst.snapTo(0f); splash.snapTo(0f)
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            launch { slide.animateTo(0f, spring(dampingRatio = 0.72f, stiffness = 420f)) }
            launch { splash.animateTo(1f, tween(SPLASH_MS.toInt(), easing = LinearEasing)) }
            launch { delay(SPLASH_MS - 150); pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 380f)) }
            launch { delay(SPLASH_MS - 150); burst.animateTo(1f, tween(1100, easing = LinearEasing)) }
            // "GOL!" çekilince tabela kapanana kadar yanıp söner
            launch { delay(SPLASH_MS); blink.blinkFor(SHOW_MS) }
            delay(SPLASH_MS + SHOW_MS)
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
    GoalBoard(home, away, comp, lv, goal, slide.value, pop.value, burst.value, m?.let { mm -> { onOpen(mm) } }, splash.value, blink.value)
}

/** Gol tabelasının kendisi (canlandırma değerleri dışarıdan: [slide] 1 = gizli, [pop] 0..1, [burst] 0..1, [splash] 0..1 büyük "GOL!" yazısı) */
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
    splash: Float = 1f,
    blink: Float = 0f,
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
                .shadow(12.dp, RoundedCornerShape(18.dp), ambientColor = Color(0xFF0B4D2C), spotColor = Color(0xFF0B4D2C))
                .clip(RoundedCornerShape(18.dp))
                .background(BrandGradient)
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = "Gol! $hName ${hs ?: ""} - ${aws ?: ""} $aName"
                }
                .padding(horizontal = 12.dp, vertical = 7.dp),
        ) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (comp != null) {
                        CompTitle(
                            comp, Modifier.weight(1f),
                            style = MaterialTheme.typography.labelSmall.copy(color = Color.White.copy(alpha = 0.85f)),
                            fontWeight = FontWeight.SemiBold, showLogo = false,
                        )
                    } else Spacer(Modifier.weight(1f))
                    lv?.clock?.takeIf { it.isNotBlank() }?.let {
                        Spacer(Modifier.width(6.dp))
                        Text(it, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = SPARK, maxLines = 1)
                    }
                }
                // takımlar: logo üstte, ad altta (adlara genişlik kalır); takım adı standardı: liste satırı ölçüsü, küçülmez
                Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    @Composable
                    fun Side(team: String, scored: Boolean, m: Modifier) = Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
                        TeamLogo(team, 22.dp)
                        TeamNameText(
                            team, Modifier.padding(top = 2.dp), style = TeamType.row, color = Color.White,
                            fontWeight = if (scored) FontWeight.ExtraBold else FontWeight.SemiBold, textAlign = TextAlign.Center,
                        )
                    }
                    Side(home, goal.homeScored, Modifier.weight(1f))
                    Row(
                        Modifier.padding(horizontal = 4.dp)
                            .background(Color.Black.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
                            .padding(horizontal = 9.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        ScoreDigit(hs, goal.homeScored, pop, 19.sp)
                        Text("-", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.7f))
                        ScoreDigit(aws, !goal.homeScored, pop, 19.sp)
                    }
                    Side(away, !goal.homeScored, Modifier.weight(1f))
                }
            }
        }
        // gol efekti: golü atan tarafın skorundan dışarı saçılan konfeti
        val seed = goal.at
        Canvas(Modifier.matchParentSize()) {
            drawConfetti(Offset(size.width / 2 + (if (goal.homeScored) -1 else 1) * 16.dp.toPx(), 44.dp.toPx()), burst, seed, count = 20, spread = 0.75f)
        }
        // büyük "GOL!" yazısı çekilince tabela kapanana kadar yanıp söner
        BlinkLayer(blink, Modifier.matchParentSize().clip(RoundedCornerShape(18.dp)))
        GoalSplash(splash, Modifier.matchParentSize().clip(RoundedCornerShape(18.dp)))
    }
}

/**
 * Büyük "GOL!" yazısı: bulunduğu kartın tamamını kaplar (yazı kartın boyuna göre büyür), büyükten oturarak gelir,
 * kısa durur, büyüyüp kaybolarak alttaki skoru gösterir. [t] 0..1 ilerleme (1: görünmez).
 */
@Composable
fun GoalSplash(t: Float, modifier: Modifier = Modifier, kind: FxKind = FxKind.GOAL) {
    if (t <= 0f || t >= 1f) return
    val (word, bg, fg) = when (kind) {
        FxKind.GOAL -> Triple("GOL!", SPARK, Color(0xFF0B3A21))
        FxKind.RED -> Triple("KIRMIZI KART!", RED_CARD, Color.White)
        FxKind.PENALTY -> Triple("PENALTI!", PEN_WHITE, PEN_INK)
        FxKind.MISSED -> Triple("PENALTI KAÇTI!", PEN_WHITE, PEN_INK)
    }
    val inP = (t / 0.22f).coerceIn(0f, 1f)
    val outP = ((t - 0.72f) / 0.28f).coerceIn(0f, 1f)
    val ease = 1f - (1f - inP) * (1f - inP) * (1f - inP)
    androidx.compose.foundation.layout.BoxWithConstraints(
        modifier
            .graphicsLayer { alpha = (inP * 2f).coerceAtMost(1f) * (1f - outP) }
            .background(bg),
        contentAlignment = Alignment.Center,
    ) {
        val d = androidx.compose.ui.platform.LocalDensity.current
        // yazı kartın genişliğine sığar ("GOL!" için eskisi gibi genişlik / 3,3)
        val size = with(d) { minOf(maxHeight * 0.72f, maxWidth / (word.length * 0.78f + 0.2f)).toSp() }
        Text(
            word,
            Modifier.graphicsLayer {
                val sc = 1.6f - 0.6f * ease + 0.4f * outP
                scaleX = sc; scaleY = sc
            },
            fontSize = size,
            lineHeight = size,
            fontWeight = FontWeight.ExtraBold,
            color = fg,
            maxLines = 1,
            softWrap = false,
        )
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
    /** büyük "GOL!" yazısı (0..1; 1: çekildi) */
    val splash = Animatable(1f)
    /** büyük yazı çekildikten sonra kartın yanıp sönmesi (0..1) */
    val blink = Animatable(0f)
    var active by mutableStateOf(false)
    var homeScored by mutableStateOf(true)
    /** gol, kırmızı kart ya da penaltı kararı ([homeScored]: olayın tarafı) */
    var kind by mutableStateOf(FxKind.GOAL)
    var seed = 0L
}

/**
 * Skor kartının efekti: gol ([goal]) ya da kırmızı kart / penaltı kararı ([alert]); ikisi birden gelirse yenisi.
 * Önce büyük yazı ("GOL!", "KIRMIZI KART!", "PENALTI!") kartı kaplar, çekilince kart kapanana kadar yanıp söner.
 */
@Composable
fun rememberGoalFx(goal: GoalEvent?, tag: String, ready: Boolean = true, alert: MatchAlert? = null): GoalFx {
    val fx = remember { GoalFx() }
    LaunchedEffect(goal?.at, alert?.at, ready) {
        if (!ready) return@LaunchedEffect
        val ev: MatchAlert = listOfNotNull(goal?.let { MatchAlert(it.at, it.homeScored, FxKind.GOAL) }, alert)
            .maxByOrNull { it.at } ?: return@LaunchedEffect
        if (System.currentTimeMillis() - ev.at < 60_000 && GoalSeen.first("fx|$tag|${ev.kind}|${ev.at}")) {
            fx.homeScored = ev.home
            fx.kind = ev.kind
            fx.seed = ev.at
            fx.pop.snapTo(if (ev.kind == FxKind.GOAL) 0f else 1f); fx.burst.snapTo(0f); fx.splash.snapTo(0f)
            fx.active = true
            try {
                kotlinx.coroutines.coroutineScope {
                    launch { fx.splash.animateTo(1f, tween(SPLASH_MS.toInt(), easing = LinearEasing)) }
                    if (ev.kind == FxKind.GOAL) {
                        launch { delay(SPLASH_MS - 150); fx.pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 380f)) }
                        launch { delay(SPLASH_MS - 150); fx.burst.animateTo(1f, tween(1100, easing = LinearEasing)) }
                    }
                    // kırmızı kart: yalnızca büyük yazı (ardından kırmızı tabela yok; simge takım adının yanında kalır)
                    if (ev.kind == FxKind.RED) delay(SPLASH_MS) else {
                        launch { delay(SPLASH_MS); fx.blink.blinkFor(SHOW_MS) }
                        delay(SPLASH_MS + SHOW_MS)
                    }
                }
            } finally {
                fx.active = false
                fx.blink.snapTo(0f)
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
 * Ekranda görünen maçın golü: önce büyük "GOL!" yazısı satırın / skor kartının tamamını kaplar, çekilince aynı yerde
 * gol kartı (logolar, adlar, golü atan tarafın sarı sayısı, dakika, konfeti) 1,5 saniye görünür (yer kaplamaz,
 * altındaki düzen kaymaz), sonra normal görünüme döner.
 * [compact]: tek satırlık yerler (maç listesi satırı, küçülmüş skor kartı); değilse büyük skor kartı düzeni (golcü yalnızca bunda).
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
        if (fx.active) 1f else 0f, tween(if (fx.active) 120 else 260), label = "gol kartı",
    )
    if (shown <= 0f) return
    val home1 = fx.homeScored
    val kind = fx.kind
    val goal = kind == FxKind.GOAL
    val pop = fx.pop.value
    val word = when (kind) { FxKind.GOAL -> "Gol!"; FxKind.RED -> "Kırmızı kart!"; FxKind.PENALTY -> "Penaltı!"; FxKind.MISSED -> "Penaltı kaçtı!" }
    if (kind == FxKind.RED) {
        // kırmızı kart: tabela yok, yalnızca "KIRMIZI KART!" yazısı kartı kaplayıp kaybolur
        Box(modifier.graphicsLayer { alpha = shown }.clip(shape).semantics {
            liveRegion = LiveRegionMode.Polite
            contentDescription = "$word ${Names.display(if (home1) home else away)}"
        }) { GoalSplash(fx.splash.value, Modifier.matchParentSize(), kind) }
        return
    }
    Box(
        modifier
            .graphicsLayer { alpha = shown }
            .then(if (compact) Modifier else Modifier.shadow(12.dp, shape, ambientColor = Color(0xFF0B4D2C), spotColor = Color(0xFF0B4D2C)))
            .clip(shape)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = "$word ${Names.display(home)} ${live?.home ?: ""} - ${live?.away ?: ""} ${Names.display(away)}"
            },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .background(BrandGradient)
                .goalConfetti(fx, count = if (compact) 18 else 26, spread = if (compact) 0.55f else 0.9f) { sz ->
                    Offset(sz.width / 2 + (if (home1) -1 else 1) * (if (compact) 14 else 20).dp.toPx(), sz.height * 0.5f)
                }
                .padding(horizontal = if (compact) 12.dp else 14.dp, vertical = if (compact) 4.dp else 10.dp),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides Color.White) {
                @Composable
                fun Score(sz: Int, clock: Boolean) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(
                        Modifier.padding(horizontal = 6.dp).background(Color.Black.copy(alpha = 0.22f), RoundedCornerShape(10.dp))
                            .padding(horizontal = if (sz > 24) 12.dp else 9.dp, vertical = 1.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        ScoreDigit(live?.home, goal && home1, pop, sz.sp)
                        Text(" - ", fontSize = (sz * 0.8f).sp, fontWeight = FontWeight.Bold, color = Color.White.copy(alpha = 0.7f))
                        ScoreDigit(live?.away, goal && !home1, pop, sz.sp)
                    }
                    if (clock) live?.clock?.takeIf { it.isNotBlank() }?.let {
                        Text(
                            it, Modifier.padding(top = 2.dp),
                            style = if (sz > 24) MaterialTheme.typography.labelLarge else MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold, color = SPARK, maxLines = 1,
                        )
                    }
                }
                if (compact) {
                    // kartın içi tamamen dolar: alçak yerde (küçülmüş skor kartı) tek satır, satır yüksekliği yetiyorsa
                    // logolar, adlar ve skor (dakika skorun altında)
                    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        if (maxHeight < 50.dp) {
                            // tek satırda iki ad sığmaz (kesilirdi): logolar skorun yanında, kalan yerde golü atan takım
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                TeamLogo(home, 22.dp)
                                Score(18, clock = false)
                                TeamLogo(away, 22.dp)
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    kindMark(kind) + Names.display(if (home1) home else away),
                                    Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold,
                                    color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                live?.clock?.takeIf { it.isNotBlank() }?.let {
                                    Spacer(Modifier.width(6.dp))
                                    Text(it, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = SPARK, maxLines = 1)
                                }
                            }
                        } else {
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                TeamLogo(home, 24.dp)
                                Spacer(Modifier.width(8.dp))
                                TeamNameText(home, Modifier.weight(1f), style = TeamType.row, color = Color.White,
                                    fontWeight = if (home1) FontWeight.ExtraBold else FontWeight.SemiBold)
                                Score(20, clock = true)
                                TeamNameText(away, Modifier.weight(1f), style = TeamType.row, color = Color.White, textAlign = TextAlign.End,
                                    fontWeight = if (!home1) FontWeight.ExtraBold else FontWeight.SemiBold)
                                Spacer(Modifier.width(8.dp))
                                TeamLogo(away, 24.dp)
                            }
                        }
                    }
                } else {
                    val scorer = scorerOf(live, home1)
                    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceEvenly) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            @Composable
                            fun Side(team: String, scored: Boolean, m: Modifier) = Column(m, horizontalAlignment = Alignment.CenterHorizontally) {
                                TeamLogo(team, 44.dp)
                                // büyük yazı ayarında başlık ölçüsü tek kelimelik adı keserdi: liste ölçüsü (ad küçülmez, kesilmez)
                                val big = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
                                TeamNameText(team, Modifier.padding(top = 4.dp), style = if (big) TeamType.row else TeamType.title, color = Color.White, maxLines = 2,
                                    fontWeight = if (scored) FontWeight.ExtraBold else FontWeight.SemiBold, textAlign = TextAlign.Center)
                            }
                            Side(home, home1, Modifier.weight(1f))
                            Score(32, clock = true)
                            Side(away, !home1, Modifier.weight(1f))
                        }
                        if (goal) scorer?.player?.let { p ->
                            Text(
                                "⚽ $p" + scorerTag(scorer.kind), style = MaterialTheme.typography.labelLarge,
                                color = Color.White.copy(alpha = 0.9f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        } else {
                            // kırmızı kartta kartı gören oyuncu, penaltıda penaltı kazanan takım
                            Text(
                                (if (kind == FxKind.MISSED) "Penaltı kaçtı · " else "Penaltı · ") + Names.display(if (home1) home else away),
                                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                                color = Color.White.copy(alpha = 0.95f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
        // büyük yazı çekilince kart kapanana kadar yanıp söner
        BlinkLayer(fx.blink.value, Modifier.matchParentSize())
        GoalSplash(fx.splash.value, Modifier.matchParentSize(), kind)
    }
}

private fun kindMark(k: FxKind) = when (k) {
    FxKind.GOAL -> ""
    FxKind.RED -> ""
    FxKind.PENALTY -> "Penaltı · "
    FxKind.MISSED -> "Penaltı kaçtı · "
}

private fun scorerTag(k: EventKind) = when (k) {
    EventKind.PENALTY -> " (P)"
    EventKind.OWN_GOAL -> " (K.K)"
    else -> ""
}
