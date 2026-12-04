package com.mactahmin.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.updateTransition
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.movableContentOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Kenardan geri kaydırma düzeni (App.kt): önceki sayfa hareket sürerken altta çizilir, geri onaylanınca aynı
 * karede sayfa geçişine taşınır. Aynı durum anahtarı iki kez kaydedilip çökmemeli, sayfanın durumu korunmalı.
 */
@RunWith(RobolectricTestRunner::class)
class SwipeRevealTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun underPageKeepsStateAcrossPop() {
        val stack = mutableStateListOf("A")
        var gesture by mutableFloatStateOf(0f)
        rule.setContent {
            val holder = rememberSaveableStateHolder()
            val hosts = remember { HashMap<String, @Composable (String, @Composable (String) -> Unit) -> Unit>() }
            fun host(k: String) = hosts.getOrPut(k) {
                movableContentOf { p: String, body: @Composable (String) -> Unit -> holder.SaveableStateProvider(k) { body(p) } }
            }
            val body: @Composable (String) -> Unit = { p ->
                var n by rememberSaveable { mutableIntStateOf(0) }
                Text("$p:$n", Modifier.clickable { n++ })
            }
            val t = updateTransition(stack.last() to stack.size, label = "t")
            Box {
                val under = if (gesture > 0f && stack.size > 1 && t.currentState == t.targetState) stack[stack.size - 2] else null
                Box { if (under != null) { host(under)(under, body); Box(Modifier) } }
                t.AnimatedContent(
                    transitionSpec = { EnterTransition.None togetherWith fadeOut() },
                    contentKey = { it.first },
                ) { (p, _) -> Box { host(p)(p, body) } }
            }
        }
        repeat(3) { rule.onNodeWithText("A:${it}").performClick() }
        rule.onNodeWithText("A:3").assertExists()
        rule.runOnIdle { stack.add("B") }
        rule.waitForIdle()
        rule.onNodeWithText("A:3").assertDoesNotExist()
        // hareket başladı: A altta, durumu geri yüklenmiş
        rule.runOnIdle { gesture = 0.5f }
        rule.onNodeWithText("A:3").assertExists()
        // vazgeçildi, sonra yeniden başladı: durum kaybolmaz
        rule.runOnIdle { gesture = 0f }
        rule.onNodeWithText("A:3").assertDoesNotExist()
        rule.runOnIdle { gesture = 0.2f }
        rule.onNodeWithText("A:3").assertExists()
        // geri onaylandı: alttaki A aynı karede geçişe taşınır
        rule.runOnIdle { Snapshot.withMutableSnapshot { gesture = 0f; stack.removeAt(stack.lastIndex) } }
        rule.waitForIdle()
        rule.onNodeWithText("A:3").performClick()
        rule.onNodeWithText("A:4").assertExists()
        // yeniden ileri / geri: durum hâlâ saklanıyor
        rule.runOnIdle { stack.add("C") }
        rule.waitForIdle()
        rule.runOnIdle { gesture = 0.3f }
        rule.onNodeWithText("A:4").assertExists()
        rule.runOnIdle { Snapshot.withMutableSnapshot { gesture = 0f; stack.removeAt(stack.lastIndex) } }
        rule.waitForIdle()
        rule.onNodeWithText("A:4").assertExists()
        // geri oku (hareketsiz): olağan geçiş
        rule.runOnIdle { stack.add("D") }
        rule.waitForIdle()
        rule.runOnIdle { stack.removeAt(stack.lastIndex) }
        rule.waitForIdle()
        rule.onNodeWithText("A:4").assertExists()
    }
}
