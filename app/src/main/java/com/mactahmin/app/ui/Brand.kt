package com.mactahmin.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.sp
import androidx.compose.ui.res.imageResource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import kotlin.math.cos
import kotlin.math.sin

/** Uygulamanın görünen adı */
const val APP_NAME = "Santra Live"

private val BRAND_GREEN = Color(0xFF13804A)
private val BRAND_DARK = Color(0xFF0B4D2C)
private val CHALK = Color(0xFFF3FBF4)
private val SPARK = Color(0xFFFFD54F)

/** Takım adı -> logo adresi (bütün ekranlarda kullanılır) */
val LocalLogos = compositionLocalOf<Map<String, String>> { emptyMap() }

@Composable
fun ProvideLogos(logos: Map<String, String>, content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalLogos provides logos, content = content)

/** Oturum boyunca yüklenemeyen logo adresleri (görseli olmayan alt lig kulüpleri): tekrar tekrar istenmez */
private val failedLogos = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap<String, Boolean>())

/**
 * Takım logosu. Logo adresi yoksa ya da görsel yüklenemezse (logosu olmayan küçük kulüpler) boşluk yerine
 * takımın baş harfleriyle, takıma özgü renkte bir arma çizilir: hiçbir takım logosuz görünmez.
 */
@Composable
fun TeamLogo(team: String, size: Dp, modifier: Modifier = Modifier) {
    val url = if (com.mactahmin.app.BuildConfig.TEAM_LOGOS) LocalLogos.current[team] else null
    var failed by androidx.compose.runtime.remember(url) { androidx.compose.runtime.mutableStateOf(url == null || url in failedLogos) }
    if (failed) {
        MonogramCrest(team, size, modifier)
        return
    }
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = modifier.size(size),
        onError = { url?.let { failedLogos.add(it) }; failed = true },
    )
}

/** Arma renkleri (koyu ve açık temada beyaz yazıyla okunur) */
private val CREST_COLORS = listOf(
    Color(0xFF1E5AA8), Color(0xFFB3261E), Color(0xFF0F7A4A), Color(0xFF6A3FA0), Color(0xFFC25E00),
    Color(0xFF00707A), Color(0xFF8E244D), Color(0xFF3B4A5A), Color(0xFF7A5C00), Color(0xFF2E6B2E),
)

/** Arma kısaltmasında atlanan genel kelimeler ("Real Jaen CF" -> "RJ" yerine "JA" olmasın diye yalnızca kısaltmalar) */
private val CREST_SKIP = setOf("fc", "cf", "cd", "ud", "sd", "ad", "sc", "ac", "afc", "sv", "fk", "sk", "club", "de", "la", "el", "1.")

internal fun crestInitials(team: String): String {
    val words = com.mactahmin.app.core.Names.display(team).split(' ', '-', '.').filter { it.isNotBlank() }
    val main = words.filter { it.lowercase() !in CREST_SKIP && it.first().isLetter() }.ifEmpty { words }
    val s = if (main.size >= 2) "${main[0].first()}${main[1].first()}" else main.firstOrNull()?.take(2).orEmpty()
    return s.uppercase(java.util.Locale.ROOT)
}

/** Logosu olmayan takım için arma: kalkan biçimi, takıma özgü renk, baş harfler */
@Composable
fun MonogramCrest(team: String, size: Dp, modifier: Modifier = Modifier) {
    val color = CREST_COLORS[Math.floorMod(team.hashCode(), CREST_COLORS.size)]
    val text = androidx.compose.runtime.remember(team) { crestInitials(team) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    // küçük boyutta tek harf (iki harf okunmaz)
    val shown = if (size < 16.dp) text.take(1) else text
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = this.size.width; val h = this.size.height
            val shield = Path().apply {
                moveTo(w * 0.12f, h * 0.06f)
                lineTo(w * 0.88f, h * 0.06f)
                lineTo(w * 0.88f, h * 0.52f)
                quadraticTo(w * 0.86f, h * 0.82f, w * 0.5f, h * 0.97f)
                quadraticTo(w * 0.14f, h * 0.82f, w * 0.12f, h * 0.52f)
                close()
            }
            drawPath(shield, color)
            drawPath(shield, Color.White.copy(alpha = 0.35f), style = Stroke(width = w * 0.06f))
        }
        Text(
            shown,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            fontSize = with(density) { (size * if (shown.length > 1) 0.34f else 0.46f).toSp() },
            lineHeight = with(density) { (size * 0.5f).toSp() },
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.padding(bottom = size * 0.06f),
        )
    }
}

