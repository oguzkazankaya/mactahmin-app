package com.mactahmin.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mactahmin.app.core.Rec
import com.mactahmin.app.core.TrackRecord
import com.mactahmin.app.core.TrackStats
import com.mactahmin.app.core.TrackTally
import kotlin.math.roundToInt

/** Tahmin türlerinin bugüne kadarki isabeti (data/bulletin/record.json; MainViewModel yükler) */
object TrackRecordState {
    var stats by androidx.compose.runtime.mutableStateOf<TrackStats?>(null)
}

/**
 * Adına özel tahmin kartlarının görünümü. Temadan bağımsızdır: açık / koyu modda (ve ileride renk paletinde) aynı
 * kalır, kart türü renginden tanınır. Tek renk değil: çok duraklı degrade zemin, köşelerde başka renkte parıltılar,
 * degrade halka ve çerçeve, arkada türün soluk simgesi.
 *  - Altın tahmin (kodda "emin"): metalik altın zemin (parlama şeridiyle), koyu bronz yazı ve halka
 *  - İdeal tahmin (oranı ≥1,40 seçeneklerin en olasısı): zümrüt → derin deniz yeşili, nane yeşili / beyaz halka, arkada hedef
 *  - Sürpriz tahmin (olasılık ≥ %30): metalik platin / gümüş (altının eşi), koyu antrasit yazı ve halka
 *  - Joker (olasılık %25-30, sürprizden ayrı): gece moru → petrol, neon yeşil / camgöbeği / pembe
 */
class PredictionStyle(
    /** zemin degradesi (sol üstten sağ alta) */
    val background: List<Color>,
    /** köşelerdeki parıltılar: (renk, sol üst mü) */
    val glows: List<Pair<Color, Boolean>>,
    /** başlık, simge rozeti */
    val accent: Color,
    /** halka, çubuk ve çerçeve degradesi */
    val ring: List<Color>,
    /** vurgu renginin üstündeki simge rengi */
    val onAccent: Color,
    /** yazı rengi (altın zeminde koyu, ötekilerde beyaz) */
    val ink: Color = Color.White,
    /** çerçeve degradesi */
    val border: List<Color> = ring,
) {
    val brush: Brush get() = Brush.linearGradient(background, start = Offset.Zero, end = Offset(1000f, 800f))
    val bottom: Color get() = background.last()

    companion object {
        val GOLD = PredictionStyle(
            background = listOf(Color(0xFFA0700F), Color(0xFFE3B03C), Color(0xFFFAE39A), Color(0xFFD9A12A), Color(0xFFA8741A)),
            glows = listOf(Color(0xFFFFF8DC) to true, Color(0xFF8A5A00) to false),
            accent = Color(0xFF4A3205),
            ring = listOf(Color(0xFF6B4708), Color(0xFF3E2803), Color(0xFF8A5A0A), Color(0xFF6B4708)),
            onAccent = Color(0xFFFAE39A),
            ink = Color(0xFF3B2604),
            border = listOf(Color(0xFFFFF3C4), Color(0xFFB8860B), Color(0xFFFFF3C4)),
        )
        val IDEAL = PredictionStyle(
            background = listOf(Color(0xFF053B2C), Color(0xFF0A6B4F), Color(0xFF12906A), Color(0xFF0B5E57), Color(0xFF06363F)),
            glows = listOf(Color(0xFF7CFFCB) to true, Color(0xFF00B3A4) to false),
            accent = Color(0xFFB6F5DA),
            ring = listOf(Color(0xFFB6F5DA), Color(0xFFFFFFFF), Color(0xFF4FE3B0), Color(0xFFB6F5DA)),
            onAccent = Color(0xFF053B2C),
            border = listOf(Color(0xFFB6F5DA), Color(0xFF0A6B4F), Color(0xFFB6F5DA)),
        )
        val SURPRISE = PredictionStyle(
            background = listOf(Color(0xFF7D8A99), Color(0xFFC9D2DC), Color(0xFFF4F7FA), Color(0xFFB7C1CC), Color(0xFF7A8796)),
            glows = listOf(Color(0xFFFFFFFF) to true, Color(0xFF5A697D) to false),
            accent = Color(0xFF1F2A37),
            ring = listOf(Color(0xFF3A4757), Color(0xFF1F2A37), Color(0xFF5B6B7D), Color(0xFF3A4757)),
            onAccent = Color(0xFFF4F7FA),
            ink = Color(0xFF1F2A37),
            border = listOf(Color(0xFFFFFFFF), Color(0xFF7A8796), Color(0xFFFFFFFF)),
        )
        val JOKER = PredictionStyle(
            background = listOf(Color(0xFF0E0B1F), Color(0xFF22124A), Color(0xFF0A4157)),
            glows = listOf(Color(0xFFFF2E93) to false, Color(0xFF00E5FF) to true),
            accent = Color(0xFFC6FF3D),
            ring = listOf(Color(0xFFC6FF3D), Color(0xFF00E5FF), Color(0xFFFF2E93), Color(0xFFC6FF3D)),
            onAccent = Color(0xFF0E0B1F),
        )
    }
}

