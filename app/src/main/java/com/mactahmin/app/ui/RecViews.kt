package com.mactahmin.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.filled.ThumbUp
import com.mactahmin.app.core.Rec
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/** Olasılık seviyesine göre renk: yüksek yeşil, orta mavi, düşük turuncu */
/** Tahmin kartlarının rengi: olasılıktan bağımsız, hepsi aynı mavi */
@Suppress("UNUSED_PARAMETER")
fun tierColor(p: Double): Color = Color(0xFF3F88C5)

enum class RecMode { UPCOMING, LIVE, PAST }

/** Canlı tahmin kartlarının rengi (beyaz yazıyla okunur koyu kırmızı) */
val LIVE_REC = Color(0xFFD32F2F)

/** Yanıp sönen kırmızı "canlı" noktası */
@Composable
fun PulsingDot(color: Color = Color(0xFFE53935)) {
    val t = rememberInfiniteTransition(label = "dot")
    val a by t.animateFloat(0.25f, 1f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    Box(Modifier.size(9.dp).alpha(a).background(color, CircleShape))
}

/** Tahminler bölümünün başlığı */
@Composable
fun RecsHeader(mode: RecMode, recs: List<Rec>, liveText: String?) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            when (mode) {
                RecMode.LIVE -> {
                    PulsingDot()
                    Spacer(Modifier.width(8.dp))
                    Text("Canlı tahminler", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = Color(0xFFE53935))
                    liveText?.let { Text("  ·  $it", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
                }
                RecMode.PAST -> {
                    Text("Geçmiş tahminler", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
                    val judged = recs.filter { it.hit != null }
                    if (judged.isNotEmpty()) {
                        Spacer(Modifier.weight(1f))
                        HitIcon(true, 16.dp)
                        Text(
                            " ${judged.count { it.hit == true }}/${judged.size} tuttu",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                RecMode.UPCOMING -> Text("Tahminler", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
            }
        }
        // açıklama sayfanın en altında (DetailScreen), kartlar yukarı çıksın
    }
}

/** Tahminlerin nasıl hesaplandığı (canlıda sayfanın en altında, diğerlerinde başlığın altında) */
fun recsNote(mode: RecMode): String = when (mode) {
    RecMode.LIVE -> "Mevcut skor, dakika, kartlar, isabetli şutlar ve reytingler ile kalan süre 10.000 kez simüle ediliyor; her 10 saniyede güncellenir."
    RecMode.PAST -> "Maç öncesinde, yalnızca o güne kadarki verilerle yapılan tahminler ve sonuçları."
    RecMode.UPCOMING -> "Maç 10.000 kez simüle edildi; olasılıklar piyasa beklentisinden. Emin tahmin: piyasa bu sonuca en az %60 " +
        "olasılık veriyor ve bizim modelimiz (reyting, istatistik, Elo, ilk 11) de en az o kadar emin."
}

/**
 * Tahmin kartı. 1. sıradaki büyük (halka göstergeli), diğerleri sıra numaralı ve çubuklu.
 * Olasılık değişince kart parlar ve ▲/▼ farkı birkaç saniye görünür.
 */
@Composable
fun RecCard(r: Rec, rank: Int, mode: RecMode, modifier: Modifier = Modifier, hero: Boolean = rank == 1) {
    // canlı tahminler kırmızı (maç öncesi / geçmiş mavi): canlı olduğu bir bakışta anlaşılsın
    val tier = if (mode == RecMode.LIVE) LIVE_REC else tierColor(r.prob)
    val anim by animateFloatAsState(r.prob.toFloat(), tween(700), label = "p")
    var prev by remember { mutableStateOf<Double?>(null) }
    var delta by remember { mutableStateOf<Double?>(null) }
    val flash = remember { Animatable(0f) }
    LaunchedEffect(r.prob) {
        val p = prev
        prev = r.prob
        if (p != null && abs(r.prob - p) >= 0.005) {
            delta = r.prob - p
            flash.snapTo(1f)
            flash.animateTo(0f, tween(1600))
            delay(2500)
            delta = null
        }
    }
    val hitBg = when (r.hit) {
        true -> ResultColors.win.copy(alpha = 0.16f)
        false -> ResultColors.loss.copy(alpha = 0.16f)
        null -> Color.Transparent
    }
    if (hero) {
        Card(
            modifier.fillMaxWidth().softShadow(MaterialTheme.shapes.large, isDarkTheme(), 10.dp),
            shape = MaterialTheme.shapes.large,
            // degrade yarı saydam: altı zemin rengiyle dolu (gölge içinden görünmesin)
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.linearGradient(listOf(tier, tier.copy(alpha = 0.65f))))
                    .background(Color.White.copy(alpha = 0.25f * flash.value))
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            when (mode) {
                                RecMode.LIVE -> "Şu an en güçlü tahmin"
                                RecMode.PAST -> "Maç öncesi en güçlü tahmin"
                                RecMode.UPCOMING -> "En güçlü tahmin"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(r.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = Color.White)
                        Spacer(Modifier.height(6.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Pill(r.family, Color.White.copy(alpha = 0.22f), Color.White)
                            Spacer(Modifier.width(6.dp))
                            delta?.let { Spacer(Modifier.width(6.dp)); DeltaBadge(it, onDark = true) }
                        }
                    }
                    Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            progress = { anim },
                            modifier = Modifier.size(72.dp),
                            color = Color.White,
                            trackColor = Color.White.copy(alpha = 0.25f),
                            strokeWidth = 7.dp,
                            strokeCap = StrokeCap.Round,
                        )
                        Text("%${(anim * 100).roundToInt()}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    }
                    r.hit?.let {
                        Spacer(Modifier.width(10.dp))
                        Box(Modifier.size(34.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) { HitIcon(it, 26.dp) }
                    }
                }
            }
        }
    } else {
        SoftCard(modifier.fillMaxWidth()) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(hitBg)
                    .background(tier.copy(alpha = 0.22f * flash.value))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(26.dp).background(tier, CircleShape), contentAlignment = Alignment.Center) {
                        Text("$rank", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = Color.White)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(
                            r.family,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(5.dp))
                        LinearProgressIndicator(
                            progress = { anim },
                            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                            color = tier,
                            trackColor = tier.copy(alpha = 0.18f),
                            strokeCap = StrokeCap.Round,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        Text("%${(anim * 100).roundToInt()}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = tier)
                        delta?.let { DeltaBadge(it, onDark = false) }
                    }
                    r.hit?.let {
                        Spacer(Modifier.width(8.dp))
                        HitIcon(it, 22.dp)
                    }
                }
            }
        }
    }
}

/**
 * Emin tahmin kartı ([com.mactahmin.app.core.Confidence]): listeden ayrı, en üstte. Yeşil bantta tahmin ve olasılık
 * halkası; altında iki bağımsız görüş (piyasa, bizim model) yan yana. Geçmiş maçta tuttu / tutmadı işareti.
 * [model]: bizim modelin (piyasasız) aynı seçeneğe verdiği olasılık (bilinmiyorsa null).
 */
@Composable
fun SureCard(r: Rec, mode: RecMode, model: Double?, modifier: Modifier = Modifier) {
    val anim by animateFloatAsState(r.prob.toFloat(), tween(700), label = "sp")
    SoftCard(modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().background(BrandGradient).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(22.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) {
                            androidx.compose.material3.Icon(
                                androidx.compose.material.icons.Icons.Filled.ThumbUp, null, Modifier.size(13.dp), tint = Color(0xFF13804A),
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (mode == RecMode.PAST) "MAÇ ÖNCESİ EMİN TAHMİN" else "EMİN TAHMİN",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White.copy(alpha = 0.92f),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(r.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = Color.White)
                    Spacer(Modifier.height(6.dp))
                    Pill(r.family, Color.White.copy(alpha = 0.2f), Color.White)
                }
                Spacer(Modifier.width(10.dp))
                Box(contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        progress = { anim },
                        modifier = Modifier.size(72.dp),
                        color = Color.White,
                        trackColor = Color.White.copy(alpha = 0.25f),
                        strokeWidth = 7.dp,
                        strokeCap = StrokeCap.Round,
                    )
                    Text("%${(anim * 100).roundToInt()}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
                }
                r.hit?.let {
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.size(34.dp).background(Color.White, CircleShape), contentAlignment = Alignment.Center) { HitIcon(it, 26.dp) }
                }
            }
        }
        // iki bağımsız görüş
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 14.dp)) {
            Opinion("PİYASA", r.prob, Modifier.weight(1f))
            Spacer(Modifier.width(16.dp))
            Opinion("MODELİMİZ", model, Modifier.weight(1f))
        }
        Text(
            "İki bağımsız görüş aynı sonuçta birleşti: piyasa en az %60 veriyor, kendi modelimiz de en az o kadar emin.",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp),
        )
    }
}

@Composable
private fun Opinion(title: String, p: Double?, modifier: Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                p?.let { "%${(it * 100).roundToInt()}" } ?: "–",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        Spacer(Modifier.height(4.dp))
        LinearProgressIndicator(
            progress = { (p ?: 0.0).toFloat().coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
            color = MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f),
            strokeCap = StrokeCap.Round,
        )
    }
}

@Composable
private fun Pill(text: String, bg: Color, fg: Color) {
    Surface(shape = RoundedCornerShape(50), color = bg, contentColor = fg) {
        Text(text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

@Composable
private fun DeltaBadge(d: Double, onDark: Boolean) {
    val up = d > 0
    val c = if (up) ResultColors.win else ResultColors.loss
    Surface(shape = RoundedCornerShape(50), color = if (onDark) Color.White else c.copy(alpha = 0.15f)) {
        Text(
            (if (up) "▲ +" else "▼ ") + (d * 100).roundToInt(),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = c,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
        )
    }
}

@Suppress("unused")
private val spacing = Arrangement.spacedBy(8.dp)
