package com.mactahmin.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.draw.alpha
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mactahmin.app.core.Competition
import com.mactahmin.app.core.ISTANBUL
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

val TR: Locale = Locale.forLanguageTag("tr-TR")

/** Sitedeki yasal sayfalar (Google Play: gizlilik politikası ve kullanım koşulları uygulamanın içinden de açılabilmeli) */
object Links {
    const val PRIVACY = "https://santralive.com/gizlilik.html"
    const val TERMS = "https://santralive.com/forum-kurallari.html"
    const val DELETE_ACCOUNT = "https://santralive.com/hesap-sil.html"
}

/** Bağlantıyı tarayıcıda açar (tarayıcı yoksa sessizce geçer) */
fun openUrl(ctx: android.content.Context, url: String) {
    runCatching { ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(url))) }
}
val HOUR_MIN: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm", TR)
val DAY_MONTH: DateTimeFormatter = DateTimeFormatter.ofPattern("dd.MM.yy", TR)
private val DAY_LONG = DateTimeFormatter.ofPattern("d MMMM EEEE", TR)
private val UPDATED = DateTimeFormatter.ofPattern("d MMMM HH:mm", TR)

fun pct(p: Double): String = "%" + (p * 100).roundToInt()

/** Toplamı tam 100 olan yuvarlama (en büyük kalan yöntemi): 1 / X / 2 yüzdeleri %101 ya da %99 etmesin */
fun pcts100(vararg p: Double): List<Int> {
    val raw = p.map { it * 100 }
    val total = raw.sum()
    if (total <= 0) return raw.map { it.roundToInt() }
    val scaled = raw.map { it * 100 / total }
    val base = scaled.map { kotlin.math.floor(it).toInt() }.toMutableList()
    var left = 100 - base.sum()
    scaled.indices.sortedByDescending { scaled[it] - base[it] }.forEach { if (left > 0) { base[it]++; left-- } }
    return base
}
fun dec1(x: Double): String = String.format(TR, "%.1f", x)

fun dayLabel(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "Bugün"
    today.plusDays(1) -> "Yarın"
    else -> day.format(DAY_LONG).replaceFirstChar { it.titlecase(TR) }
}

fun updatedLabel(iso: String?): String? = iso?.let {
    runCatching { Instant.parse(it).atZone(ISTANBUL).format(UPDATED) }.getOrNull()
}

@Composable
fun ProbBar(home: Double, draw: Double, away: Double, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    Row(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
    ) {
        val h = animatedShare(home.toFloat(), start = 1f / 3)
        val d = animatedShare(draw.toFloat(), start = 1f / 3)
        val a = animatedShare(away.toFloat(), start = 1f / 3)
        Box(Modifier.weight(h.coerceAtLeast(0.001f)).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
        Box(Modifier.weight(d.coerceAtLeast(0.001f)).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
        Box(Modifier.weight(a.coerceAtLeast(0.001f)).fillMaxHeight().background(MaterialTheme.colorScheme.tertiary))
    }
}

@Composable
fun LeagueTag(comp: Competition) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (comp.domestic) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
    ) {
        Text(
            comp.title,
            style = MaterialTheme.typography.labelSmall,
            color = if (comp.domestic) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
        )
    }
}

fun resultColor(c: Char): Color = when (c) {
    'G' -> ResultColors.win
    'B' -> ResultColors.draw
    else -> ResultColors.loss
}

@Composable
fun FormBadge(c: Char, size: Dp = 22.dp) {
    Box(
        Modifier
            .size(size)
            .clip(RoundedCornerShape(7.dp))
            .background(resultColor(c)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            c.toString(),
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            // küçük rozette (skor tabelası) harf de küçülür
            fontSize = if (size < 20.dp) (size.value * 0.58f).sp else MaterialTheme.typography.labelSmall.fontSize,
        )
    }
}

@Composable
fun SectionCard(title: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    SoftCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

/** Tema bölümü: SoftCard, başta renkli çizgi + büyük harfli başlık (sağda isteğe bağlı kısa değer) */
@Composable
fun ThemedSection(
    title: String,
    modifier: Modifier = Modifier,
    trailing: String? = null,
    padding: androidx.compose.ui.unit.Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    SoftCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(vertical = padding)) {
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(18.dp).height(3.dp).background(MaterialTheme.colorScheme.primary, androidx.compose.foundation.shape.RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(8.dp))
                Text(
                    title.uppercase(java.util.Locale.forLanguageTag("tr")),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.2.sp,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 2,
                )
                trailing?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1) }
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun InfoCard(text: String) {
    SoftCard(Modifier.fillMaxWidth()) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(20.dp),
        )
    }
}

@Composable
fun FormRow(form: List<Char>) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        form.forEach { FormBadge(it) }
    }
}