/** Kupa logosu (lisanslı veri kaynağının lig logosu); lig ise hiçbir şey çizmez. */
@Composable
fun CupLogo(comp: com.mactahmin.app.core.Competition, size: Dp, modifier: Modifier = Modifier) {
    if (comp.domestic) return
    CompLogo(comp, size, modifier)
}

/**
 * Lig / kupa logosu: veri deposundaki saklanan kopya (takım logoları gibi; kaynağın görsel sunucusuna kullanıcı başına
 * istek gitmez), alınamazsa kaynaktaki adres.
 */
@Composable
fun CompLogo(
    comp: com.mactahmin.app.core.Competition,
    size: Dp,
    modifier: Modifier = Modifier,
    /** yatay logolar (ör. Süper Lig) yüksekliği koruyarak en çok bu kat genişler */
    wide: Float = 1f,
) {
    if (!com.mactahmin.app.BuildConfig.TEAM_LOGOS) return
    AsyncImage(
        model = com.mactahmin.app.core.Media.leagueMirror(comp.apiId),
        contentDescription = null,
        contentScale = ContentScale.Fit,
        error = coil.compose.rememberAsyncImagePainter(com.mactahmin.app.core.Media.league(comp.apiId)),
        modifier = if (wide > 1f) modifier.height(size).widthIn(max = size * wide) else modifier.size(size),
    )
}

/**
 * Yarışma başlığı: ülke yarışmasında "bayrak Ülke - logo Lig" (ülke etiketi kalır, logo lig adının önünde),
 * Avrupa kupasında yalnızca ad (logosu başlığın başında ayrıca çizilir). Lig adı sığmazsa kısalır, ülke kısalmaz.
 */
