package com.mactahmin.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.graphics.drawscope.withTransform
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
private val SEAM = Color(0xFF1B2A21)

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
    val grass = androidx.compose.ui.graphics.ImageBitmap.imageResource(com.mactahmin.app.R.drawable.logo_grass)
    Canvas(Modifier.size(size)) { drawLogo(grass, ring, spin, ballScale) }
}

/**
 * Hareketli logo: değerler yalnızca çizim aşamasında okunur. Her karede ekran yeniden kurulmaz,
 * sadece logo yeniden çizilir (açılış animasyonu akıcı kalsın).
 */
@Composable
fun AnimatedLogoMark(size: Dp, ring: () -> Float, spin: () -> Float, ballScale: () -> Float) {
    val grass = androidx.compose.ui.graphics.ImageBitmap.imageResource(com.mactahmin.app.R.drawable.logo_grass)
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
 * orta yuvarlak (simülasyon yörüngesi, ucunda sarı nokta), başlama noktasındaki futbol topu. Bütün ışık-gölge sol üstten.
 * [ring] 0..1 yörüngenin ne kadarının çizildiği, [spin] derece cinsinden dönüş, [ballScale] topun büyüklüğü.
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
        // futbol topu: gölgesi, yüzleri (siyah beşgen / beyaz altıgen, dikişler) ve parlaması
        val rBall = 15 * u * ballScale
        groundShadow(c + Offset(rBall * 0.34f, rBall * 0.42f), rBall * 1.08f, rBall * 0.86f)
        val ball = Path().apply { addOval(androidx.compose.ui.geometry.Rect(c, rBall)) }
        clipPath(ball) {
            drawCircle(Color.White, radius = rBall, center = c)
            withTransform({ translate(c.x, c.y); scale(rBall / 100f, rBall / 100f, Offset.Zero) }) {
                val seam = Stroke(width = 2.8f, join = androidx.compose.ui.graphics.StrokeJoin.Round)
                BallArt.faces.forEach { (p, col) ->
                    drawPath(p, col)
                    drawPath(p, SEAM.copy(alpha = 0.55f), style = seam)
                }
            }
            drawCircle(
                Brush.radialGradient(
                    0f to Color.White.copy(alpha = 0.5f), 0.35f to Color.Transparent, 0.72f to Color.Transparent, 1f to Color(0x8C06180D),
                    center = Offset(c.x - rBall * 0.38f, c.y - rBall * 0.42f), radius = rBall * 1.5f,
                ),
                radius = rBall, center = c,
            )
        }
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

/** Yükleme ekranı: dönen yörüngeli logo (veriler gelene kadar) */
@Composable
fun LoadingLogo() {
    val t = rememberInfiniteTransition(label = "load")
    val spin = t.animateFloat(0f, 360f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "spin")
    val pulse = t.animateFloat(0.94f, 1.04f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "pulse")
    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(BRAND_GREEN, BRAND_DARK))),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            AnimatedLogoMark(140.dp, ring = { 1f }, spin = { spin.value }, ballScale = { pulse.value })
            Spacer(Modifier.height(18.dp))
            Text(APP_NAME, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
            Spacer(Modifier.height(6.dp))
            Text("Veriler hazırlanıyor…", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
        }
    }
}

/**
 * Açılış animasyonu: logo belirir, ardından maçlar yüklenene kadar yörünge döner;
 * [ready] olunca (maçlar hazır ya da hata) yumuşakça kaybolur. Veri yüklemeyi bekletmez,
 * yükleme arkada sürer; yalnızca boş ekran yerine gösterilir.
 */
