package com.mactahmin.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF13804A),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB7F0CB),
    onPrimaryContainer = Color(0xFF00210E),
    secondary = Color(0xFF4F6354),
    secondaryContainer = Color(0xFFD2E8D5),
    onSecondaryContainer = Color(0xFF0C1F13),
    tertiary = Color(0xFF2F6378),
    tertiaryContainer = Color(0xFFC3E8FF),
    onTertiaryContainer = Color(0xFF001E2B),
    background = Color(0xFFF5FBF3),
    surface = Color(0xFFF5FBF3),
    surfaceVariant = Color(0xFFDDE5DB),
    surfaceContainer = Color(0xFFEAF0E8),
    surfaceContainerHigh = Color(0xFFE4EAE2),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7DDB9F),
    onPrimary = Color(0xFF00391C),
    primaryContainer = Color(0xFF00522B),
    onPrimaryContainer = Color(0xFFB7F0CB),
    secondary = Color(0xFFB6CCB9),
    secondaryContainer = Color(0xFF384B3D),
    onSecondaryContainer = Color(0xFFD2E8D5),
    tertiary = Color(0xFF9BCDE4),
    tertiaryContainer = Color(0xFF0F4B5F),
    onTertiaryContainer = Color(0xFFC3E8FF),
    background = Color(0xFF0F1511),
    surface = Color(0xFF0F1511),
    surfaceVariant = Color(0xFF414941),
    surfaceContainer = Color(0xFF1B211D),
    surfaceContainerHigh = Color(0xFF262B27),
)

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
        content = content,
    )
}
