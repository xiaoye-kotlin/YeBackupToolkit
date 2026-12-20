package com.xiaoye.backuptoolkit.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.xiaoye.yeui.YeTheme
import com.xiaoye.yeui.yeDarkColors
import com.xiaoye.yeui.yeLightColors

/** 极简底：纯色为主，只在顶部保留极淡的品牌光晕，避免花哨。 */
@Composable
fun AmbientBackground() {
    val cs = YeTheme.colors
    Box(Modifier.fillMaxSize().background(cs.background)) {
        Canvas(Modifier.fillMaxSize()) {
            val c = Offset(size.width * 0.12f, -size.height * 0.06f)
            drawCircle(
                Brush.radialGradient(listOf(cs.primary.copy(alpha = 0.07f), Color.Transparent), c, size.maxDimension * 0.8f),
                size.maxDimension * 0.8f, c,
            )
        }
    }
}

@Composable
fun YeBackupTheme(dark: Boolean, content: @Composable () -> Unit) {
    val light = yeLightColors(
        primary = Color(0xFF2F6BFF),
        accent = Color(0xFF12A150),
        accentDeep = Color(0xFF0B7A3B),
        background = Color(0xFFF7F8FA),
        surface = Color(0xFFF7F8FA),
        surfaceContainer = Color.White,
    )
    val darkColors = yeDarkColors(primary = Color(0xFF6EA8FF), accent = Color(0xFF35D08A)).copy(
        background = Color(0xFF0F1218),
        surface = Color(0xFF0F1218),
        surfaceContainer = Color(0xFF191D26),
    )
    YeTheme(colors = if (dark) darkColors else light, content = content)
}