private val CardShape = RoundedCornerShape(24.dp)

/** Tahmin kartına dokununca o türün sayfası (öneri geçmişi, [RecordHistoryPage]); App.kt verir */
val LocalOpenTrackKind = androidx.compose.runtime.staticCompositionLocalOf<((TrackKind) -> Unit)?> { null }

@Composable
private fun openKind(k: TrackKind): (() -> Unit)? = LocalOpenTrackKind.current?.let { o -> { o(k) } }

/** Kart gövdesi: çok renkli degrade zemin, parıltılar, arkada soluk simge, degrade çerçeve, renkli gölge */
@Composable
fun PredictionCardFrame(
    style: PredictionStyle,
    modifier: Modifier = Modifier,
    watermark: (androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .shadow(12.dp, CardShape, ambientColor = style.bottom, spotColor = style.bottom)
            .clip(CardShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .background(style.brush)
            .drawBehind {
                val r = size.maxDimension * 0.55f
                style.glows.forEach { (c, topLeft) ->
                    val center = if (topLeft) Offset(size.width * 0.08f, 0f) else Offset(size.width, size.height)
                    drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.38f), Color.Transparent), center, r), r, center)
                }
                watermark?.invoke(this)
            }
            .border(1.2.dp, Brush.linearGradient(style.border.map { it.copy(alpha = 0.8f) }), CardShape),
        content = content,
    )
}

/** Kartın başlık satırı: simge rozeti, büyük harfli ad, geçmiş maçta tuttu / tutmadı işareti */
@Composable
private fun CardHeader(style: PredictionStyle, title: String, hit: Boolean?, icon: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(26.dp).background(style.accent, CircleShape), contentAlignment = Alignment.Center) { icon() }
        Spacer(Modifier.width(9.dp))
        Text(
            title,
            Modifier.weight(1f),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.2.sp,
            color = style.accent,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        hit?.let {
            Box(Modifier.size(30.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) { HitIcon(it, 24.dp) }
        }
    }
}

