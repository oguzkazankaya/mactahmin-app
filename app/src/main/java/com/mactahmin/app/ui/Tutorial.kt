package com.mactahmin.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * İlk kurulumda bir kez açılan öğretici (site: docs/assets/m/core.js `tutorial`, aynı adımlar ve metinler).
 * Çizim yok: uygulamanın kendi ekranı karartılır, anlatılan gerçek öğe (gün şeridi, maç satırı, yıldız, menü)
 * aydınlık bir pencereyle açılır, yanında açıklama balonu durur. Öğeler kendilerini [tutorialTarget] ile bildirir;
 * ekranda olmayan öğenin adımı atlanır. Olasılık yüzdesi gösterilmez (kullanıcı kuralı).
 */
object Tutorial {
    /** [target] null: ortada karşılama balonu */
    class Step(val target: String?, val title: String, val text: String)

    val steps: List<Step> = listOf(
        Step(
            null, "Santra Live'a hoş geldin",
            "Canlı skorlar, maç analizleri ve tahmin motorumuzun tahminleri tek yerde. Birkaç adımda nelerin nerede olduğunu gösterelim.",
        ),
        Step("days", "Gün şeridi", "Buradan tarihi seç; liste o günün maçlarıyla açılır. Yanlardaki oklarla bir gün ileri, bir gün geri gidebilirsin."),
        Step(
            "match", "Maçlar",
            "Bir maça dokununca analizi açılır: skor, maç olayları, istatistikler, kadrolar ve tahmin motorumuzun Altın, İdeal, Sürpriz ve Joker tahminleri.",
        ),
        Step(
            "star", "Favoriler",
            "Yıldıza dokunarak maçı favorilerine ekle: listenin en başında görünür; gol, kırmızı kart ve maç sonu bildirimleri telefonuna gelir. Üyelik gerekmez.",
        ),
        Step(
            "menu", "Menü",
            "Puan durumları, tahmin karnesi, favori takımların ve ligler, ayarlar burada. Bir sayfadan çıkmak için ekranın sol kenarından sağa kaydırabilirsin.",
        ),
    )

    /** Gösterildi mi (ayarlar): ilk kurulumda bir kez; güncellemeyle gelen eski kullanıcılara açılmaz */
    fun shouldShow(context: android.content.Context): Boolean {
        val p = context.getSharedPreferences("ayarlar", android.content.Context.MODE_PRIVATE)
        if (p.getBoolean("ogretici", false)) return false
        val fresh = runCatching {
            val info = context.packageManager.getPackageInfo(context.packageName, 0)
            info.firstInstallTime == info.lastUpdateTime
        }.getOrDefault(false)
        if (!fresh) p.edit().putBoolean("ogretici", true).apply()
        return fresh
    }

    fun markSeen(context: android.content.Context) {
        context.getSharedPreferences("ayarlar", android.content.Context.MODE_PRIVATE).edit().putBoolean("ogretici", true).apply()
    }
}

/** Öğreticinin gösterdiği öğelerin ekrandaki yerleri (yalnızca öğretici açıkken tutulur) */
object TutorialTargets {
    var active by mutableStateOf(false)
    private val rects = mutableStateMapOf<String, Rect>()

    fun put(key: String, r: Rect) { rects[key] = r }
    fun remove(key: String) { rects.remove(key) }

    /** Aynı adlı öğelerden ekranda en üstte duranı (ör. listenin ilk maçı); yarısı görünmeyen öğe sayılmaz */
    fun best(id: String, screenH: Float): Rect? =
        rects.entries.filter { it.key.substringBefore('|') == id && it.value.height > 0f && it.value.top >= 0f && it.value.bottom <= screenH }
            .minByOrNull { it.value.top }?.value
}

/** Öğreticide gösterilecek öğe: [id] adım adı, [instance] aynı adlı öğeleri ayırır (ör. maç anahtarı) */
fun Modifier.tutorialTarget(id: String, instance: String = ""): Modifier = composed {
    if (!TutorialTargets.active) return@composed this
    val key = "$id|$instance"
    DisposableEffect(key) { onDispose { TutorialTargets.remove(key) } }
    onGloballyPositioned { if (it.isAttached) TutorialTargets.put(key, it.boundsInWindow()) }
}

