package com.hubra.app.ui

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

/** 桌面组件使用的主题文本色、强调色、底色与卡片容器色。 */
data class WidgetColors(val foreground: Color, val secondary: Color, val accent: Color, val background: Color, val container: Color, val rule: Color, val dateAccent: Color)

/**
 * 素日配色方案。每套都显式给出 surfaceContainer* 与 surfaceTint：
 * 不给时 Material 3 会回退到默认紫色（导航栏、菜单、输入区都会偏紫）。
 */
object SuriPalettes {
    /** 第一个为默认。 */
    val ids = listOf("ink", "cinnabar", "celadon")
    val labels = listOf("ink" to "水墨", "cinnabar" to "朱砂", "celadon" to "青瓷")

    fun scheme(id: String, dark: Boolean): ColorScheme = when (id) {
        "cinnabar" -> if (dark) cinnabarDark else cinnabarLight
        "celadon" -> if (dark) celadonDark else celadonLight
        else -> if (dark) inkDark else inkLight
    }

    fun widget(id: String, dark: Boolean): WidgetColors = scheme(id, dark).let { WidgetColors(it.onSurface, it.onSurfaceVariant, it.primary, it.surface, it.surfaceContainer, it.outlineVariant, it.tertiary) }

    // 水墨：宣纸底、浓墨主色，近乎无彩；朱红只留给印章（tertiary）与错误。
    private val inkLight = lightColorScheme(
        primary = Color(0xFF1E1E1E), onPrimary = Color(0xFFF7F4EE), primaryContainer = Color(0xFFE3E2DE), onPrimaryContainer = Color(0xFF1A1A1A),
        secondary = Color(0xFF55524E), onSecondary = Color(0xFFF7F4EE), secondaryContainer = Color(0xFFE6E5E1), onSecondaryContainer = Color(0xFF1E1C1A),
        tertiary = Color(0xFFA8322A), onTertiary = Color.White, tertiaryContainer = Color(0xFFF3DCD6), onTertiaryContainer = Color(0xFF3A0905),
        error = Color(0xFF9E1F3A), onError = Color.White,
        background = Color(0xFFF3F2EF), onBackground = Color(0xFF1A1A1A), surface = Color(0xFFFAF9F7), onSurface = Color(0xFF1A1A1A),
        surfaceVariant = Color(0xFFE9E8E4), onSurfaceVariant = Color(0xFF5E5B57), outline = Color(0xFF8E8A85), outlineVariant = Color(0xFFD9D8D4),
        surfaceTint = Color(0xFFFAF9F7), surfaceDim = Color(0xFFE2E1DD), surfaceBright = Color(0xFFFAF9F7),
        surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF6F5F2), surfaceContainer = Color(0xFFEFEEEA),
        surfaceContainerHigh = Color(0xFFE9E8E4), surfaceContainerHighest = Color(0xFFE3E2DE)
    )
    private val inkDark = darkColorScheme(
        primary = Color(0xFFECE9E3), onPrimary = Color(0xFF161616), primaryContainer = Color(0xFF3A3938), onPrimaryContainer = Color(0xFFECE9E3),
        secondary = Color(0xFFC4C0BA), onSecondary = Color(0xFF242322), secondaryContainer = Color(0xFF2F2E2D), onSecondaryContainer = Color(0xFFE6E2DC),
        tertiary = Color(0xFFE08A7C), onTertiary = Color(0xFF4A0C05), tertiaryContainer = Color(0xFF6B231A), onTertiaryContainer = Color(0xFFFFDAD3),
        error = Color(0xFFFFB0BE), onError = Color(0xFF5F0020),
        background = Color(0xFF111111), onBackground = Color(0xFFE8E5DF), surface = Color(0xFF181818), onSurface = Color(0xFFE8E5DF),
        surfaceVariant = Color(0xFF2E2D2C), onSurfaceVariant = Color(0xFFB8B4AE), outline = Color(0xFF85817C), outlineVariant = Color(0xFF3A3938),
        surfaceTint = Color(0xFF181818), surfaceDim = Color(0xFF111111), surfaceBright = Color(0xFF363534),
        surfaceContainerLowest = Color(0xFF0B0B0B), surfaceContainerLow = Color(0xFF181818), surfaceContainer = Color(0xFF1D1D1C),
        surfaceContainerHigh = Color(0xFF262625), surfaceContainerHighest = Color(0xFF302F2E)
    )
    // 朱砂：0.4.3 的暖纸 + 朱红。
    private val cinnabarLight = lightColorScheme(
        primary = Color(0xFFB83A27), onPrimary = Color.White, primaryContainer = Color(0xFFFBDDD4), onPrimaryContainer = Color(0xFF3F0A02),
        secondary = Color(0xFF77574E), onSecondary = Color.White, secondaryContainer = Color(0xFFF1E3D9), onSecondaryContainer = Color(0xFF2C1610),
        tertiary = Color(0xFF3D6B5E), tertiaryContainer = Color(0xFFC6EADB), error = Color(0xFFA3123E), onError = Color.White,
        background = Color(0xFFF7F2EA), onBackground = Color(0xFF231A15), surface = Color(0xFFFFFBF6), onSurface = Color(0xFF231A15),
        surfaceVariant = Color(0xFFEFE6DC), onSurfaceVariant = Color(0xFF6B5D54), outline = Color(0xFF9A8B80), outlineVariant = Color(0xFFE2D6CB),
        surfaceTint = Color(0xFFFFFBF6), surfaceDim = Color(0xFFE6DDD3), surfaceBright = Color(0xFFFFFBF6),
        surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFFBF6EF), surfaceContainer = Color(0xFFF5EEE5),
        surfaceContainerHigh = Color(0xFFEFE7DD), surfaceContainerHighest = Color(0xFFE9E1D7)
    )
    private val cinnabarDark = darkColorScheme(
        primary = Color(0xFFFFB4A5), onPrimary = Color(0xFF5F1508), primaryContainer = Color(0xFF7E2B1C), onPrimaryContainer = Color(0xFFFFDAD3),
        secondary = Color(0xFFE2BFB6), onSecondary = Color(0xFF422B25), secondaryContainer = Color(0xFF5B413A), onSecondaryContainer = Color(0xFFFFDAD3),
        tertiary = Color(0xFF9FD0BF), tertiaryContainer = Color(0xFF1F4E41), error = Color(0xFFFFB2C0), onError = Color(0xFF660025),
        background = Color(0xFF17130F), onBackground = Color(0xFFEDE0D6), surface = Color(0xFF201B17), onSurface = Color(0xFFEDE0D6),
        surfaceVariant = Color(0xFF3A322C), onSurfaceVariant = Color(0xFFD4C3B8), outline = Color(0xFF9C8E84), outlineVariant = Color(0xFF51453E),
        surfaceTint = Color(0xFF201B17), surfaceDim = Color(0xFF17130F), surfaceBright = Color(0xFF3F3833),
        surfaceContainerLowest = Color(0xFF120E0B), surfaceContainerLow = Color(0xFF201B17), surfaceContainer = Color(0xFF241F1B),
        surfaceContainerHigh = Color(0xFF2F2925), surfaceContainerHighest = Color(0xFF3A3430)
    )
    // 青瓷：淡青灰底、青瓷绿主色。
    private val celadonLight = lightColorScheme(
        primary = Color(0xFF3F6B62), onPrimary = Color.White, primaryContainer = Color(0xFFD3E6DF), onPrimaryContainer = Color(0xFF0E2420),
        secondary = Color(0xFF56635F), onSecondary = Color.White, secondaryContainer = Color(0xFFDCE5E1), onSecondaryContainer = Color(0xFF141E1B),
        tertiary = Color(0xFFA8322A), onTertiary = Color.White, tertiaryContainer = Color(0xFFF3DCD6), error = Color(0xFF9E1F3A), onError = Color.White,
        background = Color(0xFFEEF2EF), onBackground = Color(0xFF18201E), surface = Color(0xFFF7FAF8), onSurface = Color(0xFF18201E),
        surfaceVariant = Color(0xFFDFE6E2), onSurfaceVariant = Color(0xFF55615D), outline = Color(0xFF85918C), outlineVariant = Color(0xFFCCD6D1),
        surfaceTint = Color(0xFFF7FAF8), surfaceDim = Color(0xFFD9E0DC), surfaceBright = Color(0xFFF7FAF8),
        surfaceContainerLowest = Color(0xFFFFFFFF), surfaceContainerLow = Color(0xFFF2F6F4), surfaceContainer = Color(0xFFEAF0ED),
        surfaceContainerHigh = Color(0xFFE4EAE7), surfaceContainerHighest = Color(0xFFDEE5E1)
    )
    private val celadonDark = darkColorScheme(
        primary = Color(0xFFB5E0D4), onPrimary = Color(0xFF0D3029), primaryContainer = Color(0xFF1E3A33), onPrimaryContainer = Color(0xFFC6EADF),
        secondary = Color(0xFFBCC9C4), onSecondary = Color(0xFF26322E), secondaryContainer = Color(0xFF2E3A36), onSecondaryContainer = Color(0xFFD8E5E0),
        tertiary = Color(0xFFE08A7C), tertiaryContainer = Color(0xFF6B231A), error = Color(0xFFFFB0BE), onError = Color(0xFF5F0020),
        background = Color(0xFF0F1513), onBackground = Color(0xFFDDE4E1), surface = Color(0xFF151C1A), onSurface = Color(0xFFDDE4E1),
        surfaceVariant = Color(0xFF2A3431), onSurfaceVariant = Color(0xFFB2BEB9), outline = Color(0xFF7D8984), outlineVariant = Color(0xFF34403C),
        surfaceTint = Color(0xFF151C1A), surfaceDim = Color(0xFF0F1513), surfaceBright = Color(0xFF333C39),
        surfaceContainerLowest = Color(0xFF0A0F0E), surfaceContainerLow = Color(0xFF151C1A), surfaceContainer = Color(0xFF1A2220),
        surfaceContainerHigh = Color(0xFF232C29), surfaceContainerHighest = Color(0xFF2D3633)
    )
}