/** Tahmin adı, tür etiketi ve halkada türün bugüne kadarki başarı yüzdesi (maçın kendi olasılığı motorda kalır) */
@Composable
private fun CardBody(style: PredictionStyle, r: Rec, rate: Double) {
    val ink = style.ink
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(r.label, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = ink)
            Spacer(Modifier.height(6.dp))
            Text(
                r.family,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = ink,
                modifier = Modifier
                    .background(ink.copy(alpha = 0.14f), RoundedCornerShape(50))
                    .padding(horizontal = 9.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        val anim by animateFloatAsState(rate.toFloat(), tween(700), label = "rate")
        Box(contentAlignment = Alignment.Center) {
            GradientRing(anim, style.ring, ink.copy(alpha = 0.16f), Modifier.size(76.dp))
            Text("%${(rate * 100).roundToInt()}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = ink)
        }
    }
}

/**
 * Altın tahmin kartı (kodda "emin tahmin", [com.mactahmin.app.core.Confidence]): listeden ayrı, en üstte.
 * Geçmiş sezonlarda ~%64-74 tuttu.
 */
@Composable
fun SureCard(r: Rec, modifier: Modifier = Modifier) {
    val s = PredictionStyle.GOLD
    PredictionCardFrame(s, modifier, watermark = { checkMark(s.ink.copy(alpha = 0.07f)) }, onClick = openKind(TrackKind.GOLD)) {
        Column(Modifier.padding(16.dp)) {
            CardHeader(s, "ALTIN TAHMİN", r.hit) { SealIcon(s.onAccent, 15.dp) }
            Spacer(Modifier.height(12.dp))
            Record(s, r, TrackRecordState.stats?.gold, TrackRecord.GOLD)
        }
    }
}

/**
 * İdeal tahmin kartı ([com.mactahmin.app.core.Ideal]): oranı en az 1,40 olan seçenekler içinde motorun tutması en olası
 * gördüğü; altının altında, sürprizin üstünde.
 */
@Composable
fun IdealCard(r: Rec, modifier: Modifier = Modifier) {
    val s = PredictionStyle.IDEAL
    PredictionCardFrame(s, modifier, watermark = { target(Color.White.copy(alpha = 0.07f)) }, onClick = openKind(TrackKind.IDEAL)) {
        Column(Modifier.padding(16.dp)) {
            CardHeader(s, "İDEAL TAHMİN", r.hit) { TargetIcon(s.onAccent, 15.dp) }
            Spacer(Modifier.height(12.dp))
            Record(s, r, TrackRecordState.stats?.ideal, TrackRecord.IDEAL)
        }
    }
}

/** Hedef (ideal tahmin): iç içe halkalar ve ortada nokta */
@Composable
fun TargetIcon(color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2
        drawCircle(color, r * 0.86f, style = Stroke(r * 0.22f))
        drawCircle(color, r * 0.48f, style = Stroke(r * 0.22f))
        drawCircle(color, r * 0.16f)
    }
}

/** Kartın sağında büyük, soluk hedef */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.target(c: Color) {
    val r = size.height * 0.62f
    val center = Offset(size.width - r * 0.55f, size.height * 0.62f)
    drawCircle(c, r, center, style = Stroke(r * 0.16f))
    drawCircle(c, r * 0.6f, center, style = Stroke(r * 0.16f))
    drawCircle(c, r * 0.2f, center)
}

/**
 * Sürpriz tahmin kartı ([com.mactahmin.app.core.Surprise]): oranı yüksek seçenekler içinde gerçekleşme olasılığı en
 * yüksek olan. Olasılığı %30 ve üstüyse "Sürpriz tahmin", altındaysa "Joker" kartı. Oran ve olasılık gösterilmez
 * (motorda kalır); türün bugüne kadarki isabeti ("1 Aralık 2026'dan itibaren %39 başarılı olmuştur.") yazar.
 */
@Composable
fun SurpriseCard(r: Rec, modifier: Modifier = Modifier) {
    if (r.prob < com.mactahmin.app.core.Surprise.MIN_PROB) return JokerCard(r, modifier)
    val s = PredictionStyle.SURPRISE
    PredictionCardFrame(s, modifier, watermark = { bolt(s.ink.copy(alpha = 0.07f)) }, onClick = openKind(TrackKind.SURPRISE)) {
        Column(Modifier.padding(16.dp)) {
            CardHeader(s, "SÜRPRİZ TAHMİN", r.hit) { BoltIcon(s.onAccent, 15.dp) }
            Spacer(Modifier.height(12.dp))
            Record(s, r, TrackRecordState.stats?.surprise, TrackRecord.SURPRISE)
        }
    }
}

/** Joker kartı: oranı yüksek, olasılığı %25-30 seçeneklerin en olasısı; sürprizin altında */
@Composable
fun JokerCard(r: Rec, modifier: Modifier = Modifier) {
    val s = PredictionStyle.JOKER
    PredictionCardFrame(s, modifier, watermark = { sparkle(Color.White.copy(alpha = 0.07f)) }, onClick = openKind(TrackKind.JOKER)) {
        Column(Modifier.padding(16.dp)) {
            CardHeader(s, "JOKER", r.hit) { SparkleIcon(s.onAccent, 15.dp) }
            Spacer(Modifier.height(12.dp))
            Record(s, r, TrackRecordState.stats?.joker, TrackRecord.JOKER)
        }
    }
}

@Composable
private fun Divider(s: PredictionStyle) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(s.ink.copy(alpha = 0.14f)))
}

/** "1 Aralık 2026'dan": sayacın başladığı gün (sayaç gelmediyse tahminlerin başladığı gün) */
internal fun sinceText(d: java.time.LocalDate?): String {
    val day = d ?: com.mactahmin.app.core.Engine.PREDICTIONS_SINCE.toLocalDate()
    val y = day.year.toString()
    return day.format(java.time.format.DateTimeFormatter.ofPattern("d MMMM ", java.util.Locale.forLanguageTag("tr"))) + y +
        numAblative(y)
}

/** Sayının ayrılma eki: "2026'dan", "2027'den", "2025'ten" (site detail.js H.numAblative ile aynı) */
internal fun numAblative(text: String): String {
    val n = Regex("\\d+").findAll(text).lastOrNull()?.value?.toIntOrNull() ?: 0
    val units = listOf("sıfır", "bir", "iki", "üç", "dört", "beş", "altı", "yedi", "sekiz", "dokuz")
    val tens = listOf("", "on", "yirmi", "otuz", "kırk", "elli", "altmış", "yetmiş", "seksen", "doksan")
    val word = when {
        n % 10 != 0 -> units[n % 10]
        n == 0 -> units[0]
        n / 10 % 10 != 0 -> tens[n / 10 % 10]
        n % 1000 != 0 -> "yüz"
        else -> "bin"
    }
    val v = word.lastOrNull { it in "aeıioöuü" } ?: 'a'
    return "'" + (if (word.last() in "fstkçşhp") 't' else 'd') + (if (v in "aıou") 'a' else 'e') + "n"
}

