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
                    Text("Tahminler", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold)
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
    RecMode.UPCOMING -> "Santra Live Tahmin Motoru maçı 10.000 kez simüle etti. Altın tahmin: piyasa ve kendi modelimiz aynı " +
        "sonuçta birleşti. Sürpriz / Joker: oranı yüksek seçenekler arasında motorun en güçlü bulduğu. Kartlar birbiriyle " +
        "çelişmez; uygun aday yoksa çıkmaz."
}

/**
 * Tahmin kartı. 1. sıradaki büyük, diğerleri sıra numaralı. Olasılık yüzdesi gösterilmez (motorda kalır): sıra ve
 * renk tonu tahminin gücünü anlatır.
 */
@Composable
fun RecCard(r: Rec, rank: Int, mode: RecMode, modifier: Modifier = Modifier, hero: Boolean = rank == 1) {
    // canlı tahminler kırmızı (maç öncesi / geçmiş mavi): canlı olduğu bir bakışta anlaşılsın
    val tier = if (mode == RecMode.LIVE) LIVE_REC else tierColor(r.prob)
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
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            if (mode == RecMode.LIVE) "Şu an en güçlü tahmin" else "En güçlü tahmin",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color.White.copy(alpha = 0.85f),
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(r.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = Color.White)
                        Spacer(Modifier.height(6.dp))
                        Pill(r.family, Color.White.copy(alpha = 0.22f), Color.White)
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

@Composable
private fun Pill(text: String, bg: Color, fg: Color) {
    Surface(shape = RoundedCornerShape(50), color = bg, contentColor = fg) {
        Text(text, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
    }
}

@Suppress("unused")
private val spacing = Arrangement.spacedBy(8.dp)
