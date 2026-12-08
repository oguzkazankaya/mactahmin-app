package com.mactahmin.app.ui

import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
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
 * Uygulama öğreticisi (kullanıcının verdiği ad): ilk kurulumda bir kez açılır (site: docs/assets/m/core.js `tutorial`, aynı adımlar ve metinler).
 * Çizim yok: uygulamanın kendi ekranı karartılır, anlatılan gerçek öğe (gün şeridi, maç satırı, yıldız, menü)
 * aydınlık bir pencereyle açılır, yanında açıklama balonu durur. Öğeler kendilerini [tutorialTarget] ile bildirir;
 * ekranda olmayan öğenin adımı atlanır. Olasılık yüzdesi gösterilmez (kullanıcı kuralı).
 */
object Tutorial {
    /** [target] null: ortada karşılama balonu */
    /** [rules]: forum öğreticisinin son adımı; kurallar okunur, "Okudum, anladım" işaretlenmeden bitmez */
    class Step(val target: String?, val title: String, val text: String, val rules: Boolean = false)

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
        Step("forum", "Forum", "Maçları diğer taraftarlarla konuş: bütün maçların yorumları burada bir arada. Bir maçın yorumlarını maç sayfasının Forum sekmesinde de okuyabilirsin."),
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

/**
 * Forum öğreticisi (kullanıcının verdiği ad): foruma ilk girişte bir kez açılır, uygulama öğreticisiyle aynı görünüm
 * (site core.js `forumTour`): sabit kurallar kartı, seviye çerçevesi, beğen / yanıtla, şikâyet menüsü, (ortak forumda) maça git,
 * yorum kutusu; son adımda kurallar okutulur ve "Okudum, anladım" işaretlenmeden devam edilmez (kullanıcı kararı: "Geç"
 * de kurallara götürür, geri tuşu öğreticiyi kapatıp forumdan çıkar). Onaylanınca telefonda `forum_ogretici` işaretlenir;
 * onaylanmadan yorum gönderilmez.
 */
object ForumTutorial {
    /** forum ekranı forum öğreticisini ister; App.kt en üstte çizer (karartma bütün ekranı kaplasın) */
    var pending by mutableStateOf(false)

    val steps: List<Tutorial.Step> = listOf(
        Tutorial.Step(
            null, "Foruma hoş geldin",
            "Maçları burada birlikte konuşuyoruz. Kısaca nelerin nerede olduğunu gösterelim.",
        ),
        Tutorial.Step(
            "f_rules", "Forum kuralları",
            "Kurallar forumun en üstünde sabit; dokununca hepsini okursun. Saygılı ol: küfür, hakaret ve reklam yok.",
        ),
        Tutorial.Step(
            "f_avatar", "Seviye çerçevesi",
            "Profil fotoğrafının çerçevesi seviyenin renginde, altındaki numara seviyen. Yorum yaparak ve beğeni toplayarak seviye atlarsın; fotoğrafa ya da ada dokununca üye kartı açılır.",
        ),
        Tutorial.Step("f_actions", "Beğen ve yanıtla", "Beğendiğin yoruma kalp bırak, Yanıtla ile sohbete katıl."),
        Tutorial.Step(
            "f_menu", "Şikâyet ve engelleme",
            "Kurala aykırı bir yorum, uygunsuz ad ya da fotoğraf gördüğünde tartışmaya girme: buradan şikâyet et ya da yazanı engelle.",
        ),
        Tutorial.Step("f_open", "Maçın forumu", "Maç adına dokununca o maçın forumu açılır; yorumunu orada yazarsın."),
        Tutorial.Step(
            "f_write", "Yorum yaz",
            "Yorumunu buraya yaz. Yazmak, beğenmek ve yanıtlamak için üye girişi gerekir; profil fotoğrafını Hesabım'dan eklersin.",
        ),
        Tutorial.Step(
            null, "Son adım: forum kuralları",
            "Foruma devam etmeden önce kuralları bir kez oku.",
            rules = true,
        ),
    )

    fun shouldShow(context: android.content.Context): Boolean =
        !context.getSharedPreferences("ayarlar", android.content.Context.MODE_PRIVATE).getBoolean("forum_ogretici", false)

    /** forum ekranında en az bir yorum görününce çağrılır */
    fun request(context: android.content.Context) {
        if (!pending && shouldShow(context)) pending = true
    }

    fun done(context: android.content.Context) {
        context.getSharedPreferences("ayarlar", android.content.Context.MODE_PRIVATE).edit().putBoolean("forum_ogretici", true).apply()
        pending = false
    }

    /** kurallar onaylanmadan kapatıldı (geri tuşu): bir sonraki forum açılışında yeniden */
    fun cancel() { pending = false }
}

/** Öğreticilerin (uygulama ve forum öğreticisi) gösterdiği öğelerin ekrandaki yerleri (yalnızca öğretici açıkken tutulur) */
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
fun TutorialOverlay(
    start: Int = 0,
    steps: List<Tutorial.Step> = Tutorial.steps,
    finish: String = "Başla",
    onCancel: (() -> Unit)? = null,
    onDone: () -> Unit,
) {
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
        val avail = steps.indices.filter { i ->
            val t = steps[i].target
            t == null || !settled || TutorialTargets.best(t, origin.y + screenH) != null
        }
        val pos = avail.indexOf(index).coerceAtLeast(0)
        val step = steps[avail.getOrElse(pos) { 0 }]
        val last = pos >= avail.lastIndex
        // kural adımı atlanamaz: "Geç" oraya götürür
        val rulesAt = avail.lastOrNull { steps[it].rules }
        var agreed by remember { mutableStateOf(false) }
        fun next() { if (last) onDone() else index = avail[pos + 1] }
        fun skip() { if (rulesAt != null && index != rulesAt) index = rulesAt else onDone() }
        fun back() { if (pos > 0) index = avail[pos - 1] else (onCancel ?: onDone)() }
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
                    if (step.rules) {
                        Spacer(Modifier.height(10.dp))
                        Column(
                            Modifier.heightIn(max = with(density) { (screenH * 0.42f).toDp() })
                                .verticalScroll(androidx.compose.foundation.rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            RuleList()
                            Text(
                                "Kurallara uymayan yorumlar kaldırılır; tekrarında ya da ağır ihlalde hesap süreli veya kalıcı olarak engellenir.",
                                style = MaterialTheme.typography.labelSmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { agreed = !agreed },
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            androidx.compose.material3.Checkbox(checked = agreed, onCheckedChange = { agreed = it })
                            Text("Okudum, anladım", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = cs.onSurface)
                        }
                    }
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
                        if (!last && !step.rules) TextButton(onClick = { skip() }) { Text("Geç", color = cs.onSurfaceVariant) }
                        val canGo = !step.rules || agreed
                        Surface(
                            onClick = { next() },
                            enabled = canGo,
                            shape = RoundedCornerShape(50),
                            color = if (canGo) cs.primary else cs.onSurface.copy(alpha = 0.12f),
                            contentColor = if (canGo) cs.onPrimary else cs.onSurface.copy(alpha = 0.38f),
                        ) {
                            Text(
                                if (last) finish else "İleri",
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
