package com.mactahmin.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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
    secondaryContainer = Color(0xFF26372D),
    onSecondaryContainer = Color(0xFFD2E8D5),
    tertiary = Color(0xFF9BCDE4),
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

/** Başlıklar daha kalın ve sıkı (sitedeki 800 ağırlıklı başlıklar gibi) */
private val AppType = Typography().run {
    copy(
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.2).sp),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = (-0.2).sp),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.Bold),
        titleSmall = titleSmall.copy(fontWeight = FontWeight.Bold),
        labelLarge = labelLarge.copy(fontWeight = FontWeight.SemiBold),
    )
}

/** Marka degradesi (üst çubuk, vurgulu alanlar): sitedeki yeşil bant */
val BrandGradient: Brush = Brush.verticalGradient(listOf(Color(0xFF13804A), Color(0xFF0B4D2C)))

/** Kartların ince çerçevesi (sitedeki 1 px çizgi) */
@Composable
fun cardBorder(): BorderStroke = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)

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

    fun init(context: android.content.Context) {
        if (prefs != null) return
        val p = context.getSharedPreferences("ayarlar", android.content.Context.MODE_PRIVATE)
        prefs = p
        mode = ThemeMode.entries.firstOrNull { it.name == p.getString("tema", null) } ?: ThemeMode.SYSTEM
    }

    fun set(m: ThemeMode) {
        mode = m
        prefs?.edit()?.putString("tema", m.name)?.apply()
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
        typography = AppType,
        content = content,
    )
}

/** Tema anahtarı simgeleri (Material "Dark mode" / "Light mode" çizimleri; geniş simge paketini eklememek için) */
object ThemeIcons {
    private fun icon(name: String, d: String) = ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f)
        .addPath(PathParser().parsePathString(d).toNodes(), fill = SolidColor(Color.Black))
        .build()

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
