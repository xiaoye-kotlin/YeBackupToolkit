package com.xiaoye.yeui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 薄膜干涉式光谱笔刷：模拟玻璃前后表面两次反射的光程差，
 * 在棱边呈现「一带颜色」而非「一根彩线」。
 */
fun yeSpectralBrush(alpha: Float = 1f): Brush = Brush.linearGradient(
    0.00f to Color(0xFFFF0040).copy(alpha = alpha),
    0.18f to Color(0xFFFFA500).copy(alpha = alpha),
    0.36f to Color(0xFFFFFF00).copy(alpha = alpha),
    0.54f to Color(0xFF00FF66).copy(alpha = alpha),
    0.72f to Color(0xFF00BFFF).copy(alpha = alpha),
    0.90f to Color(0xFF8A2BE2).copy(alpha = alpha),
    1.00f to Color(0xFFFF0040).copy(alpha = alpha),
)

/** 双峰镜面高光参数：顶部主光 + 底部次光的水光反射。 */
data class YeHighlight(
    val width: Dp = 1.dp,
    val alpha: Float = 0.75f,
    val innerBlurRadius: Dp = 2.dp,
    val primaryIntensity: Float = 1f,
    val secondaryIntensity: Float = 0.35f,
    val primaryPosition: Offset = Offset(0.5f, -0.3f),
    val secondaryPosition: Offset = Offset(0.5f, 0.8f),
)

fun yeDefaultHighlight(isDark: Boolean): YeHighlight = YeHighlight(
    alpha = if (isDark) 0.9f else 0.75f,
    primaryIntensity = if (isDark) 0.7f else 1f,
)

/**
 * 玻璃棱边绘制：外圈极淡暗轮廓 + 内圈白高光，可选叠加两级薄膜干涉光谱。
 * 液态玻璃的可见性主要来自棱边高光，而不是内部填充；因此常态也保留一圈对称棱边。
 *
 * @param rimStrength 棱边明暗强度（0–1）
 * @param rainbowFade 光谱渐隐系数（0–1），仅在放大 / 拖拽 / 选中态开启
 */
@Composable
fun YeGlassRim(
    modifier: Modifier = Modifier,
    cornerRatio: Float = 0.5f,
    rimStrength: Float = 1f,
    rainbowFade: Float = 0f,
    active: Boolean = false,
    isDark: Boolean = false,
) {
    Canvas(modifier.fillMaxSize()) {
        drawYeGlassRim(
            w = size.width,
            h = size.height,
            cornerRatio = cornerRatio,
            rimStrength = rimStrength,
            rainbowFade = rainbowFade,
            active = active,
            isDark = isDark,
        )
    }
}

/** 供自定义 Canvas 直接复用的棱边绘制函数。 */
fun DrawScope.drawYeGlassRim(
    w: Float,
    h: Float,
    cornerRatio: Float = 0.5f,
    rimStrength: Float = 1f,
    rainbowFade: Float = 0f,
    active: Boolean = false,
    isDark: Boolean = false,
) {
    val r = h * cornerRatio
    // 外圈：极淡暗轮廓，在浅色背景上给玻璃一个可读边界
    val edge = h * 0.012f
    drawRoundRect(
        color = Color.Black.copy(alpha = (if (isDark) 0.18f else if (active) 0.05f else 0.10f) * rimStrength),
        topLeft = Offset(edge / 2f, edge / 2f),
        size = Size(w - edge, h - edge),
        cornerRadius = CornerRadius((r - edge / 2f).coerceAtLeast(0f)),
        style = Stroke(width = edge),
    )
    // 内圈：对称白高光棱边
    val rimW = h * 0.045f
    drawRoundRect(
        color = Color.White.copy(alpha = (if (isDark) 0.45f else 0.60f) * rimStrength),
        topLeft = Offset(rimW, rimW),
        size = Size((w - rimW * 2f).coerceAtLeast(0f), (h - rimW * 2f).coerceAtLeast(0f)),
        cornerRadius = CornerRadius((r - rimW).coerceAtLeast(0f)),
        style = Stroke(width = rimW),
        blendMode = if (active && !isDark) BlendMode.Screen else BlendMode.SrcOver,
    )
    // 薄膜干涉：主带紧贴白高光内侧、次带稍靠内且更柔，两级错开才像一层干涉膜
    if (rainbowFade > 0.01f) {
        val mainInset = h * 0.058f
        val mainW = h * 0.026f
        drawRoundRect(
            brush = yeSpectralBrush(alpha = 0.55f * rainbowFade),
            topLeft = Offset(mainInset, mainInset),
            size = Size((w - mainInset * 2f).coerceAtLeast(0f), (h - mainInset * 2f).coerceAtLeast(0f)),
            cornerRadius = CornerRadius((r - mainInset).coerceAtLeast(0f)),
            style = Stroke(width = mainW),
        )
        val softInset = h * 0.095f
        val softW = h * 0.030f
        drawRoundRect(
            brush = yeSpectralBrush(alpha = 0.26f * rainbowFade),
            topLeft = Offset(softInset, softInset),
            size = Size((w - softInset * 2f).coerceAtLeast(0f), (h - softInset * 2f).coerceAtLeast(0f)),
            cornerRadius = CornerRadius((r - softInset).coerceAtLeast(0f)),
            style = Stroke(width = softW),
        )
    }
}
