package com.mactahmin.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import kotlin.math.roundToInt

/**
 * Adına özel tahmin kartlarının görünümü. Temadan bağımsızdır: açık / koyu modda (ve ileride renk paletinde) aynı
 * kalır, kart türü renginden tanınır. Tek renk değil: çok duraklı degrade zemin, köşelerde başka renkte parıltılar,
 * degrade halka ve çerçeve, arkada türün soluk simgesi.
 *  - Emin tahmin: gece mavisi → kraliyet mavisi → turkuaz, altın vurgu (halka altın → kehribar)
 *  - Sürpriz tahmin: mor → fuşya → turuncu (gün batımı), limon sarısı vurgu (halka sarı → turuncu)
 */
class PredictionStyle(
    /** zemin degradesi (sol üstten sağ alta) */
    val background: List<Color>,
    /** köşelerdeki parıltılar: (renk, sol üst mü) */
    val glows: List<Pair<Color, Boolean>>,
    /** başlık, simge rozeti, çubuklar */
    val accent: Color,
    /** halka ve çerçeve degradesi */
    val ring: List<Color>,
    /** vurgu renginin üstündeki simge rengi */
    val onAccent: Color,
) {
    val brush: Brush get() = Brush.linearGradient(background, start = Offset.Zero, end = Offset(1000f, 800f))
    val bottom: Color get() = background.last()

    companion object {
        val SURE = PredictionStyle(
            background = listOf(Color(0xFF0B1E3A), Color(0xFF173F7A), Color(0xFF0E6E80)),
            glows = listOf(Color(0xFF2EC4B6) to false, Color(0xFF6C7BFF) to true),
            accent = Color(0xFFF2C14E),
            ring = listOf(Color(0xFFFFE08A), Color(0xFFF2C14E), Color(0xFFE08E2B), Color(0xFFFFE08A)),
            onAccent = Color(0xFF0B1E3A),
        )
        val SURPRISE = PredictionStyle(
            background = listOf(Color(0xFF3B1683), Color(0xFFB0186E), Color(0xFFEE6A2C)),
            glows = listOf(Color(0xFFFFC23D) to false, Color(0xFF4FC3F7) to true),
            accent = Color(0xFFFFE066),
            ring = listOf(Color(0xFFFFF3A0), Color(0xFFFFC23D), Color(0xFFFF7A3D), Color(0xFFFFF3A0)),
            onAccent = Color(0xFF3B1683),
        )
    }
}

private val CardShape = RoundedCornerShape(24.dp)

/** Kart gövdesi: çok renkli degrade zemin, parıltılar, arkada soluk simge, degrade çerçeve, renkli gölge */
@Composable
fun PredictionCardFrame(
    style: PredictionStyle,
    modifier: Modifier = Modifier,
    watermark: (androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier
            .fillMaxWidth()
            .shadow(12.dp, CardShape, ambientColor = style.bottom, spotColor = style.bottom)
            .clip(CardShape)
            .background(style.brush)
            .drawBehind {
                val r = size.maxDimension * 0.55f
                style.glows.forEach { (c, topLeft) ->
                    val center = if (topLeft) Offset(size.width * 0.08f, 0f) else Offset(size.width, size.height)
                    drawCircle(Brush.radialGradient(listOf(c.copy(alpha = 0.38f), Color.Transparent), center, r), r, center)
                }
                watermark?.invoke(this)
            }
            .border(1.2.dp, Brush.linearGradient(style.ring.map { it.copy(alpha = 0.7f) }), CardShape),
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

/** Tahmin adı, tür etiketi ve olasılık halkası */
@Composable
private fun CardBody(style: PredictionStyle, r: Rec) {
    val anim by animateFloatAsState(r.prob.toFloat(), tween(700), label = "pp")
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(r.label, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Spacer(Modifier.height(6.dp))
            Text(
                r.family,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                modifier = Modifier
                    .background(Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
                    .padding(horizontal = 9.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Box(contentAlignment = Alignment.Center) {
            GradientRing(anim, style.ring, Modifier.size(76.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("%${(anim * 100).roundToInt()}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Text("olasılık", style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.7f))
            }
        }
    }
}

@Composable
private fun CardNote(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.75f))
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.12f)))
}

/**
 * Banko kartı (kodda "emin tahmin") ([com.mactahmin.app.core.Confidence]): listeden ayrı, en üstte. İsabet göstergesi ölçümden
 * (geçmiş sezonlarda ~%64-74: her 3 emin tahminden ~2'si).
 */
@Composable
fun SureCard(r: Rec, modifier: Modifier = Modifier) {
    val s = PredictionStyle.SURE
    PredictionCardFrame(s, modifier, watermark = { checkMark(Color.White.copy(alpha = 0.06f)) }) {
        Column(Modifier.padding(16.dp)) {
            CardHeader(s, "BANKO", r.hit) { SealIcon(s.onAccent, 15.dp) }
            Spacer(Modifier.height(12.dp))
            CardBody(s, r)
            Meter(s, 2, 3, "Yüksek güven: her 3 bankodan ~2'si tutar")
            Spacer(Modifier.height(10.dp))
            CardNote("Hem piyasa hem kendi modelimiz bu sonuçta birleşti. Çoğu maçta banko çıkmaz.")
        }
    }
}

/**
 * Sürpriz tahmin kartı ([com.mactahmin.app.core.Surprise]): yüksek oranlı seçenekler içinde gerçekleşme olasılığı
 * en yüksek olan. Oran gösterilmez; risk "5 sürprizden ~2'si" göstergesiyle anlatılır (ölçüm ~%40).
 */
@Composable
fun SurpriseCard(r: Rec, modifier: Modifier = Modifier) {
    val s = PredictionStyle.SURPRISE
    PredictionCardFrame(s, modifier, watermark = { bolt(Color.White.copy(alpha = 0.07f)) }) {
        Column(Modifier.padding(16.dp)) {
            CardHeader(s, "SÜRPRİZ", r.hit) { BoltIcon(s.onAccent, 15.dp) }
            Spacer(Modifier.height(12.dp))
            CardBody(s, r)
            Meter(s, 2, 5, "Yüksek risk: her 5 sürprizden ~2'si tutar")
            Spacer(Modifier.height(10.dp))
            CardNote("Oranı yüksek seçenekler arasında gerçekleşme olasılığı en yüksek olan. Tutunca kazandırır, ama çoğu zaman tutmaz.")
        }
    }
}

/** Ayraç + "n tahminden k'sı tutar" noktaları */
@Composable
private fun Meter(s: PredictionStyle, filled: Int, total: Int, text: String) {
    Spacer(Modifier.height(14.dp))
    Divider()
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        repeat(total) { i ->
            Box(Modifier.size(12.dp).background(if (i < filled) s.ring[(i + 1).coerceAtMost(s.ring.size - 1)] else Color.White.copy(alpha = 0.2f), CircleShape))
            Spacer(Modifier.width(5.dp))
        }
        Spacer(Modifier.width(5.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

/** Onay işareti (emin tahmin) */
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
private fun GradientRing(progress: Float, colors: List<Color>, modifier: Modifier) {
    Canvas(modifier) {
        val sw = 7.dp.toPx()
        val inset = sw / 2
        val arcSize = androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw)
        val tl = Offset(inset, inset)
        drawArc(Color.White.copy(alpha = 0.16f), 0f, 360f, false, tl, arcSize, style = Stroke(sw))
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
