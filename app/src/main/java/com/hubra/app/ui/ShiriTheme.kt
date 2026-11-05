package com.hubra.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import android.app.Activity

/** 拾日配色：暖纸色底 + 朱红主色（与印章图标一致），墨绿作辅助色；深色模式为暖墨底。 */
@Composable fun ShiriTheme(mode: String, content: @Composable () -> Unit) {
    val dark = mode == "dark" || (mode == "system" && isSystemInDarkTheme())
    val palette = if (dark) darkColorScheme(
        primary=Color(0xFFFFB4A5), onPrimary=Color(0xFF5F1508), primaryContainer=Color(0xFF7E2B1C), onPrimaryContainer=Color(0xFFFFDAD3),
        secondary=Color(0xFFE2BFB6), onSecondary=Color(0xFF422B25), secondaryContainer=Color(0xFF5B413A), onSecondaryContainer=Color(0xFFFFDAD3),
        tertiary=Color(0xFF9FD0BF), tertiaryContainer=Color(0xFF1F4E41), error=Color(0xFFFFB2C0), onError=Color(0xFF660025),
        background=Color(0xFF17130F), onBackground=Color(0xFFEDE0D6), surface=Color(0xFF201B17), onSurface=Color(0xFFEDE0D6),
        surfaceVariant=Color(0xFF3A322C), onSurfaceVariant=Color(0xFFD4C3B8), outline=Color(0xFF9C8E84), outlineVariant=Color(0xFF51453E),
        // 不显式给出时 Material3 会回退到默认紫色（导航栏、菜单、对话框都用这些层级）。
        surfaceTint=Color(0xFF201B17), surfaceDim=Color(0xFF17130F), surfaceBright=Color(0xFF3F3833),
        surfaceContainerLowest=Color(0xFF120E0B), surfaceContainerLow=Color(0xFF201B17), surfaceContainer=Color(0xFF241F1B),
        surfaceContainerHigh=Color(0xFF2F2925), surfaceContainerHighest=Color(0xFF3A3430)
    ) else lightColorScheme(
        primary=Color(0xFFB83A27), onPrimary=Color.White, primaryContainer=Color(0xFFFBDDD4), onPrimaryContainer=Color(0xFF3F0A02),
        secondary=Color(0xFF77574E), onSecondary=Color.White, secondaryContainer=Color(0xFFF1E3D9), onSecondaryContainer=Color(0xFF2C1610),
        tertiary=Color(0xFF3D6B5E), tertiaryContainer=Color(0xFFC6EADB), error=Color(0xFFA3123E), onError=Color.White,
        background=Color(0xFFF7F2EA), onBackground=Color(0xFF231A15), surface=Color(0xFFFFFBF6), onSurface=Color(0xFF231A15),
        surfaceVariant=Color(0xFFEFE6DC), onSurfaceVariant=Color(0xFF6B5D54), outline=Color(0xFF9A8B80), outlineVariant=Color(0xFFE2D6CB),
        surfaceTint=Color(0xFFFFFBF6), surfaceDim=Color(0xFFE6DDD3), surfaceBright=Color(0xFFFFFBF6),
        surfaceContainerLowest=Color(0xFFFFFFFF), surfaceContainerLow=Color(0xFFFBF6EF), surfaceContainer=Color(0xFFF5EEE5),
        surfaceContainerHigh=Color(0xFFEFE7DD), surfaceContainerHighest=Color(0xFFE9E1D7)
    )
    val view=LocalView.current
    if(!view.isInEditMode)SideEffect {
        val window=(view.context as? Activity)?.window?:return@SideEffect
        window.statusBarColor=palette.background.toArgb()
        window.navigationBarColor=palette.surface.toArgb()
        WindowCompat.getInsetsController(window,view).apply { isAppearanceLightStatusBars=!dark;isAppearanceLightNavigationBars=!dark }
    }
    MaterialTheme(colorScheme=palette, shapes=Shapes(small=RoundedCornerShape(10.dp),medium=RoundedCornerShape(18.dp),large=RoundedCornerShape(24.dp)),content=content)
}
