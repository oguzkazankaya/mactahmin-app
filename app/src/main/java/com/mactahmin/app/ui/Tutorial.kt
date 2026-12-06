package com.mactahmin.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * İlk kurulumda bir kez açılan öğretici (site: docs/assets/m/tutorial.js aynı sayfalar ve metinler).
 * Kaydırılan sayfalar: üstte yeşil bantta çizim, altta başlık ve kısa açıklama, en altta nokta göstergesi ve düğmeler.
 * Olasılık yüzdesi gösterilmez (kullanıcı kuralı); tahmin kartlarında yalnızca türlerin adı ve renkleri.
 */
object Tutorial {
    class Step(val title: String, val text: String, val art: @Composable () -> Unit)

    val steps: List<Step> = listOf(
        Step(
            "Santra Live'a hoş geldin",
            "Canlı skorlar, maç analizleri ve Santra Live Tahmin Motoru'nun tahminleri tek yerde. Birkaç adımda nelerin nerede olduğunu gösterelim.",
        ) { LogoMark(120.dp) },
        Step(
            "Maçlar",
            "Üstteki gün şeridinden tarihi seç. Bir maça dokununca analizi açılır: skor, maç olayları, istatistikler, kadrolar ve tahminler.",
        ) { ArtIcon(Icons.Filled.DateRange) },
        Step(
            "Tahmin kartları",
            "Motor her maç için en fazla dört özel tahmin seçer: Altın, İdeal, Sürpriz ve Joker. Kartın halkasındaki yüzde, o türün bugüne kadarki başarısıdır.",
        ) { CardsArt() },
        Step(
            "Favoriler ve bildirimler",
            "Takımlarını favorilerine ekle: maçları listenin en başında görünür; gol, kırmızı kart, ilk 11 ve maç sonu bildirimleri telefonuna gelir. Ligleri de favorileyebilirsin.",
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                ArtIcon(Icons.Filled.Star, Color(0xFFFFC83D))
                ArtIcon(Icons.Filled.Notifications)
            }
        },
        Step(
            "Menü ve kısayollar",
            "Sağ üstteki menüden puan durumları, tahmin karnesi, favorilerin ve ayarlar açılır. Bir sayfadan çıkmak için ekranın sol kenarından sağa kaydırabilirsin.",
        ) { ArtIcon(Icons.Filled.Menu) },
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

@Composable
private fun ArtIcon(icon: ImageVector, tint: Color = Color.White) {
    Box(
        Modifier.size(96.dp).background(Color.White.copy(alpha = 0.16f), CircleShape),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, Modifier.size(48.dp), tint = tint) }
}

/** Dört tahmin türünün küçük kartları (gerçek kart renkleriyle, yüzde yok) */
@Composable
private fun CardsArt() {
    val kinds = listOf("Altın" to PredictionStyle.GOLD, "İdeal" to PredictionStyle.IDEAL, "Sürpriz" to PredictionStyle.SURPRISE, "Joker" to PredictionStyle.JOKER)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        kinds.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (name, st) ->
                    Box(
                        Modifier.width(112.dp).height(44.dp).background(st.brush, RoundedCornerShape(14.dp)),
                        contentAlignment = Alignment.Center,
                    ) { Text(name, color = st.ink, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall) }
                }
            }
        }
    }
}

@Composable
fun TutorialOverlay(onDone: () -> Unit) {
    val steps = Tutorial.steps
    val pager = rememberPagerState { steps.size }
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val last = pager.currentPage == steps.lastIndex
    // geri tuşu: önceki sayfa, ilk sayfada öğreticiyi kapatır
    BackHandler { if (pager.currentPage > 0) scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } else onDone() }
    Surface(Modifier.fillMaxSize(), color = cs.background) {
        Column(Modifier.fillMaxSize()) {
            HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth()) { i ->
                val s = steps[i]
                Column(Modifier.fillMaxSize()) {
                    // üst: yeşil bant ve çizim
                    Box(
                        Modifier.fillMaxWidth().weight(1f).background(BrandGradient, RoundedCornerShape(bottomStart = 36.dp, bottomEnd = 36.dp)).statusBarsPadding(),
                        contentAlignment = Alignment.Center,
                    ) { s.art() }
                    // alt: başlık ve açıklama
                    Column(
                        Modifier.fillMaxWidth().weight(0.8f).padding(horizontal = 28.dp, vertical = 28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(s.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = cs.onBackground, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(14.dp))
                        Text(s.text, style = MaterialTheme.typography.bodyLarge, color = cs.onSurfaceVariant, textAlign = TextAlign.Center)
                    }
                }
            }
            // nokta göstergesi
            Row(Modifier.fillMaxWidth().padding(bottom = 16.dp), horizontalArrangement = Arrangement.Center) {
                steps.indices.forEach { i ->
                    val on = i == pager.currentPage
                    val w by animateDpAsState(if (on) 22.dp else 8.dp, label = "nokta")
                    val c by animateColorAsState(if (on) cs.primary else cs.outlineVariant, label = "nokta-renk")
                    Box(Modifier.padding(horizontal = 4.dp).width(w).height(8.dp).background(c, CircleShape))
                }
            }
            // düğmeler: Geç (son sayfada yok) ve İleri / Başla
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 20.dp, bottom = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (!last) TextButton(onClick = onDone) { Text("Geç", color = cs.onSurfaceVariant) }
                Spacer(Modifier.weight(1f))
                Surface(
                    onClick = { if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                    shape = RoundedCornerShape(50),
                    color = cs.primary,
                    contentColor = cs.onPrimary,
                ) {
                    Text(
                        if (last) "Başla" else "İleri",
                        Modifier.padding(horizontal = 28.dp, vertical = 12.dp),
                        style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}
