package com.mactahmin.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

// Renkler santralive.com ile aynı: açık zemin + beyaz kartlar + ince çizgiler; koyu temada derin yeşil-siyah
private val LightColors = lightColorScheme(
    primary = Color(0xFF13804A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB7F0CB),
    onPrimaryContainer = Color(0xFF00210E),
    secondary = Color(0xFF4F6354),
    secondaryContainer = Color(0xFFDCEFE2),
    onSecondaryContainer = Color(0xFF0C1F13),
    tertiary = Color(0xFF2F6378),
    tertiaryContainer = Color(0xFFC3E8FF),
    onTertiaryContainer = Color(0xFF001E2B),
    background = Color(0xFFF4F8F5),
    onBackground = Color(0xFF13201A),
    surface = Color(0xFFF4F8F5),
    onSurface = Color(0xFF13201A),
    surfaceVariant = Color(0xFFEAF2EC),
    onSurfaceVariant = Color(0xFF55685C),
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color.White,
    surfaceContainer = Color(0xFFEAF2EC),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color.White,
    outline = Color(0xFF9FB3A6),
    outlineVariant = Color(0xFFD5E3D9),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7BE0A5),
    onPrimary = Color(0xFF062B17),
    primaryContainer = Color(0xFF0B4D2C),
    onPrimaryContainer = Color(0xFFB7F0CB),
    secondary = Color(0xFFB6CCB9),
    onSecondary = Color(0xFF213528),
    secondaryContainer = Color(0xFF26372D),
    onSecondaryContainer = Color(0xFFD2E8D5),
    tertiary = Color(0xFF9BCDE4),
    onTertiary = Color(0xFF00344A),
    tertiaryContainer = Color(0xFF0F4B5F),
    onTertiaryContainer = Color(0xFFC3E8FF),
    background = Color(0xFF0E1411),
    onBackground = Color(0xFFE8F0EA),
    surface = Color(0xFF0E1411),
    onSurface = Color(0xFFE8F0EA),
    surfaceVariant = Color(0xFF1F2A24),
    onSurfaceVariant = Color(0xFF9DB0A4),
    surfaceContainerLowest = Color(0xFF0A0F0C),
    surfaceContainerLow = Color(0xFF121A16),
    surfaceContainer = Color(0xFF1F2A24),
    surfaceContainerHigh = Color(0xFF1A241F),
    surfaceContainerHighest = Color(0xFF17201B),
    outline = Color(0xFF4A5B51),
    outlineVariant = Color(0xFF2A3730),
)

/** Sitedeki gibi yuvarlak köşeler */
private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** Marka degradesi (üst çubuk, vurgulu alanlar): sitedeki yeşil bant */
val BrandGradient: Brush = Brush.verticalGradient(listOf(Color(0xFF13804A), Color(0xFF0B4D2C)))

/** Galibiyet / beraberlik / mağlubiyet renkleri */
object ResultColors {
    val win = Color(0xFF2E9D5B)
    val draw = Color(0xFF9E9E9E)
    val loss = Color(0xFFD65151)
    val value = Color(0xFFE0A100)
}

/** Tema seçimi: cihazın moduna uy, her zaman açık ya da her zaman koyu. */
enum class ThemeMode(val label: String) {
    SYSTEM("Cihaz varsayılanı"),
    LIGHT("Açık"),
    DARK("Koyu"),
}

/** Kullanıcının tema seçimi (uygulama kapansa da hatırlanır). */
object ThemePrefs {
    private var prefs: android.content.SharedPreferences? = null

    var mode by mutableStateOf(ThemeMode.SYSTEM)
        private set

    /** Son seçim zamanı (ms; sitedeki seçimle karşılaştırılır, yeni olan kazanır). Eski kurulumda seçim varsa 1. */
    var changedAt = 0L
        private set

    /** Kullanıcı temayı değiştirince (hesaba yazmak için) */
    var onChanged: (() -> Unit)? = null

