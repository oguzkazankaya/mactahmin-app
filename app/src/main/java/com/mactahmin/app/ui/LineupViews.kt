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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mactahmin.app.core.EventKind
import com.mactahmin.app.core.LineupPlayer
import com.mactahmin.app.core.Lineups
import com.mactahmin.app.core.MatchEvent
import com.mactahmin.app.core.TeamLineup
import kotlin.math.sqrt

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
 * Diziliş biliniyorsa saha görünümü (fotoğraf / forma numarası, gol, kart, değişiklik dakikası) ve altında
 * yedekler; bilinmiyorsa iki takımın listesi. [events] gol ve kart işaretleri için.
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
) {
    when {
        loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        lineups == null -> InfoCard("Kadro bilgisi alınamadı (internet bağlantısını kontrol et).")
        !lineups.announced -> InfoCard("Kadrolar henüz açıklanmadı. Genelde maçtan yaklaşık 1 saat önce açıklanır; açıklanınca burada görünecek.")
        else -> {
            val k = remember(lineups) { kits(lineups.home, lineups.away) }
            val hk = k.home
            val ak = k.away
            val he = remember(events) { playerEvents(events, true) }
            val ae = remember(events) { playerEvents(events, false) }
            val hr = remember(lineups) { lineups.home.pitchRows() }
            val ar = remember(lineups) { lineups.away.pitchRows() }
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
              androidx.compose.runtime.CompositionLocalProvider(LocalRatings provides ratings) {
                if (hr != null && ar != null) {
                    PitchCard(homeName, awayName, lineups, hr, ar, k, he, ae)
                    BenchCard(homeName, lineups.home, hk, k.homeKeeper, he)
                    BenchCard(awayName, lineups.away, ak, k.awayKeeper, ae)
                } else {
                    ListCard(homeName, lineups.home, hk, k.homeKeeper, he)
                    ListCard(awayName, lineups.away, ak, k.awayKeeper, ae)
                }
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
}

// ---------------------------------------------------------------------------------------------
// Saha

@Composable
private fun PitchCard(
    homeName: String,
    awayName: String,
    lineups: Lineups,
    homeRows: List<List<LineupPlayer>>,
    awayRows: List<List<LineupPlayer>>,
    kits: Kits,
    homeEvents: List<MatchEvent>,
    awayEvents: List<MatchEvent>,
) {
    SoftCard(Modifier.fillMaxWidth()) {
        Column {
            TeamBar(homeName, lineups.home.formation, kits.home)
            BoxWithConstraints(
                Modifier.fillMaxWidth().padding(horizontal = 10.dp).clip(RoundedCornerShape(14.dp)),
            ) {
                val w = maxWidth
                // her hatta ~64 dp: yuvarlak + ad etiketi bir sonraki hatta değmez
                val rows = maxOf(homeRows.size, awayRows.size)
                val h = maxOf(w * 1.55f, (64.dp + 64.dp * (rows - 1)) * 2 + 8.dp)
                Box(Modifier.fillMaxWidth().height(h)) {
                    PitchCanvas(Modifier.fillMaxSize())
                    // ev sahibi üst yarıda aşağı hücum eder: kaleci en üstte, oyuncunun solu ekranın sağında
                    val homeTop = 28.dp
                    val homeBottom = h / 2 - 36.dp
                    homeRows.forEachIndexed { r, row ->
                        val y = homeTop + (homeBottom - homeTop) * (r / (homeRows.size - 1).coerceAtLeast(1).toFloat())
                        row.reversed().forEachIndexed { i, p ->
                            PitchPlayer(p, lineups.home.teamId, homeEvents, if (r == 0) kits.homeKeeper else kits.home, xOf(w, i, row.size), y, slotOf(w, row.size), row.size >= 4)
                        }
                    }
                    // deplasman alt yarıda yukarı hücum eder: kaleci en altta
                    val awayTop = h / 2 + 28.dp
                    val awayBottom = h - 36.dp
                    awayRows.forEachIndexed { r, row ->
                        val y = awayBottom - (awayBottom - awayTop) * (r / (awayRows.size - 1).coerceAtLeast(1).toFloat())
                        row.forEachIndexed { i, p ->
                            PitchPlayer(p, lineups.away.teamId, awayEvents, if (r == 0) kits.awayKeeper else kits.away, xOf(w, i, row.size), y, slotOf(w, row.size), row.size >= 4)
                        }
                    }
                }
            }
            TeamBar(awayName, lineups.away.formation, kits.away)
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
                Modifier.background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(50))
                    .padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // forma rengi (sahadaki işaretlerin rengi)
                Box(
                    Modifier.size(10.dp).background(kit.fill, CircleShape)
                        .then(if (luminance(kit.fill) > 0.85f) Modifier.background(Color.Black.copy(alpha = 0.08f), CircleShape) else Modifier),
                )
                Spacer(Modifier.width(6.dp))
                Text(formation, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

private val GRASS_DARK = Color(0xFF2B7A3D)
private val GRASS_LIGHT = Color(0xFF318744)

@Composable
private fun PitchCanvas(modifier: Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        // çim: yumuşak dikey geçiş üzerinde ince şeritler
        drawRect(Brush.verticalGradient(listOf(GRASS_LIGHT, GRASS_DARK, GRASS_LIGHT)))
        val stripes = 14
        for (i in 0 until stripes step 2) {
            drawRect(Color.White.copy(alpha = 0.035f), topLeft = Offset(0f, h * i / stripes), size = Size(w, h / stripes))
        }
        val line = Color.White.copy(alpha = 0.38f)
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
) {
    val mine = events.filter { it.player != null && it.player == p.name }
    val goals = mine.count { it.kind == EventKind.GOAL || it.kind == EventKind.PENALTY }
    val red = mine.any { it.kind == EventKind.RED }
    val yellow = mine.any { it.kind == EventKind.YELLOW }
    val open = LocalOpenPlayer.current
    val avatar = 38.dp
    Column(
        Modifier
            .offset(x = x - slot / 2, y = y - avatar / 2)
            .width(slot)
            .then(if (open != null && p.id.isNotBlank()) Modifier.clickable { open(p.id, teamId, p.name) } else Modifier),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(avatar + 8.dp).offset(y = (-4).dp)) {
            // fotoğraf gelene (ya da hiç yoksa) forma renginde numara; fotoğraf gelince numara rozete geçer
            var hasPhoto by remember(p.photo) { mutableStateOf(false) }
            PlayerAvatar(
                p.photo,
                p.jersey.ifBlank { initialsOf(p.name) },
                avatar,
                Modifier.align(Alignment.Center),
                background = kit.fill,
                content = kit.text,
                ring = if (hasPhoto) kit.fill else Color.White.copy(alpha = 0.9f),
                onShown = { hasPhoto = true },
            )
            if (hasPhoto && p.jersey.isNotBlank()) {
                Badge(Modifier.align(Alignment.BottomStart), kit.fill) {
                    Text(p.jersey, color = kit.text, fontSize = 8.5.sp, fontWeight = FontWeight.Bold, lineHeight = 9.sp)
                }
            }
            if (goals > 0) {
                Badge(Modifier.align(Alignment.TopStart), Color.White) {
                    Text(if (goals > 1) "⚽$goals" else "⚽", color = Color(0xFF151515), fontSize = 8.5.sp, lineHeight = 9.sp, fontWeight = FontWeight.Bold)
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
                            Text(fmtRating(rating), color = Color.White, fontSize = 8.5.sp, lineHeight = 9.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            if (p.subbedOut) {
                Badge(Modifier.align(Alignment.BottomEnd), SUB_OUT) {
                    Text("▼" + (p.subMinute?.substringBefore("'")?.let { "$it'" } ?: ""), color = Color.White, fontSize = 8.sp, lineHeight = 9.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        Box(
            Modifier.offset(y = (-4).dp)
                .background(Color.Black.copy(alpha = 0.42f), RoundedCornerShape(6.dp))
                .padding(horizontal = 5.dp, vertical = 1.dp),
        ) {
            Text(
                if (crowded) surname(p.shortName) else p.shortName,
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp, lineHeight = 13.sp),
                fontWeight = FontWeight.Medium,
                color = Color.White,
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
    short.substringAfter(". ", short).ifBlank { short }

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

@Composable
private fun ListRow(p: LineupPlayer, teamId: String?, kit: Kit, events: List<MatchEvent>, dim: Boolean = false) {
    val mine = events.filter { it.player != null && it.player == p.name }
    val open = LocalOpenPlayer.current
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (open != null && p.id.isNotBlank()) Modifier.clickable { open(p.id, teamId, p.name) } else Modifier)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        var hasPhoto by remember(p.photo) { mutableStateOf(false) }
        PlayerAvatar(
            p.photo,
            p.jersey.ifBlank { initialsOf(p.name) },
            34.dp,
            background = kit.fill,
            content = kit.text,
            ring = if (hasPhoto) kit.fill else if (luminance(kit.fill) > 0.85f) MaterialTheme.colorScheme.outlineVariant else null,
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
                EventKind.OWN_GOAL -> Text(" ⚽ k.k.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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

/** Kadro ekranındaki oyuncu puanları (LineupsSection sağlar) */
private val LocalRatings = androidx.compose.runtime.compositionLocalOf { emptyMap<String, Double>() }

private fun fmtRating(r: Double): String = String.format(java.util.Locale.forLanguageTag("tr"), "%.1f", r)

/** Puan rengi: 8+ mavi, 7-8 yeşil, 6-7 turuncu, 6 altı kırmızı */
private fun ratingColor(r: Double): Color = when {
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
