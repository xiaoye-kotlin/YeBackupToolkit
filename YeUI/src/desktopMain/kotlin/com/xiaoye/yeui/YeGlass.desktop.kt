package com.xiaoye.yeui

import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.RenderEffect

/** 桌面玻璃后端：使用真实背景模糊，配合 Gradle 绘制的棱边与光谱。 */
actual fun yeGlassRenderEffect(
    blurRadiusPx: Float,
    magnify: Float,
    refractionHeightPx: Float,
    refractionAmountPx: Float,
    depthEffect: Float,
    cornerRadiiPx: FloatArray,
    widthPx: Float,
    heightPx: Float,
): RenderEffect? {
    if (blurRadiusPx < 0.5f) return null
    val blur = BlurEffect(blurRadiusPx, blurRadiusPx)
    return if (blur.isSupported()) blur else null
}
