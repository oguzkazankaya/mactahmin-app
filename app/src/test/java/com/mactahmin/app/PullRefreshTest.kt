package com.mactahmin.app

import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import com.mactahmin.app.core.DataAssembler
import com.mactahmin.app.core.Engine
import com.mactahmin.app.ui.DetailScreen
import com.mactahmin.app.ui.MacTahminTheme
import com.mactahmin.app.ui.MatchesScreen
import com.mactahmin.app.ui.PullRefresh
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/** Aşağı çekerek yenileme: iç içe kaydırma (gün sayfaları / sekmeler + liste) içinden tetiklenir mi */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w390dp-h844dp-xxhdpi")
class PullRefreshTest {
    @get:Rule val rule = createComposeRule()

    private val today: LocalDate = System.getenv("SANTRA_DAY")?.let(LocalDate::parse) ?: LocalDate.now(com.mactahmin.app.core.ISTANBUL)
    private val engine: Engine by lazy {
        val dir = File(System.getProperty("santra.data")!!)
        val plan = DataAssembler.plan(today)
        val texts = DataAssembler.files(plan).associate { (p, _) -> p to File(dir, p).takeIf { it.isFile }?.readText() }
        Engine(DataAssembler.build(plan, { texts[it] }, offline = false), today)
    }

    @Test
    fun matchesAndDetail() {
        val e = engine
        val day = e.calendar.keys.filter { !it.isBefore(today) }.firstOrNull { e.calendar[it].orEmpty().size >= 6 } ?: today
        val a = e.analyze(e.calendar[day].orEmpty().first { e.predictable(it) })
        var calls = 0
        var detail by androidx.compose.runtime.mutableStateOf(false)
        rule.setContent {
            MacTahminTheme {
                PullRefresh(enabled = true, refreshing = false, onRefresh = { calls++ }) {
                    if (detail) DetailScreen(e, a)
                    else MatchesScreen(
                        engine = e, day = day, onDay = {}, collapsed = emptySet(), onToggle = {},
                        listState = rememberLazyListState(), onOpen = {}, live = emptyMap(), goals = emptyMap(), onTable = {},
                    )
                }
            }
        }
        // listenin ortasından aşağı çek
        rule.onRoot().performTouchInput { swipeDown(startY = height * 0.35f, endY = height * 0.95f) }
        rule.waitForIdle()
        assertEquals("maç listesi", 1, calls)
        // yukarı kaydırma yenilemez
        rule.onRoot().performTouchInput { swipeUp(startY = height * 0.9f, endY = height * 0.3f) }
        rule.waitForIdle()
        assertEquals("yukarı kaydırma", 1, calls)
        detail = true
        rule.waitForIdle()
        rule.onRoot().performTouchInput { swipeDown(startY = height * 0.5f, endY = height * 0.98f) }
        rule.waitForIdle()
        // liste aşağı kaydırılmışken ilk çekiş yalnızca başa döndürür; en üstteyken çekiş yeniler
        rule.onRoot().performTouchInput { swipeDown(startY = height * 0.5f, endY = height * 0.98f) }
        rule.waitForIdle()
        assertEquals("maç ayrıntısı", true, calls >= 2)
    }
}