@Composable
fun CompTitle(
    comp: com.mactahmin.app.core.Competition,
    modifier: Modifier = Modifier,
    style: androidx.compose.ui.text.TextStyle,
    fontWeight: FontWeight = FontWeight.Bold,
    logo: Dp = 18.dp,
    /** false: lig logosu gösterilmez (maç listesi başlıkları) */
    showLogo: Boolean = true,
) {
    val title = comp.title.substringBefore(" (")
    if (comp.country == null) {
        androidx.compose.material3.Text(
            title, modifier, style = style, fontWeight = fontWeight, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
        return
    }
    androidx.compose.foundation.layout.Row(modifier, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        androidx.compose.material3.Text(
            "${comp.flag} ${comp.country} - ", style = style, fontWeight = fontWeight, maxLines = 1, softWrap = false,
        )
        if (showLogo && com.mactahmin.app.BuildConfig.TEAM_LOGOS) {
            CompLogo(comp, logo, wide = 2.6f)
            androidx.compose.foundation.layout.Spacer(Modifier.width(4.dp))
        }
        androidx.compose.material3.Text(
            title, Modifier.weight(1f, fill = false), style = style, fontWeight = fontWeight, maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

/**
 * Santra logosu: orta saha çizgisi, başlama noktasındaki top ve etrafında dönen simülasyon yörüngesi (orta yuvarlak).
 * [ring] 0..1 yörüngenin ne kadarının çizildiği, [spin] derece cinsinden dönüş.
 */
@Composable
fun LogoMark(size: Dp, ring: Float = 1f, spin: Float = 0f, ballScale: Float = 1f) {
    val grass = androidx.compose.ui.graphics.ImageBitmap.imageResource(com.mactahmin.app.R.drawable.logo_pitch)
    Canvas(Modifier.size(size)) { drawLogo(grass, ring, spin, ballScale) }
}

/**
 * Hareketli logo: değerler yalnızca çizim aşamasında okunur. Her karede ekran yeniden kurulmaz,
 * sadece logo yeniden çizilir (açılış animasyonu akıcı kalsın).
 */
@Composable
fun AnimatedLogoMark(size: Dp, ring: () -> Float, spin: () -> Float, ballScale: () -> Float) {
    val grass = androidx.compose.ui.graphics.ImageBitmap.imageResource(com.mactahmin.app.R.drawable.logo_pitch)
    Canvas(Modifier.size(size)) { drawLogo(grass, ring(), spin(), ballScale()) }
}

/** Yumuşak yer gölgesi (elips): ışık sol üstten, gölge sağ alta düşer */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.groundShadow(center: Offset, rx: Float, ry: Float) {
    scale(1f, ry / rx, center) {
        drawCircle(
            Brush.radialGradient(0f to Color(0x9E03140A), 0.55f to Color(0x4703140A), 1f to Color.Transparent, center = center, radius = rx),
            radius = rx, center = center,
        )
    }
}

/**
 * Santra logosu (site logo.svg ve uygulama simgesiyle aynı, 108 birimlik çizim): çim zemin, tebeşir orta saha çizgisi,
 * orta yuvarlak (simülasyon yörüngesi, ucunda sarı nokta) ve santra noktası. Bütün ışık-gölge sol üstten.
 * [ring] 0..1 yörüngenin ne kadarının çizildiği, [spin] derece cinsinden dönüş, [ballScale] santra noktasının büyüklüğü.
 */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLogo(
    grass: androidx.compose.ui.graphics.ImageBitmap, ring: Float, spin: Float, ballScale: Float,
) {
    val w = this.size.width
    val u = w / 108f
    val c = Offset(w / 2, w / 2)
    val disc = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, w / 2)) }
    clipPath(disc) {
        drawImage(
            grass, dstSize = androidx.compose.ui.unit.IntSize(w.toInt(), w.toInt()),
            filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
        )
        // tebeşir orta saha çizgisi
        drawLine(CHALK.copy(alpha = 0.78f * ring), Offset(12 * u, c.y), Offset(96 * u, c.y), strokeWidth = 2.2f * u, cap = StrokeCap.Round)
        // yörünge ve ucundaki sarı nokta (gölgesi sağ alta)
        val rRing = 29 * u
        rotate(spin, c) {
            drawArc(
                color = CHALK.copy(alpha = 0.92f),
                startAngle = -90f,
                sweepAngle = 300f * ring,
                useCenter = false,
                topLeft = Offset(c.x - rRing, c.y - rRing),
                size = Size(rRing * 2, rRing * 2),
                style = Stroke(width = 3.2f * u, cap = StrokeCap.Round),
            )
        }
        if (ring > 0.05f) {
            val a = Math.toRadians(-90.0 + 300.0 * ring + spin)
            val p = Offset(c.x + rRing * cos(a).toFloat(), c.y + rRing * sin(a).toFloat())
            groundShadow(p + Offset(1.1f * u, 1.3f * u), 4.4f * u, 3.6f * u)
            drawCircle(
                Brush.radialGradient(
                    0f to Color(0xFFFFF6C4), 0.45f to SPARK, 1f to Color(0xFFC98F00),
                    center = p + Offset(-1.14f * u, -1.52f * u), radius = 5.7f * u,
                ),
                radius = 3.8f * u, center = p,
            )
        }
        // santra noktası (tebeşir; açılışta büyüyerek belirir)
        drawCircle(CHALK.copy(alpha = 0.97f), radius = 2f * u * ballScale.coerceIn(0f, 1.3f), center = c)
        // ortak ışık: sol üst aydınlık, sağ alt koyu
        drawCircle(
            Brush.radialGradient(
                0f to Color(0x29FFFFFF), 0.45f to Color.Transparent, 0.8f to Color.Transparent, 1f to Color(0x47000000),
                center = Offset(30 * u, 27 * u), radius = 96 * u,
            ),
            radius = w / 2, center = c,
        )
        // kenar kabartması
        drawCircle(
            Brush.linearGradient(
                0f to Color.White.copy(alpha = 0.45f), 0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.4f),
                start = Offset(16 * u, 12 * u), end = Offset(92 * u, 96 * u),
            ),
            radius = 52.9f * u, center = c, style = Stroke(width = 2.2f * u),
        )
    }
}

