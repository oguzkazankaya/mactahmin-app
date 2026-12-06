package com.mactahmin.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.ui.draw.shadow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.isSpecified
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mactahmin.app.core.EventKind
import com.mactahmin.app.core.LineupPlayer
import com.mactahmin.app.core.Lineups
import com.mactahmin.app.core.MatchEvent
import com.mactahmin.app.core.TeamLineup
import kotlin.math.sqrt
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import kotlinx.coroutines.launch

// ---------------------------------------------------------------------------------------------
// Forma renkleri: takımın veri kaynağındaki forma renkleri; iki takım birbirine çok yakınsa deplasman ikinci rengine geçer.

private class Kit(val fill: Color, val text: Color)

private val DEFAULT_HOME = Color(0xFFF4F4F4)
private val DEFAULT_AWAY = Color(0xFF1F3A5F)

private fun hexColor(h: String?): Color? = h?.toLongOrNull(16)?.let { Color(0xFF000000L or it) }

private fun luminance(c: Color) = 0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue

private fun distance(a: Color, b: Color): Float {
    val dr = a.red - b.red; val dg = a.green - b.green; val db = a.blue - b.blue
    return sqrt(dr * dr + dg * dg + db * db)
}

private fun kitOf(c: Color) = Kit(c, if (luminance(c) > 0.58f) Color(0xFF151515) else Color.White)

/** iki forma sahada ayırt edilir mi: belirgin açık-koyu farkı ya da çok farklı renk (kırmızı / mavi gibi) */
private fun distinct(a: Color, b: Color) =
    (distance(a, b) >= 0.5f && kotlin.math.abs(luminance(a) - luminance(b)) >= 0.3f) || distance(a, b) >= 0.75f

private class Kits(val home: Kit, val away: Kit, val homeKeeper: Kit, val awayKeeper: Kit)

/** Kaleci formaları: iki takımdan da en çok ayrışan iki renk */
private val KEEPER_COLORS = listOf(Color(0xFFF2C94C), Color(0xFF7FD3C3), Color(0xFFF08A5D), Color(0xFFB39DDB), Color(0xFF9CCC65))

private fun kits(home: TeamLineup, away: TeamLineup): Kits {
    val h = hexColor(home.color) ?: DEFAULT_HOME
    var a = hexColor(away.color) ?: DEFAULT_AWAY
    if (!distinct(h, a)) {
        a = hexColor(away.altColor)?.takeIf { distinct(h, it) }
            ?: if (luminance(h) > 0.5f) DEFAULT_AWAY else DEFAULT_HOME
    }
    val keepers = KEEPER_COLORS.sortedByDescending { minOf(distance(it, h), distance(it, a), distance(it, GRASS_DARK)) }
    return Kits(kitOf(h), kitOf(a), kitOf(keepers[0]), kitOf(keepers[1]))
}

/** "67'" / "90'+3'" -> sıralama için dakika */
private fun minuteValue(s: String?): Int =
    s?.split('+')?.sumOf { part -> part.filter { it.isDigit() }.toIntOrNull() ?: 0 } ?: Int.MAX_VALUE

/**
 * Maç kadroları: [loading] yükleniyor, kadrolar açıklanmadıysa bilgi kartı.
 * Üstte takım seçici; seçilen takımın dizilişi biliniyorsa saha görünümü (fotoğraf / forma numarası, gol, kart,
 * değişiklik dakikası) ve altında yedekleri, bilinmiyorsa kadro listesi. [events] gol ve kart işaretleri için.
 */
