package com.yuval.medtracker.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf

/**
 * Status colours follow the spec: grey for "no set rules would be violated", amber for
 * "would violate a set rule". No green "go" or red "danger" for medication data. Red is used
 * only for form and app errors (the Material error colour), never for doses or rules.
 */
@Immutable
data class StatusColors(
    val clear: Color,
    val clearContainer: Color,
    val amber: Color,
    val amberContainer: Color,
    val onAmberContainer: Color,
)

internal val LightStatus = StatusColors(
    clear = Color(0xFF5F6368),
    clearContainer = Color(0xFFEEEFF1),
    amber = Color(0xFF9A5B00),
    amberContainer = Color(0xFFFFEFD2),
    onAmberContainer = Color(0xFF4A2C00),
)

internal val DarkStatus = StatusColors(
    clear = Color(0xFFB0B4BA),
    clearContainer = Color(0xFF2E3134),
    amber = Color(0xFFFFB951),
    amberContainer = Color(0xFF4A3000),
    onAmberContainer = Color(0xFFFFDDB0),
)

val LocalStatusColors = staticCompositionLocalOf { LightStatus }

internal val LightColors = lightColorScheme(
    primary = Color(0xFF3949AB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDDE1FF),
    onPrimaryContainer = Color(0xFF001257),
    secondary = Color(0xFF5B5D72),
    secondaryContainer = Color(0xFFE0E0F9),
    onSecondaryContainer = Color(0xFF181A2C),
    tertiary = Color(0xFF00658E),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

internal val DarkColors = darkColorScheme(
    primary = Color(0xFFB9C3FF),
    onPrimary = Color(0xFF08218A),
    primaryContainer = Color(0xFF2536A0),
    onPrimaryContainer = Color(0xFFDDE1FF),
    secondary = Color(0xFFC4C5DD),
    secondaryContainer = Color(0xFF434659),
    onSecondaryContainer = Color(0xFFE0E0F9),
    tertiary = Color(0xFF85CFFF),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
)

/**
 * Recipient colours: identity only (avatar circles), never used for status. Order is kept stable
 * because recipients store an index into this list.
 */
val RecipientColors = listOf(
    Color(0xFF3949AB), // indigo
    Color(0xFF00838F), // teal
    Color(0xFF6A1B9A), // purple
    Color(0xFF5D4037), // brown
    Color(0xFF455A64), // slate
    Color(0xFFD81B60), // pink
    Color(0xFF1E88E5), // blue
    Color(0xFFF4511E), // coral
    Color(0xFF2E7D32), // forest green
    Color(0xFFC0CA33), // lime
    Color(0xFFFFB300), // sunflower
    Color(0xFF8D6E63), // taupe
    Color(0xFF00ACC1), // cyan
    Color(0xFF7CB342), // leaf
    Color(0xFFAB47BC), // orchid
    Color(0xFF212121), // charcoal
)

/** Light, dark, or the phone's setting. */
enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** The theme choice, saved on this phone only (not with the account). */
object ThemePrefs {
    private const val PREFS = "medtracker_appearance"
    private const val KEY = "theme"
    private var current: MutableState<ThemeMode>? = null

    fun state(context: android.content.Context): MutableState<ThemeMode> = current ?: mutableStateOf(
        runCatching {
            ThemeMode.valueOf(context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).getString(KEY, null) ?: "SYSTEM")
        }.getOrDefault(ThemeMode.SYSTEM),
    ).also { current = it }

    fun set(context: android.content.Context, mode: ThemeMode) {
        context.getSharedPreferences(PREFS, android.content.Context.MODE_PRIVATE).edit().putString(KEY, mode.name).apply()
        state(context).value = mode
    }
}

/** Whether the app is showing its dark colours right now. */
val LocalIsDark = staticCompositionLocalOf { false }

@Composable
fun MedTrackerTheme(content: @Composable () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current.applicationContext
    val mode by ThemePrefs.state(context)
    val dark = when (mode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    // Status and navigation bar icons follow the app's colours, not the phone's.
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.SideEffect {
            (view.context as? android.app.Activity)?.window?.let { w ->
                androidx.core.view.WindowCompat.getInsetsController(w, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(
        LocalStatusColors provides if (dark) DarkStatus else LightStatus,
        LocalIsDark provides dark,
    ) {
        MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, content = content)
    }
}