/** Üst çubuktaki küçük logo: yeşil daire içinde top, yörünge ve orta saha çizgisi */
@Composable
fun AppBarLogo(size: Dp = 34.dp) {
    Box(
        Modifier
            .size(size)
            .clip(androidx.compose.foundation.shape.CircleShape)
            // yeşil üst çubukta kaybolmasın
            .border(1.dp, Color.White.copy(alpha = 0.5f), androidx.compose.foundation.shape.CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        LogoMark(size)
    }
}

/** Açılış logosunun boyu: sistem açılış ekranındaki logo (`drawable/splash_icon`) da aynı boyda, ekranın tam ortasında */
private val INTRO_LOGO = 168.dp

/**
 * Açılış zemini: ekran kuşbakışı bir saha. Biçme şeritleri, sol üstten ışık, kenarlarda gölge; logonun orta saha çizgisi
 * ekranın orta saha çizgisine uzanır (logonun yayı orta yuvarlak), üstte ve altta ceza sahaları.
 * [lines] 0..1 saha çizgilerinin çizilmesi, [reveal] 0..1 sistem açılış renginden (düz marka yeşili) bu zemine geçiş.
 */
@Composable
private fun PitchBackdrop(lines: () -> Float, reveal: () -> Float) {
    Canvas(Modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val c = Offset(w / 2, h / 2)
        drawRect(Brush.verticalGradient(0f to Color(0xFF15874F), 0.5f to Color(0xFF0E6B3C), 1f to Color(0xFF07361F)))
        // biçme şeritleri (gerçek sahadaki gibi açık / koyu bantlar)
        val bands = 12
        val band = h / bands
        for (i in 0 until bands step 2) drawRect(Color.White.copy(alpha = 0.035f), Offset(0f, i * band), Size(w, band))
        // ışık sol üstten (logoyla aynı), kenarlarda gölge
        val big = maxOf(w, h)
        drawRect(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.14f), Color.Transparent), center = Offset(w * 0.15f, h * 0.08f), radius = big * 0.8f))
        drawRect(Brush.radialGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.34f), center = c, radius = big * 0.72f))
        val p = lines().coerceIn(0f, 1f)
        if (p > 0f) {
            val sw = 1.6.dp.toPx()
            val chalk = CHALK.copy(alpha = 0.17f)
            // orta saha çizgisi: logonun kenarından ekranın kenarına doğru uzar
            val lr = INTRO_LOGO.toPx() / 2
            val reach = lr + (w / 2 - lr) * p
            drawLine(chalk, Offset(c.x - reach, c.y), Offset(c.x - lr, c.y), sw)
            drawLine(chalk, Offset(c.x + lr, c.y), Offset(c.x + reach, c.y), sw)
            // ceza sahaları gerçek oranlarla (40,3 x 16,5 m; kale alanı 18,3 x 5,5 m; penaltı yayı 9,15 m), belirerek
            val box = chalk.copy(alpha = chalk.alpha * p)
            val bh = minOf(w * 0.25f, h * 0.11f)
            val bw = bh * 2.44f
            val gw = bh * 1.11f
            val gh = bh * 0.333f
            val arcR = bh * 0.555f
            val spot = bh * 0.667f
            val stroke = Stroke(sw)
            for (top in listOf(true, false)) {
                val y0 = if (top) -sw else h + sw
                val dir = if (top) 1f else -1f
                drawRect(box, Offset((w - bw) / 2, if (top) y0 else y0 - bh), Size(bw, bh), style = stroke)
                drawRect(box, Offset((w - gw) / 2, if (top) y0 else y0 - gh), Size(gw, gh), style = stroke)
                val sy = y0 + dir * spot
                drawCircle(box, 2.dp.toPx(), Offset(c.x, sy))
                // yayın ceza sahası dışında kalan kısmı (≈ ±54°)
                drawArc(
                    box, if (top) 36f else 216f, 108f, false,
                    Offset(c.x - arcR, sy - arcR), Size(arcR * 2, arcR * 2), style = stroke,
                )
            }
        }
        val rv = reveal().coerceIn(0f, 1f)
        if (rv < 1f) drawRect(BRAND_GREEN.copy(alpha = 1f - rv))
    }
}