@Composable
fun LineupsSection(
    homeName: String,
    awayName: String,
    loading: Boolean,
    lineups: Lineups?,
    events: List<MatchEvent>,
    /** oyuncu kimliği -> puan (0-10); [matchRatings] doğruysa bu maçtaki puan, değilse sezon ortalaması */
    ratings: Map<String, Double> = emptyMap(),
    matchRatings: Boolean = false,
    /** oyuncuların bu maçtaki istatistikleri: oyuncuya dokununca maç kartı açılır (yoksa oyuncu sayfası) */
    pstats: Map<String, com.mactahmin.app.core.PlayerMatchStats> = emptyMap(),
    /** kadrolar açıklanmadı: [lineups] muhtemel 11 (sahanın sol altında "Muhtemel 11" etiketi) */
    expected: Boolean = false,
    /** ilk gösterilen takım: 0 ev sahibi, 1 deplasman */
    initialTeam: Int = 0,
    /** seçili takım dışarıdan verilirse seçici burada çizilmez (maç sayfasında listenin üstünde sabit duran [TeamSwitch]) */
    team: Int? = null,
    /** kadro yana kaydırılınca takım değişir: [team] dışarıdan verildiyse bununla bildirilir */
    onTeam: ((Int) -> Unit)? = null,
    /** eksikler (ev, deplasman; sakat / cezalı / şüpheli); maç bilgisi yoksa null */
    absences: Pair<List<com.mactahmin.app.data.Absence>, List<com.mactahmin.app.data.Absence>>? = null,
    /** API takım kimlikleri (ev, deplasman): eksik oyuncuya dokununca oyuncu sayfası için */
    absenceTeams: Pair<String?, String?> = null to null,
    /** maç oynandı: eksikler "Maçta olmayanlar" başlığıyla */
    played: Boolean = false,
) {
    var sheet by remember { mutableStateOf<Pair<LineupPlayer, Boolean>?>(null) }
    var ownSide by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(initialTeam) }
    val side = team ?: ownSide
    val outer = LocalOpenPlayer.current
    when {
        loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        lineups == null || !lineups.announced -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            InfoCard(
                if (lineups == null) "Kadro bilgisi alınamadı (internet bağlantısını kontrol et)."
                else "Kadrolar henüz açıklanmadı. Genelde maçtan yaklaşık 1 saat önce açıklanır; açıklanınca burada görünecek.",
            )
            // kadro yokken de eksikler görünsün (iki takım birlikte)
            absences?.let { (h, a) -> AbsencesCard(homeName, awayName, absenceTeams.first, absenceTeams.second, h, a, played) }
        }
        else -> {
            val k = remember(lineups) { kits(lineups.home, lineups.away) }
            val hk = k.home
            val ak = k.away
            val he = remember(events) { playerEvents(events, true) }
            val ae = remember(events) { playerEvents(events, false) }
            val hr = remember(lineups) { lineups.home.pitchRows() }
            val ar = remember(lineups) { lineups.away.pitchRows() }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // maç istatistiği olan oyuncuya dokununca maç kartı; olmayan oyuncu (ya da kart içinden) oyuncu sayfası
                val open: ((String, String?, String) -> Unit)? = if (pstats.isEmpty()) outer else { id, team, name ->
                    val p = (lineups.home.players + lineups.away.players).firstOrNull { it.id == id }
                    if (p != null && id in pstats) sheet = p to (team == lineups.home.teamId) else outer?.invoke(id, team, name)
                }
                // maçın oyuncusu: biten maçta bu maçın en yüksek puanlı oyuncusu (kadroda altın çerçeveyle)
                val motm = remember(lineups, ratings, played, matchRatings, expected) {
                    if (played && matchRatings && !expected) manOfTheMatch(lineups, ratings)?.first?.id else null
                }
              androidx.compose.runtime.CompositionLocalProvider(LocalRatings provides ratings, LocalOpenPlayer provides open, LocalMotm provides motm) {
                // iki takımın kadrosu ve yedekleri seçiciyle ayrı ayrı
                if (team == null) TeamSwitch(homeName, awayName, side) { ownSide = it }
                val select: (Int) -> Unit = { if (team == null) ownSide = it else onTeam?.invoke(it) }
                SwipeTeams(side, select) {
                val home = side == 0
                val name = if (home) homeName else awayName
                val tl = if (home) lineups.home else lineups.away
                val kit = if (home) hk else ak
                val keeper = if (home) k.homeKeeper else k.awayKeeper
                val ev = if (home) he else ae
                if (hr != null && ar != null) {
                    TeamPitchCard(name, tl, if (home) hr else ar, kit, keeper, ev, expected)
                    BenchCard(name, tl, kit, keeper, ev)
                } else {
                    ListCard(name, tl, kit, keeper, ev)
                }
                absences?.let { (h, a) ->
                    TeamAbsencesCard(if (home) absenceTeams.first else absenceTeams.second, if (home) h else a, played)
                }
                }
              }
                if (pstats.isNotEmpty()) {
                    Text(
                        "Oyuncunun bu maçtaki istatistikleri için üzerine dokun.",
                        Modifier.padding(horizontal = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (motm != null) {
                    Text(
                        "★ Altın çerçeveli oyuncu maçın oyuncusu (maçın en yüksek puanı).",
                        Modifier.padding(horizontal = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (ratings.isNotEmpty()) {
                    Text(
                        if (matchRatings) "Puanlar: oyuncuların bu maçtaki puanı (0-10)"
                        else "Puanlar: oyuncuların bu sezonki ortalama maç puanı (0-10)",
                        Modifier.padding(horizontal = 6.dp),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    sheet?.let { (p, home) ->
        PlayerMatchSheet(
            p, pstats[p.id], ratings[p.id], if (home) homeName else awayName,
            onDismiss = { sheet = null },
            onProfile = if (outer != null) { { sheet = null; outer(p.id, if (home) lineups?.home?.teamId else lineups?.away?.teamId, p.name) } } else null,
        )
    }
}

private val NOTE_NEW = Color(0xFF1F6FD1)
private val NOTE_DOUBT = Color(0xFFE08A00)

// ---------------------------------------------------------------------------------------------
// Saha

/** Kadrolar sekmesinde takım seçici: logo + ad, seçili takım marka yeşilinin açık tonunda */
@Composable
fun TeamSwitch(homeName: String, awayName: String, selected: Int, onSelect: (Int) -> Unit) {
    val cs = MaterialTheme.colorScheme
    SoftCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(5.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf(homeName, awayName).forEachIndexed { i, team ->
                val on = i == selected
                Row(
                    Modifier.weight(1f).clip(RoundedCornerShape(50))
                        .background(if (on) cs.primary.copy(alpha = 0.13f) else Color.Transparent)
                        .clickable(onClickLabel = team) { onSelect(i) }
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    TeamLogo(team, 20.dp)
                    Spacer(Modifier.width(7.dp))
                    TeamNameText(
                        team,
                        Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Medium,
                        color = if (on) cs.primary else cs.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/**
 * Kadro yana kaydırılarak takım değiştirilir: sola kaydırınca deplasman, sağa kaydırınca ev sahibi. Kaydırma yalnızca
 * gidilecek takım varsa yakalanır; yoksa (ör. deplasmandayken sola) sayfanın sekmeleri kayar.
 */
@Composable
private fun SwipeTeams(side: Int, onSelect: (Int) -> Unit, content: @Composable () -> Unit) {
    val shift = remember { Animatable(0f) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val sideNow by androidx.compose.runtime.rememberUpdatedState(side)
    val select by androidx.compose.runtime.rememberUpdatedState(onSelect)
    var width by remember { mutableStateOf(1) }
    Column(
        Modifier
            .fillMaxWidth()
            .onSizeChanged { width = it.width.coerceAtLeast(1) }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    var dir = 0
                    // kaydırma yalnızca gidilecek takım varsa yakalanır (yoksa sekmeler kayar)
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                        val d = if (over < 0) 1 else -1
                        val target = sideNow + d
                        if (target in 0..1) { dir = d; change.consume() }
                    } ?: return@awaitEachGesture
                    var x = 0f
                    val ok = horizontalDrag(drag.id) { ch ->
                        x += ch.positionChange().x
                        ch.consume()
                        // yalnızca seçilen yöne doğru izler (geri çekilince yerine döner)
                        val v = if (dir == 1) x.coerceAtMost(0f) else x.coerceAtLeast(0f)
                        scope.launch { shift.snapTo(v) }
                    }
                    scope.launch {
                        if (ok && kotlin.math.abs(x) > width * 0.18f && (x < 0) == (dir == 1)) {
                            // yeni takım karşı kenardan girer
                            select(sideNow + dir)
                            shift.snapTo(width * 0.35f * dir)
                            shift.animateTo(0f, androidx.compose.animation.core.spring(dampingRatio = 0.85f, stiffness = 500f))
                        } else shift.animateTo(0f, androidx.compose.animation.core.spring(stiffness = 600f))
                    }
                }
            }
            .graphicsLayer {
                translationX = shift.value
                alpha = 1f - (kotlin.math.abs(shift.value) / width).coerceIn(0f, 1f) * 0.6f
            },
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

/** Tek takımın sahası: kaleci altta, takım yukarı hücum eder; hatlar sahanın tamamına yayılır */
@Composable
private fun TeamPitchCard(
    name: String,
    lineup: TeamLineup,
    rows: List<List<LineupPlayer>>,
    kit: Kit,
    keeperKit: Kit,
    events: List<MatchEvent>,
    /** kadro açıklanmadı: sahanın sol altında "Muhtemel 11" etiketi */
    expected: Boolean = false,
) {
    SoftCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(bottom = 10.dp)) {
            TeamBar(name, lineup.formation, kit)
            BoxWithConstraints(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp).clip(RoundedCornerShape(18.dp)),
            ) {
                val w = maxWidth
                val density = LocalDensity.current
                // hatlar arası boşluk oyuncu işaretinin gerçek boyundan (PitchPlayer ile aynı ölçüler): yukarı yuvarlağın yarısı +
                // rozet payı, aşağı yuvarlağın yarısı + ad etiketi (büyük yazıda en çok %15); bir hattın adı sonraki hattın fotoğrafına değmez
                val n = rows.size.coerceAtLeast(2)
                val fsc = minOf(density.fontScale, 1.15f)
                fun above(sc: Float) = 38.dp * sc / 2 + 5.dp
                fun below(sc: Float) = 38.dp * sc / 2 + 5.dp + 13.dp * sc * fsc + 3.dp
                fun rowNeed(sc: Float) = above(sc) + below(sc) + 10.dp
                fun minH(sc: Float) = rowNeed(sc) * n + 24.dp
                val natural = maxOf(w * 1.25f, minH(1f))
                // saha ekrana sığsın: görünen yükseklikten takım şeridi, seçici ve kenar boşlukları düşülür
                val viewport = LocalViewportHeight.current
                val bar = 24.dp + maxOf(24.dp, with(density) { TeamType.title.lineHeight.toDp() })
                val fit = if (viewport.isSpecified) viewport - bar - 96.dp else natural
                var s = 1f
                while (s > 0.7f && minH(s) > fit) s = (s - 0.05f).coerceAtLeast(0.7f)
                val h = maxOf(minH(s), minOf(fit, natural))
                Box(Modifier.fillMaxWidth().height(h)) {
                    PitchCanvas(Modifier.fillMaxSize())
                    // kaleci kale önünde, forvetler rakip ceza sahasının önünde
                    val bottom = h - below(s) - 8.dp
                    val top = above(s) + h * 0.1f
                    rows.forEachIndexed { r, row ->
                        val y = bottom - (bottom - top) * (r / (rows.size - 1).coerceAtLeast(1).toFloat())
                        row.forEachIndexed { i, p ->
                            PitchPlayer(p, lineup.teamId, events, if (r == 0) keeperKit else kit, xOf(w, i, row.size), y, slotOf(w, row.size), row.size >= 4, s)
                        }
                    }
                    if (expected) {
                        Text(
                            "Muhtemel 11",
                            Modifier.align(Alignment.BottomStart).padding(8.dp)
                                .background(Color.Black.copy(alpha = 0.32f), RoundedCornerShape(50))
                                .padding(horizontal = 10.dp, vertical = 4.dp),
                            color = Color.White,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

/** Hattaki i. oyuncunun yatay konumu: iki kişilik hatlar ortaya yakın, kalabalık hatlar kenara yayılır */
private fun xOf(w: Dp, i: Int, n: Int): Dp =
    if (n <= 2) w * ((i + 1f) / (n + 1f))
    else 8.dp + (w - 16.dp) * ((i + 0.5f) / n)

/** Bir oyuncuya düşen genişlik (ad etiketi için): komşu adlar birbirine girmez */
private fun slotOf(w: Dp, n: Int): Dp = minOf(92.dp, (w - 16.dp) / n.coerceAtLeast(1) - 4.dp)

@Composable
private fun TeamBar(team: String, formation: String?, kit: Kit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TeamLogo(team, 24.dp)
        Spacer(Modifier.width(10.dp))
        TeamNameText(team, Modifier.weight(1f), style = TeamType.title)
        if (formation != null) {
            Spacer(Modifier.width(8.dp))
            Row(
                // diziliş hapı marka yeşilinin açık tonunda (temanın vurgu rengi)
                Modifier.background(MaterialTheme.colorScheme.primary.copy(alpha = if (isDarkTheme()) 0.2f else 0.1f), RoundedCornerShape(50))
                    .padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // forma rengi (sahadaki işaretlerin rengi)
                Box(
                    Modifier.size(10.dp).background(kit.fill, CircleShape)
                        .then(if (luminance(kit.fill) > 0.85f) Modifier.background(Color.Black.copy(alpha = 0.08f), CircleShape) else Modifier),
                )
                Spacer(Modifier.width(6.dp))
                Text(formation, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

private val GRASS_DARK = Color(0xFF16703F)
private val GRASS_LIGHT = Color(0xFF1F8A4E)
/** ad etiketindeki forma numarası (marka yeşilinin koyusu) */
private val PITCH_NUMBER = Color(0xFF0B6B38)

@Composable
private fun PitchCanvas(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        // çim: yumuşak dikey geçiş üzerinde ince şeritler
        drawRect(Brush.verticalGradient(listOf(GRASS_LIGHT, GRASS_DARK, GRASS_LIGHT)))
        val stripes = 12
        for (i in 0 until stripes step 2) {
            drawRect(Color.White.copy(alpha = 0.045f), topLeft = Offset(0f, h * i / stripes), size = Size(w, h / stripes))
        }
        val line = Color.White.copy(alpha = 0.32f)
        val sw = 1.5.dp.toPx()
        val stroke = Stroke(width = sw)
        val m = 8.dp.toPx()
        drawRoundRect(line, topLeft = Offset(m, m), size = Size(w - 2 * m, h - 2 * m), cornerRadius = CornerRadius(3.dp.toPx()), style = stroke)
        drawLine(line, Offset(m, h / 2), Offset(w - m, h / 2), strokeWidth = sw)
        drawCircle(line, radius = w * 0.14f, center = Offset(w / 2, h / 2), style = stroke)
        drawCircle(line, radius = 2.5.dp.toPx(), center = Offset(w / 2, h / 2))
        for (top in listOf(true, false)) {
            val pbW = w * 0.56f; val pbH = h * 0.12f
            val gbW = w * 0.26f; val gbH = h * 0.045f
            val yPb = if (top) m else h - m - pbH
            val yGb = if (top) m else h - m - gbH
            drawRect(line, topLeft = Offset((w - pbW) / 2, yPb), size = Size(pbW, pbH), style = stroke)
            drawRect(line, topLeft = Offset((w - gbW) / 2, yGb), size = Size(gbW, gbH), style = stroke)
            // ceza yayı
            val arcR = w * 0.11f
            val cy = if (top) m + pbH * 0.72f else h - m - pbH * 0.72f
            drawArc(
                line, startAngle = if (top) 35f else 215f, sweepAngle = 110f, useCenter = false,
                topLeft = Offset(w / 2 - arcR, cy - arcR), size = Size(arcR * 2, arcR * 2), style = stroke,
            )
            // penaltı noktası
            drawCircle(line, radius = 2.dp.toPx(), center = Offset(w / 2, cy))
        }
    }
}

/**
 * Sahadaki oyuncu: fotoğraf (yoksa forma renginde numara), adı; gol / kart / oyundan çıkış dakikası rozetleri.
 * [y] yuvarlağın merkezi.
 */
@Composable
private fun PitchPlayer(
    p: LineupPlayer,
    teamId: String?,
    events: List<MatchEvent>,
    kit: Kit,
    x: Dp,
    y: Dp,
    slot: Dp,
    crowded: Boolean,
    /** saha ekrana sığsın diye işaretlerin ölçeği (0,7..1) */
    scale: Float = 1f,
) {
    val mine = events.filter { it.isOf(p) }
    val goals = mine.count { it.kind == EventKind.GOAL || it.kind == EventKind.PENALTY }
    val red = mine.any { it.kind == EventKind.RED }
    val yellow = mine.any { it.kind == EventKind.YELLOW }
    val open = LocalOpenPlayer.current
    val motm = p.id.isNotBlank() && LocalMotm.current == p.id
    val avatar = 38.dp * scale
    // sahadaki yazılar işaretlerle birlikte ölçeklenir; büyük yazı ayarı en çok %15 büyütür (etiketler komşusuna taşmasın)
    val density = LocalDensity.current
    val fs = density.fontScale
    val k = scale * minOf(fs, 1.15f) / fs
    val badge = 8.5.sp * k
    val badgeLh = 9.sp * k
    Column(
        Modifier
            .offset(x = x - slot / 2, y = y - avatar / 2)
            .width(slot)
            .then(if (open != null && p.id.isNotBlank()) Modifier.clickable { open(p.id, teamId, p.name) } else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // fotoğraf gelene (ya da hiç yoksa) forma renginde numara; fotoğraf gelince numara ad etiketine geçer
        var hasPhoto by remember(p.photo) { mutableStateOf(false) }
        Box(Modifier.size(avatar + 8.dp).offset(y = (-4).dp)) {
            // maçın oyuncusu: altın halka, hafif parıltı
            if (motm) {
                Box(
                    Modifier.align(Alignment.Center).size(avatar + 7.dp)
                        .shadow(7.dp, CircleShape, ambientColor = MOTM_GOLD, spotColor = MOTM_GOLD)
                        .background(MOTM_RING, CircleShape),
                )
            }
            PlayerAvatar(
                p.photo,
                p.jersey.ifBlank { initialsOf(p.name) },
                avatar,
                Modifier.align(Alignment.Center),
                background = kit.fill,
                content = kit.text,
                ring = if (motm) MOTM_LIGHT else if (hasPhoto) kit.fill else Color.White.copy(alpha = 0.9f),
                onShown = { hasPhoto = true },
            )
            if (motm) {
                Badge(Modifier.align(Alignment.BottomStart), MOTM_GOLD) {
                    Text("★", color = MOTM_INK, fontSize = badge, lineHeight = badgeLh, fontWeight = FontWeight.Bold)
                }
            }
            if (goals > 0) {
                Badge(Modifier.align(Alignment.TopStart), Color.White) {
                    Text(if (goals > 1) "⚽$goals" else "⚽", color = Color(0xFF151515), fontSize = badge, lineHeight = badgeLh, fontWeight = FontWeight.Bold)
                }
            }
            val rating = LocalRatings.current[p.id]
            if (red || yellow || rating != null) {
                Row(
                    Modifier.align(Alignment.TopEnd).offset(x = if (rating != null) 6.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (red || yellow) {
                        Box(
                            Modifier.padding(top = 2.dp, end = 3.dp).width(8.dp).height(11.dp)
                                .background(if (red) CARD_RED_L else CARD_YELLOW_L, RoundedCornerShape(1.5.dp)),
                        )
                    }
                    if (rating != null) {
                        Badge(Modifier, ratingColor(rating)) {
                            Text(fmtRating(rating), color = Color.White, fontSize = badge, lineHeight = badgeLh, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (p.note == 1 || p.note == 2) {
                Badge(Modifier.align(Alignment.BottomEnd), if (p.note == 1) NOTE_NEW else NOTE_DOUBT) {
                    Text(if (p.note == 1) "+" else "?", color = Color.White, fontSize = 9.sp * k, lineHeight = badgeLh, fontWeight = FontWeight.Bold)
                }
            }
            if (p.subbedOut) {
                // çıkış dakikası: küçük rozet, fotoğrafın sağ alt köşesinin biraz dışında (yüzü örtmesin)
                Box(
                    Modifier.align(Alignment.BottomEnd).offset(x = 8.dp * scale, y = 1.dp)
                        .background(SUB_OUT, RoundedCornerShape(50)).padding(horizontal = 2.5.dp, vertical = 0.5.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "▼" + (p.subMinute?.substringBefore("'")?.let { "$it'" } ?: ""),
                        color = Color.White,
                        fontSize = 6.5.sp * k,
                        lineHeight = 7.sp * k,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
        // ad etiketi: beyaz hap, koyu yazı (çimin üstünde okunaklı); fotoğraf varsa forma numarası başında
        Row(
            Modifier.offset(y = (-3).dp)
                .then(
                    if (motm) Modifier.background(MOTM_PILL, RoundedCornerShape(50)).border(1.dp, MOTM_GOLD, RoundedCornerShape(50))
                    else Modifier.background(Color.White.copy(alpha = 0.94f), RoundedCornerShape(50)),
                )
                .padding(horizontal = 6.dp, vertical = 1.5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val labelStyle = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp * k, lineHeight = 13.sp * k)
            if (hasPhoto && p.jersey.isNotBlank()) {
                Text(p.jersey, style = labelStyle, fontWeight = FontWeight.Bold, color = PITCH_NUMBER, maxLines = 1, softWrap = false)
                Spacer(Modifier.width(3.dp))
            }
            Text(
                if (crowded) surname(p.shortName) else p.shortName,
                style = labelStyle,
                fontWeight = FontWeight.SemiBold,
                color = if (motm) MOTM_INK else Color(0xFF14261B),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** Yuvarlağın köşesindeki küçük rozet */
@Composable
private fun Badge(modifier: Modifier, color: Color, content: @Composable () -> Unit) {
    Box(
        modifier.background(color, RoundedCornerShape(50)).padding(horizontal = 3.5.dp, vertical = 1.5.dp),
        contentAlignment = Alignment.Center,
    ) { content() }
}

private val CARD_YELLOW_L = Color(0xFFFFD000)
private val CARD_RED_L = Color(0xFFE53935)
private val SUB_OUT = Color(0xFFD65151)
private val SUB_IN = Color(0xFF2E9D5B)

/** "J. Pickford" -> "Pickford"; "M. van Ewijk" -> "van Ewijk" */
private fun surname(short: String): String =
    if (". " in short) short.substringAfter(". ").ifBlank { short }
    // "Pablo Ibáñez" -> "Ibáñez" (kalabalık hatta tam ad sığmıyor)
    else short.trim().substringAfterLast(' ').ifBlank { short }

// ---------------------------------------------------------------------------------------------
// Listeler

/** Takım başlıklı kart: arma, ad (standart başlık ölçüsü), sağda küçük açıklama */
@Composable
private fun TeamListCard(team: String, caption: String, content: @Composable () -> Unit) {
    SoftCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = 12.dp)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                TeamLogo(team, 22.dp)
                Spacer(Modifier.width(10.dp))
                TeamNameText(team, Modifier.weight(1f), style = TeamType.title)
                Text(caption, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(6.dp))
            content()
        }
    }
}

/** Yedekler: oyuna girenler (girdiği dakikaya göre) önce, sonra kulübede kalanlar */
@Composable
private fun BenchCard(team: String, l: TeamLineup, kit: Kit, keeper: Kit, events: List<MatchEvent>) {
    fun kitFor(p: LineupPlayer) = if (p.position.uppercase().startsWith("G")) keeper else kit
    val subs = l.subs
    if (subs.isEmpty()) return
    val used = subs.filter { it.subbedIn }.sortedBy { minuteValue(it.subMinute) }
    val unused = subs.filter { !it.subbedIn }.sortedBy { it.jersey.toIntOrNull() ?: 99 }
    TeamListCard(team, "Yedekler") {
        used.forEach { ListRow(it, l.teamId, kitFor(it), events) }
        if (used.isNotEmpty() && unused.isNotEmpty()) {
            HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
        unused.forEach { ListRow(it, l.teamId, kitFor(it), events, dim = true) }
    }
}

/** Dizilişi bilinmeyen kadro: ilk 11 ve yedekler alt alta */
@Composable
private fun ListCard(team: String, l: TeamLineup, kit: Kit, keeper: Kit, events: List<MatchEvent>) {
    fun kitFor(p: LineupPlayer) = if (p.position.uppercase().startsWith("G")) keeper else kit
    TeamListCard(team, l.formation ?: "Kadro") {
        if (l.players.isEmpty()) {
            Text("Kadro yok.", Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.bodySmall)
            return@TeamListCard
        }
        SubHead("İlk 11")
        l.starters.forEach { ListRow(it, l.teamId, kitFor(it), events) }
        if (l.subs.isNotEmpty()) {
            SubHead("Yedekler")
            l.subs.sortedWith(compareBy<LineupPlayer>({ !it.subbedIn }, { minuteValue(it.subMinute) })).forEach {
                ListRow(it, l.teamId, kitFor(it), events, dim = !it.subbedIn)
            }
        }
    }
}

@Composable
private fun SubHead(t: String) {
    Text(
        t,
        Modifier.padding(start = 16.dp, top = 8.dp, bottom = 2.dp),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/**
 * Olay bu oyuncunun mu: önce oyuncu kimliği (canlı veride ad uzun, kadroda kısa: "Omar El Hilali" / "O. El Hilali"),
 * kimlik yoksa ad ya da baş harf + soyad (site m/detail.js isOf ile aynı)
 */
private fun MatchEvent.isOf(p: LineupPlayer): Boolean {
    val id = playerId
    if (!id.isNullOrBlank() && p.id.isNotBlank()) return id == p.id
    val n = player ?: return false
    if (n == p.name) return true
    val k = Coaches.key(n)
    return k.isNotEmpty() && k == Coaches.key(p.name)
}

@Composable
private fun ListRow(p: LineupPlayer, teamId: String?, kit: Kit, events: List<MatchEvent>, dim: Boolean = false) {
    val mine = events.filter { it.isOf(p) }
    val open = LocalOpenPlayer.current
    val motm = p.id.isNotBlank() && LocalMotm.current == p.id
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (open != null && p.id.isNotBlank()) Modifier.clickable { open(p.id, teamId, p.name) } else Modifier)
            // maçın oyuncusu: satır altın tonlu, çerçeveli
            .then(
                if (motm) Modifier.padding(horizontal = 8.dp).background(MOTM_GOLD.copy(alpha = 0.12f), RoundedCornerShape(14.dp))
                    .border(1.dp, MOTM_GOLD.copy(alpha = 0.7f), RoundedCornerShape(14.dp)).padding(horizontal = 8.dp, vertical = 6.dp)
                else Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        var hasPhoto by remember(p.photo) { mutableStateOf(false) }
        PlayerAvatar(
            p.photo,
            p.jersey.ifBlank { initialsOf(p.name) },
            34.dp,
            background = kit.fill,
            content = kit.text,
            ring = if (motm) MOTM_GOLD else if (hasPhoto) kit.fill else if (luminance(kit.fill) > 0.85f) MaterialTheme.colorScheme.outlineVariant else null,
            onShown = { hasPhoto = true },
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                p.name,
                style = MaterialTheme.typography.bodyMedium,
                color = if (dim) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (motm) Text("★ Maçın oyuncusu", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MOTM_TEXT, maxLines = 1)
            val sub = listOfNotNull(
                p.jersey.takeIf { it.isNotBlank() && hasPhoto }?.let { "#$it" },
                positionLabel(p.position),
            )
            if (sub.isNotEmpty()) {
                Text(sub.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
            }
        }
        // olaylar: gol, kart
        mine.forEach { e ->
            when (e.kind) {
                EventKind.YELLOW -> Box(Modifier.padding(start = 4.dp).width(8.dp).height(11.dp).background(CARD_YELLOW_L, RoundedCornerShape(1.5.dp)))
                EventKind.RED -> Box(Modifier.padding(start = 4.dp).width(8.dp).height(11.dp).background(CARD_RED_L, RoundedCornerShape(1.5.dp)))
                EventKind.OWN_GOAL -> Text(" ⚽ (K.K)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                else -> Text(" ⚽", style = MaterialTheme.typography.labelSmall)
            }
        }
        // değişiklik: oyuna giriş (yedek) ya da çıkış (ilk 11) dakikası
        val change = when {
            p.subbedIn && !p.starter -> "▲ " to SUB_IN
            p.subbedOut -> "▼ " to SUB_OUT
            else -> null
        }
        if (change != null) {
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.background(change.second.copy(alpha = 0.13f), RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp),
            ) {
                Text(
                    change.first + (p.subMinute ?: ""),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = change.second,
                    maxLines = 1,
                )
            }
        }
        LocalRatings.current[p.id]?.let { r ->
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.width(34.dp).background(ratingColor(r), RoundedCornerShape(6.dp)).padding(vertical = 2.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(fmtRating(r), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
            }
        }
    }
}

/** Maçın oyuncusunun kimliği (biten maçta; LineupsSection sağlar) */
private val LocalMotm = androidx.compose.runtime.compositionLocalOf<String?> { null }

/** Maçın oyuncusu çerçevesi: metalik altın (açık ve koyu temada aynı) */
private val MOTM_GOLD = Color(0xFFE2B23A)
private val MOTM_LIGHT = Color(0xFFFFE7A3)
private val MOTM_INK = Color(0xFF4A3300)
private val MOTM_PILL = Color(0xFFFFF1C7)
private val MOTM_RING = Brush.sweepGradient(listOf(Color(0xFFFFE7A3), Color(0xFFE2B23A), Color(0xFFB8862A), Color(0xFFE2B23A), Color(0xFFFFE7A3)))

/** Liste satırındaki "Maçın oyuncusu" yazısı: açık temada koyu altın, koyu temada açık altın */
private val MOTM_TEXT @Composable get() = if (isDarkTheme()) Color(0xFFF2C94C) else Color(0xFF9A6B00)

/** Kadro ekranındaki oyuncu puanları (LineupsSection sağlar) */
private val LocalRatings = androidx.compose.runtime.compositionLocalOf { emptyMap<String, Double>() }

internal fun fmtRating(r: Double): String = String.format(java.util.Locale.forLanguageTag("tr"), "%.1f", r)

/** Puan rengi: 8+ mavi, 7-8 yeşil, 6-7 turuncu, 6 altı kırmızı */
internal fun ratingColor(r: Double): Color = when {
    r >= 8.0 -> Color(0xFF1F6FD1)
    r >= 7.0 -> Color(0xFF2E9D5B)
    r >= 6.0 -> Color(0xFFE08A00)
    else -> Color(0xFFD65151)
}

/**
 * Bir takımın oyuncularına ait olaylar. Kendi kalesine gol, golden yararlanan takımın hanesine yazılır;
 * golü atan oyuncu ise karşı takımdadır.
 */
private fun playerEvents(events: List<MatchEvent>, home: Boolean): List<MatchEvent> =
    events.filter { if (it.kind == EventKind.OWN_GOAL) it.home != home else it.home == home }

/** Sayfanın görünen yüksekliği (maç başlığı küçülmüş hâliyle); saha bu yüksekliğe sığdırılır. Bilinmiyorsa belirsiz. */
val LocalViewportHeight = androidx.compose.runtime.compositionLocalOf { Dp.Unspecified }