@Composable
fun IntroOverlay(ready: Boolean, settled: Boolean = ready, onStats: (String) -> Unit = {}, onDone: () -> Unit) {
    val ring = remember { Animatable(0f) }
    val ball = remember { Animatable(0.4f) }
    val text = remember { Animatable(0f) }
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
        launch { ball.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessMediumLow)) }
        launch { ring.animateTo(1f, tween(650, easing = FastOutSlowInEasing)) }
        launch { kotlinx.coroutines.delay(250); text.animateTo(1f, tween(400)) }
        // maçlar hazır olana kadar yörünge döner; hazır olunca turun bitmesi beklenmez
        val spinning = launch { kotlinx.coroutines.delay(650); while (true) spin.animateTo(spin.value + 360f, tween(1400, easing = LinearEasing)) }
        androidx.compose.runtime.snapshotFlow { readyState.value }.first { it }
        phase[0] = 1
        // maçlar hazır; ilk canlı skorlar ve logolar da gelsin (ağ yavaşsa en fazla 1,5 sn daha beklenir)
        kotlinx.coroutines.withTimeoutOrNull(1500) { androidx.compose.runtime.snapshotFlow { settledState.value }.first { it } }
        phase[0] = 2
        // her şey hazır olduktan sonra yarım saniye daha döner; toplam süre (kaybolma dahil) ortalama 1,5–2 sn:
        // kaybolma en erken 1,2. saniyede başlar, 0,4 sn sürer
        val now = android.os.SystemClock.uptimeMillis()
        val fadeAt = maxOf(start + 1200, now + 500)
        kotlinx.coroutines.delay(fadeAt - now)
        // kaybolma, ekran kareleri takılmadan akarken başlasın (arkadaki liste kendini kurarken değil): en az 0,25 sn
        // akıcı kare görülene kadar en fazla 0,7 sn daha beklenir
        kotlinx.coroutines.withTimeoutOrNull(700) {
            var last = 0L
            var smoothSince = 0L
            while (true) {
                val t = androidx.compose.runtime.withFrameNanos { it }
                if (last == 0L || t - last > 34_000_000L) smoothSince = t
                last = t
                if (t - smoothSince >= 250_000_000L) break
            }
        }
        phase[0] = 3
        fade.animateTo(0f, tween(400, easing = FastOutSlowInEasing))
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
            .background(Brush.verticalGradient(listOf(BRAND_GREEN, BRAND_DARK)))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            AnimatedLogoMark(168.dp, ring = { ring.value }, spin = { spin.value }, ballScale = { ball.value })
            Spacer(Modifier.height(20.dp))
            Column(Modifier.graphicsLayer { alpha = text.value }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(APP_NAME, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold, color = Color.White)
                Spacer(Modifier.height(18.dp))
                Text(
                    if (readyState.value) " " else "Maçlar hazırlanıyor…",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.7f),
                )
            }
        }
        // en altta ortada uygulama sürümü
        Text(
            "v${com.mactahmin.app.BuildConfig.VERSION_NAME}",
            style = MaterialTheme.typography.labelMedium,
            color = Color.White.copy(alpha = 0.7f),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .graphicsLayer { alpha = text.value }
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
        )
    }
}