/** Yükleme çubuğu: ince iz üstünde kayan parıltı; [done] 0..1 olunca iz dolar */
@Composable
private fun IntroLoader(done: () -> Float, slide: (() -> Float)?) {
    // kayan parıltı; ekran görüntüsü testinde sabit konum verilir (sonsuz animasyon testi bekletmesin)
    val x = slide?.let { s -> remember(s) { object : State<Float> { override val value get() = s() } } } ?: run {
        val t = rememberInfiniteTransition(label = "loader")
        t.animateFloat(0f, 1f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing)), label = "x")
    }
    Canvas(Modifier.width(132.dp).height(4.dp)) {
        val w = size.width
        val h = size.height
        val r = androidx.compose.ui.geometry.CornerRadius(h / 2)
        drawRoundRect(Color.White.copy(alpha = 0.18f), cornerRadius = r)
        val d = done().coerceIn(0f, 1f)
        if (d < 1f) {
            val seg = w * 0.38f
            val left = -seg + (w + seg) * x.value
            clipRect {
                drawRoundRect(
                    Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = 0.95f * (1 - d)), Color.Transparent), startX = left, endX = left + seg),
                    topLeft = Offset(left, 0f), size = Size(seg, h), cornerRadius = r,
                )
            }
        }
        if (d > 0f) drawRoundRect(Color.White.copy(alpha = 0.9f), size = Size(w * d, h), cornerRadius = r)
    }
}

/**
 * Açılış sahnesi (durumsuz; açılış animasyonu, yükleme ekranı ve ekran görüntüsü testi aynı çizimi kullanır):
 * saha zemini, ortada gölgeli logo, altında ad, kısa tanım ve yükleme çubuğu, en altta sürüm.
 */
@Composable
fun IntroScene(
    reveal: () -> Float = { 1f },
    lines: () -> Float = { 1f },
    text: () -> Float = { 1f },
    spin: () -> Float = { 0f },
    done: () -> Float = { 0f },
    status: String = "Maçlar hazırlanıyor…",
    slide: (() -> Float)? = null,
) {
    Box(Modifier.fillMaxSize()) {
        PitchBackdrop(lines, reveal)
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            // logo tam ortada (sistem açılış ekranındaki logoyla aynı yerde): gölgesi sağ alta düşer
            Box(
                Modifier.size(INTRO_LOGO).drawBehind {
                    val s = size.width
                    drawOval(
                        Brush.radialGradient(
                            listOf(Color.Black.copy(alpha = 0.42f), Color.Black.copy(alpha = 0.16f), Color.Transparent),
                            center = Offset(s * 0.54f, s * 0.58f), radius = s * 0.6f,
                        ),
                        topLeft = Offset(-s * 0.06f, -s * 0.02f), size = Size(s * 1.2f, s * 1.2f),
                    )
                },
            ) {
                AnimatedLogoMark(INTRO_LOGO, ring = { 1f }, spin = spin, ballScale = { 1f })
            }
            Column(
                Modifier.weight(1f).graphicsLayer {
                    alpha = text()
                    translationY = (1f - text()) * 18.dp.toPx()
                },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(26.dp))
                val name = APP_NAME.substringBefore(' ')
                val live = APP_NAME.substringAfter(' ', "")
                Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        append(name)
                        if (live.isNotEmpty()) withStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFFA6F2C9))) { append(" $live") }
                    },
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-0.5).sp,
                    color = Color.White,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "CANLI SKOR · TAHMİN · İSTATİSTİK",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.sp,
                    color = Color.White.copy(alpha = 0.66f),
                )
                Spacer(Modifier.height(30.dp))
                IntroLoader(done, slide)
                Spacer(Modifier.height(10.dp))
                Text(
                    status,
                    Modifier.graphicsLayer { alpha = 1f - done().coerceIn(0f, 1f) },
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.72f),
                )
            }
        }
        // en altta ortada uygulama sürümü
        Text(
            "v${com.mactahmin.app.BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.6f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .graphicsLayer { alpha = text() }
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
        )
    }
}

/** Yükleme ekranı (veriler gelene kadar): açılışla aynı sahne, yörünge döner */
@Composable
fun LoadingLogo() {
    val t = rememberInfiniteTransition(label = "load")
    val spin = t.animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "spin")
    IntroScene(spin = { spin.value }, status = "Veriler hazırlanıyor…")
}

/**
 * Açılış animasyonu: sistem açılış ekranının düz yeşilinden saha zeminine geçilir (logo aynı yerde kalır), saha
 * çizgileri çizilir, ad ve yükleme çubuğu belirir; maçlar yüklenene kadar yörünge döner. [ready] olunca (maçlar hazır
 * ya da hata) çubuk dolar ve sahne yumuşakça kaybolur. Veri yüklemeyi bekletmez, yükleme arkada sürer.
 */