@Composable
fun TutorialOverlay(start: Int = 0, onDone: () -> Unit) {
    DisposableEffect(Unit) {
        TutorialTargets.active = true
        onDispose { TutorialTargets.active = false }
    }
    val cs = MaterialTheme.colorScheme
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .onGloballyPositioned { origin = it.positionInWindow() }
            // alttaki uygulamaya dokunuş geçmez
            .pointerInput(Unit) { detectTapGestures { } },
    ) {
        val screenH = with(density) { maxHeight.toPx() }
        val screenW = with(density) { maxWidth.toPx() }
        var index by remember { mutableIntStateOf(start) }
        // öğeler yerleşsin diye kısa bir bekleme; ekranda olmayan öğenin adımı atlanır
        var settled by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { kotlinx.coroutines.delay(350); settled = true }
        val avail = Tutorial.steps.indices.filter { i ->
            val t = Tutorial.steps[i].target
            t == null || !settled || TutorialTargets.best(t, origin.y + screenH) != null
        }
        val pos = avail.indexOf(index).coerceAtLeast(0)
        val step = Tutorial.steps[avail.getOrElse(pos) { 0 }]
        val last = pos >= avail.lastIndex
        fun next() { if (last) onDone() else index = avail[pos + 1] }
        fun back() { if (pos > 0) index = avail[pos - 1] else onDone() }
        BackHandler { back() }

        // pencere: öğenin çevresi 6dp genişletilir; ilk adımda pencere yok (ekranın ortasında sıfır boyut)
        val pad = with(density) { 6.dp.toPx() }
        val target = step.target?.let { TutorialTargets.best(it, origin.y + screenH) }?.translate(-origin)
        val hole = target?.let { Rect(it.left - pad, it.top - pad, it.right + pad, it.bottom + pad) }
            ?: Rect(screenW / 2, screenH / 2, screenW / 2, screenH / 2)
        val spec = tween<Float>(320)
        val l by animateFloatAsState(hole.left, spec, label = "ogr-l")
        val t by animateFloatAsState(hole.top, spec, label = "ogr-t")
        val r by animateFloatAsState(hole.right, spec, label = "ogr-r")
        val b by animateFloatAsState(hole.bottom, spec, label = "ogr-b")
        val ring = cs.primary
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawRect(Color.Black.copy(alpha = 0.72f))
            if (r - l > 1f) {
                val cr = CornerRadius(14.dp.toPx())
                drawRoundRect(Color.Black, Offset(l, t), Size(r - l, b - t), cr, blendMode = BlendMode.Clear)
                drawRoundRect(ring, Offset(l, t), Size(r - l, b - t), cr, style = Stroke(2.dp.toPx()))
            }
        }

        // balon: pencere ekranın üst yarısındaysa altında, değilse üstünde; karşılama adımında ortada
        val gap = 14.dp
        val below = target == null || hole.center.y < screenH / 2
        // pencerenin yeri katmana göre (sistem çubukları dahil): yalnızca ortadaki balon çubuklardan kaçınır
        val bubbleMod = when {
            target == null -> Modifier.align(Alignment.Center).statusBarsPadding().navigationBarsPadding()
            below -> Modifier.align(Alignment.TopCenter).padding(top = with(density) { hole.bottom.toDp() } + gap)
            else -> Modifier.align(Alignment.BottomCenter).padding(bottom = with(density) { (screenH - hole.top).toDp() } + gap)
        }
        Box(bubbleMod.padding(horizontal = 16.dp)) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = cs.surface,
                contentColor = cs.onSurface,
                shadowElevation = 8.dp,
                modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
            ) {
                Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 10.dp)) {
                    // üstte ince marka bandı
                    Box(Modifier.width(36.dp).height(4.dp).background(BrandGradient, CircleShape))
                    Spacer(Modifier.height(12.dp))
                    Text(step.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = cs.onSurface)
                    Spacer(Modifier.height(8.dp))
                    Text(step.text, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // nokta göstergesi
                        Row(Modifier.weight(1f)) {
                            avail.indices.forEach { i ->
                                val on = i == pos
                                val w by animateDpAsState(if (on) 18.dp else 7.dp, label = "nokta")
                                val c by animateColorAsState(if (on) cs.primary else cs.outlineVariant, label = "nokta-renk")
                                Box(Modifier.padding(end = 5.dp).width(w).height(7.dp).background(c, CircleShape))
                            }
                        }
                        if (!last) TextButton(onClick = onDone) { Text("Geç", color = cs.onSurfaceVariant) }
                        Surface(
                            onClick = { next() },
                            shape = RoundedCornerShape(50),
                            color = cs.primary,
                            contentColor = cs.onPrimary,
                        ) {
                            Text(
                                if (last) "Başla" else "İleri",
                                Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
                                style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}
