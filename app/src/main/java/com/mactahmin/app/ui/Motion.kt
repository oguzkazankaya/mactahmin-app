package com.mactahmin.app.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.filled.Star
import androidx.compose.ui.res.vectorResource
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * Uygulamanın hareket dili: bütün geçişler aynı yumuşak eğriyle (Material "emphasized") ve aynı sürelerle.
 * Sayfa geçişleri, açılıp kapanan bölümler, dokunma tepkisi buradan.
 */
object Motion {
    /** hızlı başlayıp yumuşakça yerine oturan eğri (sayfa ve bölüm geçişleri) */
    val Emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    /** girişler: yavaşlayarak gelir */
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)
    /** çıkışlar: hızlanarak gider */
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)
    const val PAGE_IN = 420
    const val PAGE_OUT = 220
    const val SHORT = 260

    /** dokunma, açılıp kapanma: hafif esneyen yay */
    fun <T> softSpring() = spring<T>(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
}

/**
 * Sayfa geçişi: ileri gidilince yeni sayfa sağdan hafifçe kayıp belirir, eski sayfa biraz geri çekilip söner;
 * geri dönünce tersi. Aynı derinlikte sayfa değişirse (ör. puan durumunda başka lig) yalnızca yumuşak geçiş.
 */
fun <S> AnimatedContentTransitionScope<S>.pageTransition(fromDepth: Int, toDepth: Int): ContentTransform {
    val inSpec = tween<androidx.compose.ui.unit.IntOffset>(Motion.PAGE_IN, easing = Motion.EmphasizedDecelerate)
    val outSpec = tween<androidx.compose.ui.unit.IntOffset>(Motion.PAGE_OUT, easing = Motion.EmphasizedAccelerate)
    return when {
        toDepth > fromDepth ->
            (slideInHorizontally(inSpec) { it / 6 } + fadeIn(tween(Motion.PAGE_IN, easing = Motion.EmphasizedDecelerate)))
                .togetherWith(
                    slideOutHorizontally(outSpec) { -it / 14 } + fadeOut(tween(Motion.PAGE_OUT)) +
                        scaleOut(tween(Motion.PAGE_OUT, easing = Motion.EmphasizedAccelerate), targetScale = 0.97f),
                )
                .apply { targetContentZIndex = toDepth.toFloat() }
        toDepth < fromDepth ->
            (
                slideInHorizontally(inSpec) { -it / 14 } + fadeIn(tween(Motion.PAGE_IN, easing = Motion.EmphasizedDecelerate)) +
                    scaleIn(tween(Motion.PAGE_IN, easing = Motion.EmphasizedDecelerate), initialScale = 0.97f)
                )
                .togetherWith(slideOutHorizontally(outSpec) { it / 6 } + fadeOut(tween(Motion.PAGE_OUT)))
                .apply { targetContentZIndex = toDepth.toFloat() }
        else -> fadeIn(tween(Motion.SHORT, delayMillis = 60)).togetherWith(fadeOut(tween(120)))
    }.using(SizeTransform(clip = false))
}

/** Basılıyken hafifçe küçülür, bırakınca yayla yerine döner (kartlara "dokunulabilir" yumuşaklık verir) */
fun Modifier.pressScale(source: InteractionSource, pressed: Float = 0.97f): Modifier = composed {
    val down by source.collectIsPressedAsState()
    val s by animateFloatAsState(
        if (down) pressed else 1f,
        spring(dampingRatio = 0.6f, stiffness = Spring.StiffnessMedium),
        label = "bas",
    )
    graphicsLayer { scaleX = s; scaleY = s }
}

/** clickable + basınca küçülme */
fun Modifier.softClickable(
    onClickLabel: String? = null,
    role: Role? = Role.Button,
    pressed: Float = 0.98f,
    onClick: () -> Unit,
): Modifier = composed {
    val src = remember { MutableInteractionSource() }
    pressScale(src, pressed).clickable(
        interactionSource = src,
        indication = LocalIndication.current,
        onClickLabel = onClickLabel,
        role = role,
        onClick = onClick,
    )
}

/**
 * Yumuşak gölge: açık temada yeşile çalan, yayvan, çok hafif bir gölge (sert çerçeve yerine);
 * koyu temada gölge görünmediği için yalnızca ince kenar kullanılır.
 */
fun Modifier.softShadow(shape: Shape, dark: Boolean, elevation: androidx.compose.ui.unit.Dp = 6.dp): Modifier =
    if (dark) this else shadow(elevation, shape, clip = false, ambientColor = SHADOW_TINT, spotColor = SHADOW_TINT)

private val SHADOW_TINT = Color(0xFF0B4D2C)

