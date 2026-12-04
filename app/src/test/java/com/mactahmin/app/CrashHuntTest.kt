package com.mactahmin.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.github.takahirom.roborazzi.captureRoboImage
import com.mactahmin.app.core.DataAssembler
import com.mactahmin.app.core.Engine
import com.mactahmin.app.core.Match
import com.mactahmin.app.ui.DetailScreen
import com.mactahmin.app.ui.MacTahminTheme
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/**
 * Çökme taraması: gerçek veriyle çok sayıda maç sayfası telefonsuz açılır (oynanmış / oynanmamış, kilitli kayıtlı,
 * verisi yetersiz kupa, Avrupa, 2026 öncesi). Hata veren maçlar listelenir. Yalnızca -Pshots ile çalışır.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class CrashHuntTest {
    private val out = File(System.getProperty("santra.out") ?: "build/shots", "tarama").apply { mkdirs() }
    private val today: LocalDate = System.getenv("SANTRA_DAY")?.let(LocalDate::parse) ?: LocalDate.now(com.mactahmin.app.core.ISTANBUL)

    private val engine: Engine by lazy {
        val dir = File(System.getProperty("santra.data")!!)
        val plan = DataAssembler.plan(today)
        val texts = DataAssembler.files(plan).associate { (p, _) -> p to File(dir, p).takeIf { it.isFile }?.readText() }
        Engine(DataAssembler.build(plan, { texts[it] }, offline = false), today)
    }

    private fun render(name: String, content: @Composable () -> Unit) {
        captureRoboImage(File(out, "$name.png").path) {
            MacTahminTheme { Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Box { content() } } }
        }
    }

    @Test
    fun detailPages() {
        val e = engine
        val all = e.calendar.values.flatten()
        val pick = ArrayList<Match>()
        for ((_, ms) in all.groupBy { it.comp }) {
            val (played, upcoming) = ms.partition { it.played }
            val pred = played.filter { e.predictable(it) }
            pick += pred.takeLast(4) + upcoming.take(4) + played.filter { !e.predictable(it) }.takeLast(1)
            pick += ms.filter { e.analyze(it).limited }.take(2)
        }
        val fails = ArrayList<String>()
        for ((i, m) in pick.distinctBy { it.key }.withIndex()) {
            try {
                val a = e.analyze(m)
                render("m$i") { DetailScreen(e, a) }
            } catch (t: Throwable) {
                fails += "${m.key}: ${t::class.simpleName}: ${t.message}\n  " + t.stackTrace.take(8).joinToString("\n  ")
            }
        }
        // karne (son 14 gün) ve günlük çözümlemeler
        for (k in 0L..14L) {
            val d = today.minusDays(k)
            try { e.dayAnalyses(d) } catch (t: Throwable) { fails += "gün $d: ${t::class.simpleName}: ${t.message}" }
        }
        File(out, "sonuc.txt").writeText("${pick.size} maç denendi, ${fails.size} hata\n" + fails.joinToString("\n"))
        println("TARAMA: ${pick.size} maç, ${fails.size} hata")
        fails.forEach { println(it) }
    }
}