    /** Sitedeki adlar: light / dark / auto */
    val ThemeMode.web get() = when (this) { ThemeMode.LIGHT -> "light"; ThemeMode.DARK -> "dark"; ThemeMode.SYSTEM -> "auto" }
    fun fromWeb(s: String?): ThemeMode? = when (s) { "light" -> ThemeMode.LIGHT; "dark" -> ThemeMode.DARK; "auto" -> ThemeMode.SYSTEM; else -> null }

    fun init(context: android.content.Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences("ayarlar", android.content.Context.MODE_PRIVATE)
        prefs = p
        mode = ThemeMode.entries.firstOrNull { it.name == p.getString("tema", null) } ?: ThemeMode.SYSTEM
        changedAt = p.getLong("tema_at", if (mode != ThemeMode.SYSTEM) 1L else 0L)
    }

    fun set(m: ThemeMode) {
        apply(m, System.currentTimeMillis())
        onChanged?.invoke()
    }

    /** Hesaptan gelen (sitede seçilen) tema: zamanıyla birlikte saklanır, geri yazılmaz */
    fun apply(m: ThemeMode, at: Long) {
        mode = m
        changedAt = at
        prefs?.edit()?.putString("tema", m.name)?.putLong("tema_at", at)?.apply()
    }
}

/** Seçime göre koyu mu (cihaz varsayılanında cihazın modu) */
@Composable
fun isDarkTheme(): Boolean = when (ThemePrefs.mode) {
    ThemeMode.SYSTEM -> isSystemInDarkTheme()
    ThemeMode.LIGHT -> false
    ThemeMode.DARK -> true
}

@Composable
fun MacTahminTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isDarkTheme()) DarkColors else LightColors,
        shapes = AppShapes,
        typography = AppTypography,
        content = content,
    )
}