/** 标题用衬线（系统宋体类字形），正文保持无衬线以保证可读。 */
private val suriTypography = Typography().let { t ->
    fun androidx.compose.ui.text.TextStyle.serif() = copy(fontFamily = FontFamily.Serif)
    t.copy(
        displayLarge = t.displayLarge.serif(), displayMedium = t.displayMedium.serif(), displaySmall = t.displaySmall.serif(),
        headlineLarge = t.headlineLarge.serif(), headlineMedium = t.headlineMedium.serif(), headlineSmall = t.headlineSmall.serif(),
        titleLarge = t.titleLarge.serif(), titleMedium = t.titleMedium.serif(),
    )
}

@Composable fun SuriTheme(mode: String, palette: String, content: @Composable () -> Unit) {
    val dark = mode == "dark" || (mode == "system" && isSystemInDarkTheme())
    val scheme = SuriPalettes.scheme(palette, dark)
    val view = LocalView.current
    if (!view.isInEditMode) SideEffect {
        val window = (view.context as? Activity)?.window ?: return@SideEffect
        window.statusBarColor = scheme.background.toArgb()
        window.navigationBarColor = scheme.background.toArgb()
        WindowCompat.getInsetsController(window, view).apply { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
    }
    MaterialTheme(colorScheme = scheme, typography = suriTypography,
        shapes = Shapes(extraSmall = RoundedCornerShape(3.dp), small = RoundedCornerShape(4.dp), medium = RoundedCornerShape(10.dp), large = RoundedCornerShape(14.dp), extraLarge = RoundedCornerShape(20.dp)),
        content = content)
}