/** Uygulamanın kartı: geniş yuvarlak köşe, beyaz yüzey, yumuşak gölge ve neredeyse görünmeyen kenar */
@Composable
fun SoftCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val dark = isDarkTheme()
    val shape = MaterialTheme.shapes.large
    val colors = CardDefaults.cardColors(
        containerColor = if (dark) MaterialTheme.colorScheme.surfaceContainerLow else MaterialTheme.colorScheme.surfaceContainerLowest,
    )
    if (onClick == null) {
        Card(modifier.softShadow(shape, dark), shape = shape, colors = colors, border = softBorder(), content = content)
    } else {
        val src = remember { MutableInteractionSource() }
        Card(
            onClick = onClick,
            modifier = modifier.pressScale(src, 0.98f).softShadow(shape, dark),
            shape = shape,
            colors = colors,
            border = softBorder(),
            interactionSource = src,
            content = content,
        )
    }
}

/** Kartların kenarı: açık temada çok soluk (gölge taşıyor), koyu temada biraz daha belirgin */
@Composable
fun softBorder(): BorderStroke =
    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isDarkTheme()) 0.8f else 0.45f))

/**
 * Oran / yüzde göstergeleri için: ilk görünüşte [start] değerinden hedefe dolar, değer değişince (canlı maç)
 * yeni değere yumuşakça kayar.
 */
@Composable
fun animatedShare(target: Float, start: Float = 0f, delayMillis: Int = 0): Float {
    val a = remember { androidx.compose.animation.core.Animatable(start) }
    androidx.compose.runtime.LaunchedEffect(target) {
        if (a.value == start && delayMillis > 0) kotlinx.coroutines.delay(delayMillis.toLong())
        a.animateTo(target, tween(700, easing = Motion.Emphasized))
    }
    return a.value
}

/**
 * Hap şeklinde sekmeler: seçili sekmenin arkasında yumuşak renkli bir hap kayarak yer değiştirir (alt çizgi yok).
 * [scrollable] false ise sekmeler genişliği eşit paylaşır.
 */
@Composable
/** live: yanında yanıp sönen canlı işareti olan sekmeler (ör. canlı maçta Tahminler) */
fun PillTabRow(selected: Int, titles: List<String>, onSelect: (Int) -> Unit, scrollable: Boolean = true, live: Set<Int> = emptySet()) {
    val cs = MaterialTheme.colorScheme
    val indicator: @Composable (List<androidx.compose.material3.TabPosition>) -> Unit = { positions ->
        if (selected in positions.indices) {
            androidx.compose.foundation.layout.Box(
                androidx.compose.material3.TabRowDefaults.run { Modifier.tabIndicatorOffset(positions[selected]) }
                    .fillMaxHeight()
                    .padding(horizontal = 4.dp, vertical = 7.dp)
                    .background(cs.primary.copy(alpha = 0.13f), androidx.compose.foundation.shape.CircleShape),
            )
        }
    }
    val tabs: @Composable () -> Unit = {
        titles.forEachIndexed { i, t ->
            val on = i == selected
            androidx.compose.material3.Tab(
                selected = on,
                onClick = { onSelect(i) },
                selectedContentColor = cs.primary,
                unselectedContentColor = cs.onSurfaceVariant,
                text = {
                    androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        if (i in live) {
                            PulsingDot()
                            androidx.compose.foundation.layout.Spacer(Modifier.width(7.dp))
                        }
                        androidx.compose.material3.Text(
                            t,
                            maxLines = 1,
                            fontWeight = if (on) androidx.compose.ui.text.font.FontWeight.SemiBold else androidx.compose.ui.text.font.FontWeight.Normal,
                        )
                    }
                },
            )
        }
    }
    if (scrollable) {
        androidx.compose.material3.ScrollableTabRow(
            selectedTabIndex = selected,
            edgePadding = 12.dp,
            containerColor = Color.Transparent,
            indicator = indicator,
            divider = {},
            tabs = tabs,
        )
    } else {
        androidx.compose.material3.TabRow(
            selectedTabIndex = selected,
            containerColor = Color.Transparent,
            indicator = indicator,
            divider = {},
            tabs = tabs,
        )
    }
}