/** Logodaki topun yüzleri (birim çember: merkez 0, yarıçap 100); yol bir kez çözülür */
private object BallArt {
    // gerçek futbol topu (kesik ikosahedron, hafif eğik): yüzler arkadan öne; tools/logo ile üretilir
    private val BALL_FACES: List<Pair<String, Long>> = listOf(
        "M88.0,-47.5L86.1,-50.8L84.1,-54.1L82.0,-57.3L79.7,-60.4L77.2,-63.4L74.6,-66.3L71.8,-68.9L68.9,-71.3L65.5,-74.7L61.8,-78.0L58.0,-81.0L53.9,-83.9L49.8,-86.5L45.5,-88.9L41.1,-91.1L36.8,-93.0L35.4,-93.5L33.9,-94.1L32.4,-94.6L30.9,-95.1L29.4,-95.6L27.8,-96.1L26.2,-96.5L24.5,-96.9L27.7,-96.1L30.9,-95.1L34.3,-93.9L37.9,-92.6L41.5,-91.0L45.2,-89.2L49.0,-87.2L52.8,-84.9L58.0,-81.4L63.0,-77.7L67.6,-73.7L71.9,-69.5L75.9,-65.1L79.5,-60.7L82.7,-56.2L85.5,-51.8L85.9,-51.2L86.2,-50.6L86.6,-50.1L86.9,-49.5L87.2,-49.0L87.5,-48.5L87.7,-48.0Z" to 0xFFC4CDC8,
        "M-73.0,68.3L-76.5,64.4L-79.9,60.2L-83.1,55.6L-86.2,50.6L-89.1,45.4L-91.7,39.9L-94.0,34.2L-95.9,28.3L-97.1,24.0L-98.0,19.8L-98.7,15.8L-99.3,11.8L-99.7,8.1L-99.9,4.5L-100.0,1.0L-100.0,-2.2L-100.0,-0.6L-100.0,1.1L-100.0,2.7L-99.9,4.3L-99.8,5.8L-99.7,7.3L-99.6,8.8L-99.4,10.3L-98.8,15.0L-97.9,19.8L-96.7,24.6L-95.3,29.3L-93.6,33.9L-91.6,38.4L-89.5,42.8L-87.2,47.0L-85.6,50.5L-83.9,53.9L-81.9,57.3L-79.7,60.4L-77.3,63.5L-74.8,66.4L-72.2,69.2L-69.5,71.9L-69.9,71.5L-70.3,71.1L-70.7,70.7L-71.1,70.3L-71.6,69.8L-72.0,69.4L-72.5,68.9Z" to 0xFFC4CDC8,
        "M29.8,95.5L31.5,94.9L33.2,94.3L34.9,93.7L36.6,93.1L38.3,92.4L39.9,91.7L41.4,90.7L42.7,89.6L47.2,87.3L51.6,84.8L55.9,82.0L60.0,79.0L64.1,75.8L67.9,72.4L71.5,68.9L74.9,65.2L76.3,64.2L77.6,63.1L78.6,61.8L79.7,60.4L80.7,59.0L81.7,57.6L82.7,56.2L83.7,54.7L81.5,57.9L79.1,61.2L76.5,64.4L73.7,67.6L70.6,70.8L67.3,73.9L63.8,77.0L60.2,79.9L56.4,82.6L52.6,85.1L48.7,87.3L44.8,89.4L41.0,91.2L37.2,92.8L33.5,94.2Z" to 0xFF0E1612,
        "M24.5,-96.9L26.2,-96.5L27.8,-96.1L29.4,-95.6L30.9,-95.1L32.4,-94.6L33.9,-94.1L35.4,-93.5L36.8,-93.0L33.8,-93.9L30.8,-94.7L27.6,-95.2L24.3,-95.4L21.0,-95.4L17.7,-95.2L14.3,-94.7L10.9,-94.0L6.0,-94.6L1.0,-95.0L-4.1,-95.2L-9.1,-95.1L-14.2,-94.7L-19.2,-94.1L-24.1,-93.3L-28.8,-92.3L-30.8,-92.8L-32.8,-93.0L-34.7,-93.1L-36.5,-92.8L-38.2,-92.4L-39.9,-91.7L-41.5,-91.0L-43.0,-90.3L-40.4,-91.5L-37.6,-92.7L-34.7,-93.8L-31.7,-94.8L-28.6,-95.8L-25.4,-96.7L-22.1,-97.5L-18.7,-98.2L-13.3,-99.1L-7.8,-99.7L-2.2,-100.0L3.3,-99.9L8.8,-99.6L14.2,-99.0L19.5,-98.1Z" to 0xFFF0F2F1,
        "M-99.4,10.3L-99.6,8.8L-99.7,7.3L-99.8,5.8L-99.9,4.3L-100.0,2.7L-100.0,1.1L-100.0,-0.6L-100.0,-2.2L-99.7,-7.4L-99.2,-12.7L-98.4,-18.0L-97.2,-23.3L-95.8,-28.7L-94.1,-33.9L-92.0,-39.1L-89.8,-44.1L-88.2,-47.2L-86.5,-50.2L-84.8,-53.1L-83.0,-55.8L-81.1,-58.5L-79.2,-61.0L-77.3,-63.4L-75.4,-65.7L-76.5,-64.4L-77.6,-63.1L-78.6,-61.7L-79.5,-60.2L-80.1,-58.6L-80.6,-56.8L-80.8,-54.8L-80.8,-52.8L-83.1,-48.5L-85.2,-44.0L-87.1,-39.4L-88.8,-34.6L-90.2,-29.8L-91.5,-24.9L-92.4,-19.9L-93.1,-15.0L-94.8,-12.0L-96.2,-8.8L-97.4,-5.6L-98.3,-2.4L-99.0,0.8L-99.4,4.0L-99.5,7.2Z" to 0xFFF0F2F1,
        "M93.5,2.1L95.1,0.5L96.4,-1.0L97.6,-2.6L98.5,-4.2L99.1,-5.8L99.5,-7.3L99.6,-8.8L99.5,-10.3L99.7,-7.2L99.9,-4.1L100.0,-0.8L100.0,2.5L99.8,5.8L99.6,9.1L99.2,12.5L98.7,15.9L97.8,21.1L96.5,26.2L95.0,31.3L93.2,36.3L91.1,41.2L88.8,45.9L86.4,50.4L83.7,54.7L82.7,56.2L81.7,57.6L80.7,59.0L79.7,60.4L78.6,61.8L77.6,63.1L76.3,64.2L74.9,65.2L76.3,62.6L77.6,59.8L78.8,56.8L79.7,53.6L80.4,50.3L80.9,46.9L81.1,43.4L81.2,39.9L83.5,35.4L85.6,30.9L87.5,26.2L89.2,21.4L90.6,16.6L91.8,11.7L92.8,6.9Z" to 0xFFC4CDC8,
        "M-36.8,93.0L-35.3,93.5L-33.8,93.8L-32.2,93.8L-30.4,93.6L-28.6,93.1L-26.7,92.4L-24.8,91.5L-22.9,90.3L-18.0,90.9L-13.1,91.3L-8.1,91.4L-3.0,91.4L2.0,91.0L7.1,90.4L12.0,89.6L16.9,88.6L20.3,89.5L23.7,90.3L27.1,90.7L30.4,91.0L33.7,91.0L36.8,90.7L39.8,90.3L42.7,89.6L41.4,90.7L39.9,91.7L38.3,92.4L36.6,93.1L34.9,93.7L33.2,94.3L31.5,94.9L29.8,95.5L25.0,96.8L20.0,98.0L14.8,98.9L9.6,99.5L4.3,99.9L-1.1,100.0L-6.3,99.8L-11.6,99.3L-14.9,98.9L-18.2,98.3L-21.5,97.7L-24.7,96.9L-27.9,96.0L-30.9,95.1L-33.9,94.1Z" to 0xFFC4CDC8,
        "M-43.0,-90.3L-41.5,-91.0L-39.9,-91.7L-38.2,-92.4L-36.5,-92.8L-34.7,-93.1L-32.8,-93.0L-30.8,-92.8L-28.8,-92.3L-32.0,-90.2L-35.2,-87.9L-38.4,-85.4L-41.4,-82.6L-44.4,-79.6L-47.2,-76.4L-49.9,-73.0L-52.4,-69.5L-56.4,-68.0L-60.4,-66.4L-64.3,-64.5L-68.0,-62.4L-71.5,-60.2L-74.9,-57.9L-78.0,-55.4L-80.8,-52.8L-80.8,-54.8L-80.6,-56.8L-80.1,-58.6L-79.5,-60.2L-78.6,-61.7L-77.6,-63.1L-76.5,-64.4L-75.4,-65.7L-72.0,-69.4L-68.4,-73.0L-64.5,-76.4L-60.5,-79.6L-56.3,-82.7L-51.9,-85.4L-47.5,-88.0Z" to 0xFF2A3830,
        "M99.5,-10.3L99.6,-8.8L99.5,-7.3L99.1,-5.8L98.5,-4.2L97.6,-2.6L96.4,-1.0L95.1,0.5L93.5,2.1L92.0,-1.0L90.3,-4.1L88.3,-7.2L86.1,-10.3L83.7,-13.4L81.0,-16.4L78.2,-19.4L75.2,-22.2L74.4,-27.1L73.3,-31.9L72.0,-36.7L70.5,-41.4L68.9,-46.1L67.1,-50.5L65.1,-54.8L63.0,-58.9L64.3,-61.0L65.4,-63.0L66.5,-64.8L67.3,-66.5L68.0,-68.0L68.5,-69.3L68.8,-70.4L68.9,-71.3L71.8,-68.9L74.6,-66.3L77.2,-63.4L79.7,-60.4L82.0,-57.3L84.1,-54.1L86.1,-50.8L88.0,-47.5L90.2,-43.2L92.2,-38.7L94.0,-34.1L95.6,-29.4L96.9,-24.6L98.0,-19.8L98.9,-15.1Z" to 0xFFC4CDC8,
        "M-22.9,90.3L-24.8,91.5L-26.7,92.4L-28.6,93.1L-30.4,93.6L-32.2,93.8L-33.8,93.8L-35.3,93.5L-36.8,93.0L-41.2,91.1L-45.5,89.0L-49.9,86.7L-54.1,84.1L-58.2,81.3L-62.1,78.3L-65.9,75.2L-69.5,71.9L-72.2,69.2L-74.8,66.4L-77.3,63.5L-79.7,60.4L-81.9,57.3L-83.9,53.9L-85.6,50.5L-87.2,47.0L-86.2,47.1L-85.0,47.1L-83.5,46.9L-81.9,46.7L-80.0,46.3L-77.9,45.7L-75.7,45.1L-73.2,44.4L-69.9,47.5L-66.2,50.6L-62.4,53.5L-58.4,56.4L-54.2,59.0L-49.9,61.5L-45.5,63.9L-41.1,66.0L-39.2,69.7L-37.1,73.2L-34.9,76.6L-32.6,79.8L-30.3,82.8L-27.8,85.6L-25.4,88.1Z" to 0xFFC4CDC8,
        "M68.9,-71.3L68.8,-70.4L68.5,-69.3L68.0,-68.0L67.3,-66.5L66.5,-64.8L65.4,-63.0L64.3,-61.0L63.0,-58.9L59.0,-61.2L54.8,-63.4L50.5,-65.4L46.0,-67.3L41.4,-69.0L36.6,-70.5L31.9,-71.8L27.1,-72.9L25.3,-76.2L23.4,-79.4L21.5,-82.4L19.4,-85.2L17.3,-87.8L15.2,-90.1L13.1,-92.1L10.9,-94.0L14.3,-94.7L17.7,-95.2L21.0,-95.4L24.3,-95.4L27.6,-95.2L30.8,-94.7L33.8,-93.9L36.8,-93.0L41.1,-91.1L45.5,-88.9L49.8,-86.5L53.9,-83.9L58.0,-81.0L61.8,-78.0L65.5,-74.7Z" to 0xFF212D26,
        "M-73.2,44.4L-75.7,45.1L-77.9,45.7L-80.0,46.3L-81.9,46.7L-83.5,46.9L-85.0,47.1L-86.2,47.1L-87.2,47.0L-89.5,42.8L-91.6,38.4L-93.6,33.9L-95.3,29.3L-96.7,24.6L-97.9,19.8L-98.8,15.0L-99.4,10.3L-99.5,7.2L-99.4,4.0L-99.0,0.8L-98.3,-2.4L-97.4,-5.6L-96.2,-8.8L-94.8,-12.0L-93.1,-15.0L-91.9,-12.5L-90.5,-9.9L-88.8,-7.3L-86.8,-4.6L-84.6,-1.9L-82.2,0.8L-79.7,3.4L-76.9,6.0L-77.2,10.9L-77.2,15.8L-77.0,20.8L-76.7,25.7L-76.1,30.6L-75.3,35.3L-74.4,39.9Z" to 0xFF212D26,
        "M81.2,39.9L81.1,43.4L80.9,46.9L80.4,50.3L79.7,53.6L78.8,56.8L77.6,59.8L76.3,62.6L74.9,65.2L71.5,68.9L67.9,72.4L64.1,75.8L60.0,79.0L55.9,82.0L51.6,84.8L47.2,87.3L42.7,89.6L39.8,90.3L36.8,90.7L33.7,91.0L30.4,91.0L27.1,90.7L23.7,90.3L20.3,89.5L16.9,88.6L17.8,86.2L18.8,83.6L19.6,80.7L20.5,77.5L21.2,74.2L22.0,70.7L22.6,67.0L23.2,63.3L27.5,60.8L31.7,58.1L36.0,55.2L40.1,52.1L44.2,49.0L48.1,45.7L51.8,42.3L55.4,38.9L59.1,39.4L62.8,39.7L66.3,40.0L69.7,40.2L72.9,40.3L75.9,40.2L78.7,40.1Z" to 0xFFC4CDC8,
        "M-28.8,-92.3L-24.1,-93.3L-19.2,-94.1L-14.2,-94.7L-9.1,-95.1L-4.1,-95.2L1.0,-95.0L6.0,-94.6L10.9,-94.0L13.1,-92.1L15.2,-90.1L17.3,-87.8L19.4,-85.2L21.5,-82.4L23.4,-79.4L25.3,-76.2L27.1,-72.9L24.4,-70.7L21.6,-68.3L18.6,-65.6L15.7,-62.8L12.6,-59.9L9.6,-56.7L6.6,-53.5L3.6,-50.2L-1.4,-50.4L-6.5,-50.5L-11.6,-50.5L-16.7,-50.4L-21.7,-50.1L-26.7,-49.7L-31.5,-49.1L-36.2,-48.5L-38.5,-51.6L-40.9,-54.6L-43.1,-57.5L-45.2,-60.2L-47.2,-62.8L-49.1,-65.3L-50.8,-67.5L-52.4,-69.5L-49.9,-73.0L-47.2,-76.4L-44.4,-79.6L-41.4,-82.6L-38.4,-85.4L-35.2,-87.9L-32.0,-90.2Z" to 0xFFFFFFFF,
        "M-93.1,-15.0L-92.4,-19.9L-91.5,-24.9L-90.2,-29.8L-88.8,-34.6L-87.1,-39.4L-85.2,-44.0L-83.1,-48.5L-80.8,-52.8L-78.0,-55.4L-74.9,-57.9L-71.5,-60.2L-68.0,-62.4L-64.3,-64.5L-60.4,-66.4L-56.4,-68.0L-52.4,-69.5L-50.8,-67.5L-49.1,-65.3L-47.2,-62.8L-45.2,-60.2L-43.1,-57.5L-40.9,-54.6L-38.5,-51.6L-36.2,-48.5L-38.1,-44.2L-39.9,-39.6L-41.6,-35.0L-43.2,-30.2L-44.7,-25.4L-46.1,-20.5L-47.3,-15.6L-48.5,-10.7L-52.5,-8.7L-56.4,-6.6L-60.3,-4.5L-64.0,-2.4L-67.6,-0.3L-70.9,1.9L-74.0,4.0L-76.9,6.0L-79.7,3.4L-82.2,0.8L-84.6,-1.9L-86.8,-4.6L-88.8,-7.3L-90.5,-9.9L-91.9,-12.5Z" to 0xFFFFFFFF,
        "M81.2,39.9L78.7,40.1L75.9,40.2L72.9,40.3L69.7,40.2L66.3,40.0L62.8,39.7L59.1,39.4L55.4,38.9L55.4,34.4L55.3,29.8L55.0,25.0L54.6,20.1L54.1,15.2L53.4,10.3L52.6,5.4L51.7,0.5L55.1,-2.3L58.5,-5.2L61.7,-8.2L64.8,-11.1L67.7,-14.0L70.4,-16.8L72.9,-19.6L75.2,-22.2L78.2,-19.4L81.0,-16.4L83.7,-13.4L86.1,-10.3L88.3,-7.2L90.3,-4.1L92.0,-1.0L93.5,2.1L92.8,6.9L91.8,11.7L90.6,16.6L89.2,21.4L87.5,26.2L85.6,30.9L83.5,35.4Z" to 0xFF0E1612,
        "M-12.6,49.3L-8.2,51.5L-3.7,53.6L0.8,55.6L5.4,57.5L10.0,59.2L14.5,60.7L18.9,62.1L23.2,63.3L22.6,67.0L22.0,70.7L21.2,74.2L20.5,77.5L19.6,80.7L18.8,83.6L17.8,86.2L16.9,88.6L12.0,89.6L7.1,90.4L2.0,91.0L-3.0,91.4L-8.1,91.4L-13.1,91.3L-18.0,90.9L-22.9,90.3L-25.4,88.1L-27.8,85.6L-30.3,82.8L-32.6,79.8L-34.9,76.6L-37.1,73.2L-39.2,69.7L-41.1,66.0L-37.9,64.5L-34.5,62.8L-31.0,60.9L-27.4,58.9L-23.8,56.7L-20.1,54.3L-16.3,51.8Z" to 0xFF0E1612,
        "M51.7,0.5L47.6,-1.2L43.4,-3.0L39.0,-4.8L34.5,-6.6L29.9,-8.4L25.2,-10.1L20.5,-11.8L15.8,-13.5L14.4,-18.2L13.0,-23.0L11.5,-27.8L9.9,-32.5L8.3,-37.1L6.7,-41.6L5.1,-46.0L3.6,-50.2L6.6,-53.5L9.6,-56.7L12.6,-59.9L15.7,-62.8L18.6,-65.6L21.6,-68.3L24.4,-70.7L27.1,-72.9L31.9,-71.8L36.6,-70.5L41.4,-69.0L46.0,-67.3L50.5,-65.4L54.8,-63.4L59.0,-61.2L63.0,-58.9L65.1,-54.8L67.1,-50.5L68.9,-46.1L70.5,-41.4L72.0,-36.7L73.3,-31.9L74.4,-27.1L75.2,-22.2L72.9,-19.6L70.4,-16.8L67.7,-14.0L64.8,-11.1L61.7,-8.2L58.5,-5.2L55.1,-2.3Z" to 0xFFF0F2F1,
        "M-41.1,66.0L-45.5,63.9L-49.9,61.5L-54.2,59.0L-58.4,56.4L-62.4,53.5L-66.2,50.6L-69.9,47.5L-73.2,44.4L-74.4,39.9L-75.3,35.3L-76.1,30.6L-76.7,25.7L-77.0,20.8L-77.2,15.8L-77.2,10.9L-76.9,6.0L-74.0,4.0L-70.9,1.9L-67.6,-0.3L-64.0,-2.4L-60.3,-4.5L-56.4,-6.6L-52.5,-8.7L-48.5,-10.7L-44.8,-8.1L-41.1,-5.4L-37.1,-2.6L-33.1,0.1L-28.9,2.9L-24.7,5.6L-20.5,8.3L-16.3,10.9L-16.0,15.9L-15.6,20.8L-15.2,25.8L-14.8,30.7L-14.3,35.6L-13.8,40.3L-13.2,44.9L-12.6,49.3L-16.3,51.8L-20.1,54.3L-23.8,56.7L-27.4,58.9L-31.0,60.9L-34.5,62.8L-37.9,64.5Z" to 0xFFF0F2F1,
        "M-12.6,49.3L-13.2,44.9L-13.8,40.3L-14.3,35.6L-14.8,30.7L-15.2,25.8L-15.6,20.8L-16.0,15.9L-16.3,10.9L-12.4,8.0L-8.4,4.9L-4.3,1.8L-0.2,-1.3L3.9,-4.4L7.9,-7.5L11.9,-10.5L15.8,-13.5L20.5,-11.8L25.2,-10.1L29.9,-8.4L34.5,-6.6L39.0,-4.8L43.4,-3.0L47.6,-1.2L51.7,0.5L52.6,5.4L53.4,10.3L54.1,15.2L54.6,20.1L55.0,25.0L55.3,29.8L55.4,34.4L55.4,38.9L51.8,42.3L48.1,45.7L44.2,49.0L40.1,52.1L36.0,55.2L31.7,58.1L27.5,60.8L23.2,63.3L18.9,62.1L14.5,60.7L10.0,59.2L5.4,57.5L0.8,55.6L-3.7,53.6L-8.2,51.5Z" to 0xFFE2E6E4,
        "M-48.5,-10.7L-47.3,-15.6L-46.1,-20.5L-44.7,-25.4L-43.2,-30.2L-41.6,-35.0L-39.9,-39.6L-38.1,-44.2L-36.2,-48.5L-31.5,-49.1L-26.7,-49.7L-21.7,-50.1L-16.7,-50.4L-11.6,-50.5L-6.5,-50.5L-1.4,-50.4L3.6,-50.2L5.1,-46.0L6.7,-41.6L8.3,-37.1L9.9,-32.5L11.5,-27.8L13.0,-23.0L14.4,-18.2L15.8,-13.5L11.9,-10.5L7.9,-7.5L3.9,-4.4L-0.2,-1.3L-4.3,1.8L-8.4,4.9L-12.4,8.0L-16.3,10.9L-20.5,8.3L-24.7,5.6L-28.9,2.9L-33.1,0.1L-37.1,-2.6L-41.1,-5.4L-44.8,-8.1Z" to 0xFF2A3830,
    )

    val faces: List<Pair<Path, Color>> by lazy {
        BALL_FACES.map { (d, c) -> androidx.compose.ui.graphics.vector.PathParser().parsePathString(d).toPath() to Color(c) }
    }
}
