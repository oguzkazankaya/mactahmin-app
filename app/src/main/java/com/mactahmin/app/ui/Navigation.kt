package com.mactahmin.app.ui

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight

/** Alt çubuktaki ana bölümler */
enum class MainTab(val label: String, val icon: ImageVector) {
    Matches("Maçlar", Icons.Filled.Home),
    Favorites("Favoriler", Icons.Filled.Star),
    Table("Puan Durumu", Icons.AutoMirrored.Filled.List),
    Record("Karne", Icons.Filled.CheckCircle),
}

/** Yığın bir ana bölümün ilk sayfasındaysa o bölüm (alt çubuk görünür), değilse null */
fun mainTab(stack: List<Page>): MainTab? = when {
    stack.isEmpty() -> MainTab.Matches
    stack.size > 1 -> null
    else -> when (stack[0]) {
        is Page.Favorites -> MainTab.Favorites
        is Page.Table -> MainTab.Table
        is Page.Record -> MainTab.Record
        else -> null
    }
}

/** Ana bölümler arası geçiş: eski bölüm söner, yeni bölüm hafifçe büyüyerek belirir ("fade through") */
fun <S> AnimatedContentTransitionScope<S>.tabTransition(): ContentTransform =
    (
        fadeIn(tween(Motion.SHORT, delayMillis = 70, easing = Motion.EmphasizedDecelerate)) +
            scaleIn(tween(Motion.SHORT, delayMillis = 70, easing = Motion.EmphasizedDecelerate), initialScale = 0.96f)
        )
        .togetherWith(fadeOut(tween(90)))
        .using(SizeTransform(clip = false))

@Composable
fun MainNavBar(selected: MainTab, onSelect: (MainTab) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val dark = isDarkTheme()
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (dark) 0.8f else 0.5f))
        NavigationBar(
            containerColor = if (dark) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLowest,
            tonalElevation = androidx.compose.ui.unit.Dp(0f),
        ) {
            MainTab.entries.forEach { t ->
                val on = t == selected
                NavigationBarItem(
                    selected = on,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onSelect(t)
                    },
                    icon = { Icon(t.icon, contentDescription = null) },
                    label = { Text(t.label, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        selectedTextColor = MaterialTheme.colorScheme.primary,
                        indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    ),
                )
            }
        }
    }
}