@Composable
fun IntroOverlay(ready: Boolean, settled: Boolean = ready, onStats: (String) -> Unit = {}, onDone: () -> Unit) {
    val reveal = remember { Animatable(0f) }
    val lines = remember { Animatable(0f) }
    val text = remember { Animatable(0f) }
    val done = remember { Animatable(0f) }
    val fade = remember { Animatable(1f) }
    val spin = remember { Animatable(0f) }
    val readyState = androidx.compose.runtime.rememberUpdatedState(ready)
    val settledState = androidx.compose.runtime.rememberUpdatedState(settled)
    // kare ölçümü (takılmaları incelemek için): aşama başına [kare sayısı, takılan kare (>34 ms), en uzun kare ms]
    val phase = remember { IntArray(1) }
    val frames = remember { Array(4) { IntArray(3) } }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            androidx.compose.runtime.withFrameNanos { t ->
                if (last != 0L) {
                    val ms = ((t - last) / 1_000_000).toInt()
                    val f = frames[phase[0]]
                    f[0]++
                    if (ms > 34) f[1]++
                    if (ms > f[2]) f[2] = ms
                }
                last = t
            }
        }
    }
    LaunchedEffect(Unit) {
        // monoton saat: telefonun saati düzeltilirse (geri alınırsa) animasyon takılı kalmasın
        val start = android.os.SystemClock.uptimeMillis()
        // logo sistem açılış ekranındakiyle aynı yerde ve boyda: yalnızca zemin, çizgiler ve yazılar gelir
        launch { reveal.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
        launch { kotlinx.coroutines.delay(80); lines.animateTo(1f, tween(520, easing = FastOutSlowInEasing)) }
        launch { kotlinx.coroutines.delay(140); text.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
        // maçlar hazır olana kadar yörünge döner; hazır olunca turun bitmesi beklenmez
        val spinning = launch { while (true) spin.animateTo(spin.value + 360f, tween(1400, easing = LinearEasing)) }
        androidx.compose.runtime.snapshotFlow { readyState.value }.first { it }
        phase[0] = 1
        launch { done.animateTo(1f, tween(250, easing = FastOutSlowInEasing)) }
        // maçlar hazır; ilk canlı skorlar ve logolar da gelsin (ağ yavaşsa en fazla 1 sn daha beklenir)
        kotlinx.coroutines.withTimeoutOrNull(1000) { androidx.compose.runtime.snapshotFlow { settledState.value }.first { it } }
        phase[0] = 2
        // her şey hazır olduktan sonra çeyrek saniye daha döner; toplam süre (kaybolma dahil) ortalama 1,1–1,4 sn
        // (kullanıcı isteği: hızlandırıldı): kaybolma en erken 0,85. saniyede başlar, 0,3 sn sürer
        val now = android.os.SystemClock.uptimeMillis()
        val fadeAt = maxOf(start + 850, now + 250)
        kotlinx.coroutines.delay(fadeAt - now)
        // kaybolma, ekran kareleri takılmadan akarken başlasın (arkadaki liste kendini kurarken değil): en az 0,2 sn
        // akıcı kare görülene kadar en fazla 0,5 sn daha beklenir
        kotlinx.coroutines.withTimeoutOrNull(500) {
            var last = 0L
            var smoothSince = 0L
            while (true) {
                val t = androidx.compose.runtime.withFrameNanos { it }
                if (last == 0L || t - last > 34_000_000L) smoothSince = t
                last = t
                if (t - smoothSince >= 200_000_000L) break
            }
        }
        phase[0] = 3
        fade.animateTo(0f, tween(300, easing = FastOutSlowInEasing))
        spinning.cancel()
        val names = arrayOf("giriş", "bekleme", "dönüş", "kaybolma")
        onStats(
            "Animasyon ${String.format(java.util.Locale("tr"), "%.1f", (android.os.SystemClock.uptimeMillis() - start) / 1000.0)} sn; takılan kare: " +
                names.indices.joinToString(", ") { i -> "${names[i]} ${frames[i][1]}/${frames[i][0]} (en uzun ${frames[i][2]} ms)" },
        )
        onDone()
    }
    Box(
        Modifier
            .fillMaxSize()
            // saydamlık doğrudan çizime uygulanır: ekran boyutunda ek tampon ayrılmaz (kaybolma başında takılmasın)
            .graphicsLayer {
                alpha = fade.value
                compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
    ) {
        IntroScene(
            reveal = { reveal.value },
            lines = { lines.value },
            text = { text.value },
            spin = { spin.value },
            done = { done.value },
        )
    }
}