/** Favori yıldızı: dokununca hafif titreşim, yıldız küçük bir zıplamayla dolar / boşalır */
@Composable
fun FavStar(on: Boolean, modifier: Modifier, size: androidx.compose.ui.unit.Dp, offColor: Color, onColor: Color = Color(0xFFFFC107), onClick: () -> Unit) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val bounce = remember { androidx.compose.animation.core.Animatable(1f) }
    // ilk çizimde zıplamaz, yalnızca değişince
    val first = remember { booleanArrayOf(true) }
    androidx.compose.runtime.LaunchedEffect(on) {
        if (first[0]) { first[0] = false; return@LaunchedEffect }
        bounce.snapTo(0.6f)
        bounce.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMedium))
    }
    androidx.compose.material3.IconButton(
        onClick = {
            haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
            onClick()
        },
        modifier = modifier,
    ) {
        androidx.compose.material3.Icon(
            if (on) androidx.compose.material.icons.Icons.Filled.Star
            else androidx.compose.ui.graphics.vector.ImageVector.vectorResource(com.mactahmin.app.R.drawable.ic_star_border),
            contentDescription = if (on) "Favorilerden çıkar" else "Favorilerime ekle",
            tint = if (on) onColor else offColor,
            modifier = Modifier.size(size).graphicsLayer { scaleX = bounce.value; scaleY = bounce.value },
        )
    }
}

/** Kenarsız, yumuşak hap düğme (liste araçları) */
@Composable
fun SoftChip(
    text: String,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
    // son parametre bir işlev değil: sondaki { } yanlışlıkla simge yerine geçmesin
    selected: Boolean = false,
    /** yalnızca simgeli çipin ekran okuyucu açıklaması */
    description: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val dark = isDarkTheme()
    val cs = MaterialTheme.colorScheme
    val shape = androidx.compose.foundation.shape.RoundedCornerShape(50)
    // seçili: yeşile çalan dolgu (hap sekmelerdeki gibi); seçili değil: beyaz, ince gölgeli
    val bg by androidx.compose.animation.animateColorAsState(
        when {
            selected -> cs.primaryContainer
            dark -> cs.surfaceContainerLow
            else -> cs.surfaceContainerLowest
        },
        androidx.compose.animation.core.tween(Motion.SHORT),
        label = "cip",
    )
    val press = androidx.compose.runtime.remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = shape,
        color = bg,
        contentColor = if (selected) cs.onPrimaryContainer else cs.onSurface,
        border = if (selected) null else softBorder(),
        interactionSource = press,
        modifier = Modifier.pressScale(press).softShadow(shape, dark, if (selected) 0.dp else 2.dp)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
    ) {
        androidx.compose.foundation.layout.Row(
            Modifier.padding(start = if (leading != null) 10.dp else 16.dp, end = if (text.isEmpty() || trailing != null) 10.dp else 16.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp),
        ) {
            leading?.invoke()
            if (text.isNotEmpty()) androidx.compose.material3.Text(
                text,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = if (selected) androidx.compose.ui.text.font.FontWeight.SemiBold else null,
                maxLines = 1,
                softWrap = false,
            )
            trailing?.invoke()
        }
    }
}

/** Yüklenirken gösterilen silik kart taslağı (yavaşça nefes alır) */
@Composable
fun SkeletonCard(rows: Int = 3) {
    val a by androidx.compose.animation.core.rememberInfiniteTransition(label = "iskelet").animateFloat(
        initialValue = 0.45f,
        targetValue = 0.9f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(
            tween(900, easing = Motion.Emphasized),
            androidx.compose.animation.core.RepeatMode.Reverse,
        ),
        label = "nefes",
    )
    val c = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val bar: @Composable (androidx.compose.ui.unit.Dp, androidx.compose.ui.unit.Dp) -> Unit = { w, h ->
        androidx.compose.foundation.layout.Box(
            Modifier.size(w, h).background(c, androidx.compose.foundation.shape.RoundedCornerShape(50)),
        )
    }
    SoftCard(Modifier.fillMaxWidth().graphicsLayer { alpha = a }) {
        androidx.compose.foundation.layout.Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
            bar(160.dp, 14.dp)
            repeat(rows) {
                androidx.compose.foundation.layout.Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    bar(34.dp, 10.dp)
                    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    bar(90.dp, 12.dp)
                    androidx.compose.foundation.layout.Spacer(Modifier.width(14.dp))
                    bar(18.dp, 12.dp)
                    androidx.compose.foundation.layout.Spacer(Modifier.width(14.dp))
                    bar(90.dp, 12.dp)
                    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/** Açılır bölüm oku: kapanınca yumuşakça döner (yazı oku ▴ / ▾ yerine) */
@Composable
fun ExpandChevron(closed: Boolean, modifier: Modifier = Modifier, tint: Color = Color.Unspecified) {
    val turn by animateFloatAsState(if (closed) 180f else 0f, Motion.softSpring(), label = "ok")
    androidx.compose.material3.Icon(
        androidx.compose.material.icons.Icons.Filled.KeyboardArrowUp,
        contentDescription = null,
        tint = if (tint == Color.Unspecified) androidx.compose.material3.LocalContentColor.current else tint,
        modifier = modifier.size(22.dp).graphicsLayer { rotationZ = turn },
    )
}
