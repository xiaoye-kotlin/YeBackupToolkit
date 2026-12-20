package com.xiaoye.yeui

import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect

/** Android 玻璃后端：API 33+ 启用自研 AGSL 折射 + 放大镜，再串联真实模糊。 */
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
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
    val r = blurRadiusPx.coerceAtLeast(0.1f)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        (magnify > 1.001f || refractionAmountPx > 0.5f)
    ) {
        return lensWithBlur(
            r, magnify, refractionHeightPx, refractionAmountPx,
            depthEffect, cornerRadiiPx, widthPx, heightPx,
        )
    }
    return android.graphics.RenderEffect
        .createBlurEffect(r, r, Shader.TileMode.CLAMP)
        .asComposeRenderEffect()
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun lensWithBlur(
    blurPx: Float,
    magnify: Float,
    refractionHeightPx: Float,
    refractionAmountPx: Float,
    depthEffect: Float,
    cornerRadiiPx: FloatArray,
    widthPx: Float,
    heightPx: Float,
): RenderEffect {
    val shader = RuntimeShader(YeGlassShaders.LIQUID_LENS)
    shader.setFloatUniform("size", widthPx, heightPx)
    shader.setFloatUniform("cornerRadii", cornerRadiiPx)
    shader.setFloatUniform("refractionHeight", refractionHeightPx)
    shader.setFloatUniform("refractionAmount", -refractionAmountPx)
    shader.setFloatUniform("depthEffect", depthEffect.coerceIn(0f, 1f))
    shader.setFloatUniform("magnify", magnify)
    val lens = android.graphics.RenderEffect.createRuntimeShaderEffect(shader, "content")
    return android.graphics.RenderEffect
        .createBlurEffect(blurPx, blurPx, lens, Shader.TileMode.CLAMP)
        .asComposeRenderEffect()
}
