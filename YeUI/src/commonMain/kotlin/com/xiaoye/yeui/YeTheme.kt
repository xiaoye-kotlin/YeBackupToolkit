package com.xiaoye.yeui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * YeUI 色板。整套视觉语言以「浅灰底 + 白卡 + 品牌蓝主色 + 荧光绿点缀」为基调，
 * 液态玻璃与弹性交互共用同一组语义色，保证同屏色调一致。
 */
data class YeColors(
    val primary: Color,
    val onPrimary: Color,
    val primaryVariant: Color,
    val primaryContainer: Color,
    val onPrimaryContainer: Color,
    val background: Color,
    val surface: Color,
    val surfaceContainer: Color,
    val onSurface: Color,
    val onSurfaceSecondary: Color,
    val onSurfaceVariantSummary: Color,
    val outline: Color,
    val dividerLine: Color,
    val error: Color,
    val onError: Color,
    val errorContainer: Color,
    val onErrorContainer: Color,
    val accent: Color,
    val accentDeep: Color,
    val warning: Color,
    val isDark: Boolean = false,
)

/** 浅色默认色板。 */
fun yeLightColors(
    primary: Color = Color(0xFF1450C8),
    accent: Color = Color(0xFF19E68C),
    accentDeep: Color = Color(0xFF0B8A54),
    background: Color = Color(0xFFF4F6F9),
    surface: Color = Color(0xFFF4F6F9),
    surfaceContainer: Color = Color.White,
): YeColors = YeColors(
    primary = primary,
    onPrimary = Color.White,
    primaryVariant = primary,
    primaryContainer = primary.copy(alpha = 0.12f),
    onPrimaryContainer = primary,
    background = background,
    surface = surface,
    surfaceContainer = surfaceContainer,
    onSurface = Color(0xFF1A2233),
    onSurfaceSecondary = Color(0xFF64748B),
    onSurfaceVariantSummary = Color(0xFF8A97A8),
    outline = Color(0xFFD6DDE8),
    dividerLine = Color(0xFFE8ECF2),
    error = Color(0xFFD92D20),
    onError = Color.White,
    errorContainer = Color(0xFFD92D20).copy(alpha = 0.10f),
    onErrorContainer = Color(0xFFB42318),
    accent = accent,
    accentDeep = accentDeep,
    warning = Color(0xFFB54708),
    isDark = false,
)

/** 深色色板。 */
fun yeDarkColors(
    primary: Color = Color(0xFF5B95FF),
    accent: Color = Color(0xFF19E68C),
): YeColors = YeColors(
    primary = primary,
    onPrimary = Color.White,
    primaryVariant = primary,
    primaryContainer = primary.copy(alpha = 0.20f),
    onPrimaryContainer = Color(0xFFC8DDFF),
    background = Color(0xFF0E1524),
    surface = Color(0xFF0E1524),
    surfaceContainer = Color(0xFF182235),
    onSurface = Color(0xFFEAF0FA),
    onSurfaceSecondary = Color(0xFF9BAAC2),
    onSurfaceVariantSummary = Color(0xFF7789A4),
    outline = Color(0xFF33435E),
    dividerLine = Color(0xFF25334B),
    error = Color(0xFFF97066),
    onError = Color(0xFF2A0B08),
    errorContainer = Color(0xFFF97066).copy(alpha = 0.15f),
    onErrorContainer = Color(0xFFFDA29B),
    accent = accent,
    accentDeep = Color(0xFF19E68C),
    warning = Color(0xFFFDB022),
    isDark = true,
)

/** 圆角与间距规范。 */
data class YeShapes(
    val card: androidx.compose.foundation.shape.RoundedCornerShape =
        androidx.compose.foundation.shape.RoundedCornerShape(16.dp),
    val sheet: androidx.compose.foundation.shape.RoundedCornerShape =
        androidx.compose.foundation.shape.RoundedCornerShape(22.dp),
    val button: androidx.compose.foundation.shape.RoundedCornerShape =
        androidx.compose.foundation.shape.RoundedCornerShape(12.dp),
    val pill: androidx.compose.foundation.shape.RoundedCornerShape =
        androidx.compose.foundation.shape.RoundedCornerShape(50),
)

/** 字号规范。 */
data class YeTypography(
    val title: TextStyle = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
    val subtitle: TextStyle = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    val body: TextStyle = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal),
    val caption: TextStyle = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
)

val LocalYeColors = staticCompositionLocalOf { yeLightColors() }
val LocalYeShapes = staticCompositionLocalOf { YeShapes() }
val LocalYeTypography = staticCompositionLocalOf { YeTypography() }

/** YeUI 主题入口。 */
object YeTheme {
    val colors: YeColors
        @Composable get() = LocalYeColors.current
    val shapes: YeShapes
        @Composable get() = LocalYeShapes.current
    val typography: YeTypography
        @Composable get() = LocalYeTypography.current
}

/** 为子树提供 YeUI 语义色、圆角与字号。 */
@Composable
fun YeTheme(
    colors: YeColors = yeLightColors(),
    shapes: YeShapes = YeShapes(),
    typography: YeTypography = YeTypography(),
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(
        LocalYeColors provides colors,
        LocalYeShapes provides shapes,
        LocalYeTypography provides typography,
        content = content,
    )
}

/** 近似亮度判定，供玻璃明暗色调自动切换。 */
internal fun Color.isYeLight(): Boolean =
    0.2126f * red + 0.7152f * green + 0.0722f * blue > 0.5f