/** Tema anahtarı simgeleri (Material "Dark mode" / "Light mode" çizimleri; geniş simge paketini eklememek için) */
object ThemeIcons {
    private fun icon(name: String, d: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(PathParser().parsePathString(d).toNodes(), fill = SolidColor(Color.Black))
        .build()

    /** Renk temaları (Material "palette") */
    val Palette: ImageVector by lazy {
        ImageVector.Builder("Palet", 24.dp, 24.dp, 24f, 24f).addPath(
            PathParser().parsePathString(
                "M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9c0.83,0 1.5,-0.67 1.5,-1.5c0,-0.39 -0.15,-0.74 -0.39,-1.01" +
                    "c-0.23,-0.26 -0.38,-0.61 -0.38,-0.99c0,-0.83 0.67,-1.5 1.5,-1.5L16,16c2.76,0 5,-2.24 5,-5c0,-4.42 -4.03,-8 -9,-8z" +
                    "M6.5,12c-0.83,0 -1.5,-0.67 -1.5,-1.5S5.67,9 6.5,9 8,9.67 8,10.5 7.33,12 6.5,12z" +
                    "M9.5,8C8.67,8 8,7.33 8,6.5S8.67,5 9.5,5s1.5,0.67 1.5,1.5S10.33,8 9.5,8z" +
                    "M14.5,8c-0.83,0 -1.5,-0.67 -1.5,-1.5S13.67,5 14.5,5s1.5,0.67 1.5,1.5S15.33,8 14.5,8z" +
                    "M17.5,12c-0.83,0 -1.5,-0.67 -1.5,-1.5S16.67,9 17.5,9s1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5z",
            ).toNodes(),
            fill = SolidColor(Color.Black),
            pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd,
        ).build()
    }

    /** Diğer işlemler (Material "more_vert") */
    val More: ImageVector by lazy { icon("Diğer", "M12,8c1.1,0 2,-0.9 2,-2s-0.9,-2 -2,-2s-2,0.9 -2,2s0.9,2 2,2zM12,10c-1.1,0 -2,0.9 -2,2s0.9,2 2,2s2,-0.9 2,-2s-0.9,-2 -2,-2zM12,16c-1.1,0 -2,0.9 -2,2s0.9,2 2,2s2,-0.9 2,-2s-0.9,-2 -2,-2z") }

    /** Supervisor'ın ad rozetindeki taç */
    val Crown: ImageVector by lazy { icon("Taç", "M3,7l4.5,4L12,4l4.5,7L21,7l-2,11H5L3,7zM5,20h14v2H5z") }

    /** Yöneticinin ad rozetindeki onaylı kalkan (onay işareti oyuk) */
    val Shield: ImageVector by lazy {
        ImageVector.Builder("Kalkan", 24.dp, 24.dp, 24f, 24f)
            .addPath(
                PathParser().parsePathString("M12,2l8,3v6c0,5 -3.4,9.4 -8,11c-4.6,-1.6 -8,-6 -8,-11V5l8,-3zM10.8,15.6l6,-6l-1.4,-1.4l-4.6,4.6l-2.2,-2.2l-1.4,1.4l3.6,3.6z").toNodes(),
                fill = SolidColor(Color.Black),
                pathFillType = androidx.compose.ui.graphics.PathFillType.EvenOdd,
            )
            .build()
    }

    /** Yenilikler (Material "new_releases") */
    /** Ortak forum (Material "forum") */
    val Forum: ImageVector by lazy { icon("Forum", "M21,6h-2v9H6v2c0,0.55 0.45,1 1,1h11l4,4V7c0,-0.55 -0.45,-1 -1,-1zM17,12V3c0,-0.55 -0.45,-1 -1,-1H3c-0.55,0 -1,0.45 -1,1v14l4,-4h10c0.55,0 1,-0.45 1,-1z") }
    /** Takım tribünü (Material "groups") */
    val Tribune: ImageVector by lazy { icon("Tribün", "M12,12.75c1.63,0 3.07,0.39 4.24,0.9c1.08,0.48 1.76,1.56 1.76,2.73V18H6v-1.61c0,-1.18 0.68,-2.26 1.76,-2.73C8.93,13.14 10.37,12.75 12,12.75zM4,13c1.1,0 2,-0.9 2,-2s-0.9,-2 -2,-2s-2,0.9 -2,2S2.9,13 4,13zM5.13,14.1C4.76,14.04 4.39,14 4,14c-0.99,0 -1.93,0.21 -2.78,0.58C0.48,14.9 0,15.62 0,16.43V18h4.5v-1.61C4.5,15.56 4.73,14.78 5.13,14.1zM20,13c1.1,0 2,-0.9 2,-2s-0.9,-2 -2,-2s-2,0.9 -2,2S18.9,13 20,13zM24,16.43c0,-0.81 -0.48,-1.53 -1.22,-1.85C21.93,14.21 20.99,14 20,14c-0.39,0 -0.76,0.04 -1.13,0.1c0.4,0.68 0.63,1.46 0.63,2.29V18H24V16.43zM12,6c1.66,0 3,1.34 3,3s-1.34,3 -3,3s-3,-1.34 -3,-3S10.34,6 12,6z") }
    /** Sabitlenmiş (Material "push_pin") */
    val Pin: ImageVector by lazy { icon("Sabit", "M16,9V4l1,0c0.55,0 1,-0.45 1,-1v0c0,-0.55 -0.45,-1 -1,-1H7C6.45,2 6,2.45 6,3v0c0,0.55 0.45,1 1,1l1,0v5c0,1.66 -1.34,3 -3,3h0v2h5.97v7l1,1l1,-1v-7H19v-2h0C17.34,12 16,10.66 16,9z") }
    val News: ImageVector by lazy { icon("Yenilikler", "M23,12l-2.44,-2.78l0.34,-3.68l-3.61,-0.82l-1.89,-3.18L12,3L8.6,1.54L6.71,4.72L3.1,5.53l0.34,3.68L1,12l2.44,2.78l-0.34,3.69l3.61,0.82l1.89,3.18L12,21l3.4,1.46l1.89,-3.18l3.61,-0.82l-0.34,-3.68L23,12zM13,17h-2v-2h2v2zM13,13h-2V7h2v6z") }

    val Moon: ImageVector by lazy {
        icon(
            "Ay",
            "M12,3c-4.97,0 -9,4.03 -9,9s4.03,9 9,9s9,-4.03 9,-9c0,-0.46 -0.04,-0.92 -0.1,-1.36c-0.98,1.37 -2.58,2.26 -4.4,2.26" +
                "c-2.98,0 -5.4,-2.42 -5.4,-5.4c0,-1.81 0.89,-3.42 2.26,-4.4C12.92,3.04 12.46,3 12,3L12,3z",
        )
    }

    val Sun: ImageVector by lazy {
        icon(
            "Güneş",
            "M12,7c-2.76,0 -5,2.24 -5,5s2.24,5 5,5s5,-2.24 5,-5S14.76,7 12,7L12,7z" +
                "M2,13l2,0c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1l-2,0c-0.55,0 -1,0.45 -1,1S1.45,13 2,13z" +
                "M20,13l2,0c0.55,0 1,-0.45 1,-1s-0.45,-1 -1,-1l-2,0c-0.55,0 -1,0.45 -1,1S19.45,13 20,13z" +
                "M11,2v2c0,0.55 0.45,1 1,1s1,-0.45 1,-1V2c0,-0.55 -0.45,-1 -1,-1S11,1.45 11,2z" +
                "M11,20v2c0,0.55 0.45,1 1,1s1,-0.45 1,-1v-2c0,-0.55 -0.45,-1 -1,-1C11.45,19 11,19.45 11,20z" +
                "M5.99,4.58c-0.39,-0.39 -1.03,-0.39 -1.41,0c-0.39,0.39 -0.39,1.03 0,1.41l1.06,1.06c0.39,0.39 1.03,0.39 1.41,0s0.39,-1.03 0,-1.41L5.99,4.58z" +
                "M18.36,16.95c-0.39,-0.39 -1.03,-0.39 -1.41,0c-0.39,0.39 -0.39,1.03 0,1.41l1.06,1.06c0.39,0.39 1.03,0.39 1.41,0c0.39,-0.39 0.39,-1.03 0,-1.41L18.36,16.95z" +
                "M19.42,5.99c0.39,-0.39 0.39,-1.03 0,-1.41c-0.39,-0.39 -1.03,-0.39 -1.41,0l-1.06,1.06c-0.39,0.39 -0.39,1.03 0,1.41s1.03,0.39 1.41,0L19.42,5.99z" +
                "M7.05,18.36c0.39,-0.39 0.39,-1.03 0,-1.41c-0.39,-0.39 -1.03,-0.39 -1.41,0l-1.06,1.06c-0.39,0.39 -0.39,1.03 0,1.41s1.03,0.39 1.41,0L7.05,18.36z",
        )
    }
}

/**
 * Uygulamanın tek yazı tipi: Plus Jakarta Sans (SIL Open Font License 1.1, third_party/PlusJakartaSans-OFL.txt).
 * Değişken yazı tipi (200..800 kalınlık): her kalınlık aynı dosyadan. Telefonun sistem yazı tipi (ör. Samsung) ne
 * olursa olsun bütün yazılar aynı görünür; kalın başlıklar başka yazı tipine düşmez.
 */
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
val AppFont: androidx.compose.ui.text.font.FontFamily = androidx.compose.ui.text.font.FontFamily(
    listOf(300, 400, 500, 600, 700, 800).map { w ->
        androidx.compose.ui.text.font.Font(
            com.mactahmin.app.R.font.jakarta,
            androidx.compose.ui.text.font.FontWeight(w),
            variationSettings = androidx.compose.ui.text.font.FontVariation.Settings(androidx.compose.ui.text.font.FontVariation.weight(w)),
        )
    },
)

private val AppTypography: androidx.compose.material3.Typography = androidx.compose.material3.Typography().run {
    fun androidx.compose.ui.text.TextStyle.f() = copy(fontFamily = AppFont)
    copy(
        displayLarge = displayLarge.f(), displayMedium = displayMedium.f(), displaySmall = displaySmall.f(),
        headlineLarge = headlineLarge.f(), headlineMedium = headlineMedium.f(), headlineSmall = headlineSmall.f(),
        titleLarge = titleLarge.f(), titleMedium = titleMedium.f(), titleSmall = titleSmall.f(),
        bodyLarge = bodyLarge.f(), bodyMedium = bodyMedium.f(), bodySmall = bodySmall.f(),
        labelLarge = labelLarge.f(), labelMedium = labelMedium.f(), labelSmall = labelSmall.f(),
    )
}