/** "Takım (1650)" : parantez içi daha küçük ve ince yazı */
@Composable
fun teamWithRating(name: String, rating: Double?): androidx.compose.ui.text.AnnotatedString =
    androidx.compose.ui.text.buildAnnotatedString {
        append(name)
        if (rating != null) {
            withStyle(
                androidx.compose.ui.text.SpanStyle(
                    fontSize = MaterialTheme.typography.labelSmall.fontSize,
                    fontWeight = FontWeight.Light,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            ) { append(" (${rating.roundToInt()})") }
        }
    }

private val WHISTLE_COLOR = Color(0xFFFFC107)

/** Düdük simgesi (standart emoji setinde düdük olmadığı için çizilir) */
@Composable
fun WhistleIcon(size: Dp = 16.dp, color: Color = WHISTLE_COLOR) {
    androidx.compose.foundation.Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        // ağızlık
        drawRoundRect(
            color = color,
            topLeft = androidx.compose.ui.geometry.Offset(w * 0.42f, h * 0.30f),
            size = androidx.compose.ui.geometry.Size(w * 0.56f, h * 0.22f),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.06f),
        )
        // gövde
        drawCircle(color = color, radius = w * 0.30f, center = androidx.compose.ui.geometry.Offset(w * 0.34f, h * 0.60f))
        // delik
        drawCircle(color = Color(0xFF3A3A3A), radius = w * 0.09f, center = androidx.compose.ui.geometry.Offset(w * 0.34f, h * 0.60f))
        // ip halkası
        drawCircle(
            color = color,
            radius = w * 0.08f,
            center = androidx.compose.ui.geometry.Offset(w * 0.10f, h * 0.32f),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = w * 0.06f),
        )
    }
}

/** "Penaltı" işareti: düdük + yazı (penaltıyı kullanacak takımın altında) */
@Composable
fun PenaltyBadge() {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "pen")
    val a by t.animateFloat(
        0.35f, 1f,
        androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(600),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "pa",
    )
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.alpha(a)) {
        WhistleIcon(15.dp)
        Text(" Penaltı", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = WHISTLE_COLOR)
    }
}

/** Maç saati; kesinleşmemişse "v" (fikstürde takımların arasında) */
fun kickoffTime(m: com.mactahmin.app.core.Match): String = if (m.timeTbd) "v" else m.kickoff.format(HOUR_MIN)

/**
 * Tek satırlık, sığmazsa yazı boyutunu [minSize]'a kadar küçülten metin (takım adları için).
 * En küçük boyutta da sığmazsa "…" ile kısaltılır.
 */
@Composable
fun AutoSizeText(
    text: String,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.bodyMedium,
    minSize: androidx.compose.ui.unit.TextUnit = 10.sp,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    color: Color = Color.Unspecified,
) {
    val maxSize = style.fontSize
    var size by androidx.compose.runtime.remember(text, maxSize) { androidx.compose.runtime.mutableStateOf(maxSize) }
    var ready by androidx.compose.runtime.remember(text, maxSize) { androidx.compose.runtime.mutableStateOf(false) }
    val atMin = size.value <= minSize.value
    Text(
        text,
        modifier = modifier.drawWithContent { if (ready) drawContent() },
        style = style.copy(fontSize = size, lineHeight = size * 1.25f),
        fontWeight = fontWeight,
        textAlign = textAlign,
        color = color,
        maxLines = 1,
        softWrap = false,
        overflow = if (atMin) TextOverflow.Ellipsis else TextOverflow.Clip,
        onTextLayout = { r ->
            if (r.hasVisualOverflow && !atMin) size = (size.value - 0.5f).coerceAtLeast(minSize.value).sp
            else ready = true
        },
    )
}

/**
 * Boş ekran: yumuşak yeşil daire içinde simge, kısa başlık ve ne yapılabileceğini anlatan bir cümle.
 * İlk görünüşte hafifçe büyüyerek belirir.
 */
@Composable
fun EmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    text: String,
    modifier: Modifier = Modifier,
    action: Pair<String, () -> Unit>? = null,
) {
    val appear = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(Unit) {
        appear.animateTo(1f, androidx.compose.animation.core.tween(Motion.PAGE_IN, easing = Motion.EmphasizedDecelerate))
    }
    androidx.compose.foundation.layout.Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 36.dp)
            .graphicsLayer {
                alpha = appear.value
                val s = 0.94f + 0.06f * appear.value
                scaleX = s; scaleY = s
            },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        androidx.compose.foundation.layout.Box(
            Modifier
                .size(72.dp)
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), androidx.compose.foundation.shape.CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.material3.Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(34.dp))
        }
        androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        androidx.compose.foundation.layout.Spacer(Modifier.height(6.dp))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        action?.let { (label, onClick) ->
            androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
            SoftChip(label, onClick)
        }
    }
}