/**
 * Tahmin, türün bugüne kadarki isabeti (halka) ve "1 Aralık 2026'dan itibaren %69 başarılı olmuştur." satırı. Sayaç henüz
 * yüklenmediyse ilk sayımdaki oran ([TrackRecord]).
 */
@Composable
private fun Record(s: PredictionStyle, r: Rec, t: TrackTally?, fallback: Double) {
    val rate = t?.rate ?: fallback
    CardBody(s, r, rate)
    Spacer(Modifier.height(14.dp))
    Divider(s)
    Spacer(Modifier.height(12.dp))
    // tek satır: sığmazsa yazı küçülür (büyük yazı boyutunda da)
    AutoSizeText(
        "${sinceText(TrackRecordState.stats?.since)} itibaren %${(rate * 100).roundToInt()} başarılı olmuştur.",
        Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.labelMedium,
        minSize = 8.sp,
        fontWeight = FontWeight.Bold,
        color = s.ink,
    )
}

/** Dört köşeli parıltı (joker) */
@Composable
fun SparkleIcon(color: Color, size: Dp) {
    Canvas(Modifier.size(size)) { drawPath(sparklePath(0f, 0f, this.size.width, this.size.height), color) }
}

private fun sparklePath(x: Float, y: Float, w: Float, h: Float) = Path().apply {
    val cx = x + w / 2; val cy = y + h / 2
    moveTo(cx, y)
    quadraticTo(cx + w * 0.08f, cy - h * 0.08f, x + w, cy)
    quadraticTo(cx + w * 0.08f, cy + h * 0.08f, cx, y + h)
    quadraticTo(cx - w * 0.08f, cy + h * 0.08f, x, cy)
    quadraticTo(cx - w * 0.08f, cy - h * 0.08f, cx, y)
    close()
}

/** Kartın sağında büyük, soluk parıltı */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.sparkle(c: Color) {
    val s = size.height * 0.95f
    drawPath(sparklePath(size.width - s * 0.8f, size.height - s * 0.85f, s, s), c)
}

/** Onay işareti (altın tahmin) */
@Composable
fun SealIcon(color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.14f, h * 0.53f)
            lineTo(w * 0.40f, h * 0.78f)
            lineTo(w * 0.88f, h * 0.24f)
        }
        drawPath(p, color, style = Stroke(width = w * 0.17f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
    }
}

/** Şimşek (sürpriz tahmin) */
@Composable
fun BoltIcon(color: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val p = Path().apply {
            moveTo(w * 0.62f, 0f)
            lineTo(w * 0.12f, h * 0.58f)
            lineTo(w * 0.46f, h * 0.58f)
            lineTo(w * 0.36f, h)
            lineTo(w * 0.88f, h * 0.40f)
            lineTo(w * 0.54f, h * 0.40f)
            close()
        }
        drawPath(p, color)
    }
}

/** Degrade olasılık halkası (CircularProgressIndicator tek renk alır) */
@Composable
private fun GradientRing(progress: Float, colors: List<Color>, track: Color, modifier: Modifier) {
    Canvas(modifier) {
        val sw = 7.dp.toPx()
        val inset = sw / 2
        val arcSize = androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw)
        val tl = Offset(inset, inset)
        drawArc(track, 0f, 360f, false, tl, arcSize, style = Stroke(sw))
        val p = progress.coerceIn(0f, 1f)
        if (p > 0f) rotate(-90f) {
            drawArc(Brush.sweepGradient(colors), 0f, 360f * p, false, tl, arcSize, style = Stroke(sw, cap = StrokeCap.Round))
        }
    }
}

/** Kartın sağ altında büyük, soluk onay işareti */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.checkMark(c: Color) {
    val s = size.height * 0.9f
    val x = size.width - s * 0.95f
    val y = size.height - s * 0.75f
    val p = Path().apply {
        moveTo(x + s * 0.14f, y + s * 0.53f)
        lineTo(x + s * 0.40f, y + s * 0.78f)
        lineTo(x + s * 0.88f, y + s * 0.24f)
    }
    drawPath(p, c, style = Stroke(width = s * 0.15f, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round))
}

/** Kartın sağında büyük, soluk şimşek */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.bolt(c: Color) {
    val h = size.height * 1.05f
    val w = h * 0.62f
    val x = size.width - w * 0.95f
    val y = size.height - h * 0.92f
    val p = Path().apply {
        moveTo(x + w * 0.62f, y)
        lineTo(x + w * 0.12f, y + h * 0.58f)
        lineTo(x + w * 0.46f, y + h * 0.58f)
        lineTo(x + w * 0.36f, y + h)
        lineTo(x + w * 0.88f, y + h * 0.40f)
        lineTo(x + w * 0.54f, y + h * 0.40f)
        close()
    }
    drawPath(p, c)
}
