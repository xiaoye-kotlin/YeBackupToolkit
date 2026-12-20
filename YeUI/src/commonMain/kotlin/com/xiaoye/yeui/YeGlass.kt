package com.xiaoye.yeui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

/** 平台相关的玻璃渲染后端：负责模糊、折射与放大镜。 */
expect fun yeGlassRenderEffect(
    blurRadiusPx: Float,
    magnify: Float,
    refractionHeightPx: Float,
    refractionAmountPx: Float,
    depthEffect: Float,
    cornerRadiiPx: FloatArray,
    widthPx: Float,
    heightPx: Float,
): RenderEffect?

/** 一块玻璃卡向宿主登记的采样区域。 */
internal data class YeRegion(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val cornerRadii: FloatArray,
    val blurPx: Float,
    val magnify: Float,
    val refractionHeightPx: Float,
    val refractionAmountPx: Float,
    val depthEffect: Float,
)

/** 玻璃采样层句柄：由 [rememberYeBackdrop] 创建，传给 [YeGlassHost] 与所有 [YeGlassCard]。 */
class YeBackdrop internal constructor() {
    internal val regions = mutableStateMapOf<Int, YeRegion>()
    internal var originX by mutableFloatStateOf(0f)
    internal var originY by mutableFloatStateOf(0f)

    internal fun report(id: Int, region: YeRegion) {
        val old = regions[id]
        if (old == null || old.left != region.left || old.top != region.top ||
            old.width != region.width || old.height != region.height ||
            old.blurPx != region.blurPx || old.magnify != region.magnify ||
            old.refractionAmountPx != region.refractionAmountPx ||
            old.refractionHeightPx != region.refractionHeightPx ||
            old.depthEffect != region.depthEffect
        ) {
            regions[id] = region
        }
    }

    internal fun remove(id: Int) {
        regions.remove(id)
    }
}

/** 创建一块玻璃采样层。 */
@Composable
fun rememberYeBackdrop(): YeBackdrop = remember { YeBackdrop() }

private fun YeRegion.toClipShape(): androidx.compose.ui.graphics.Shape = object : androidx.compose.ui.graphics.Shape {
    override fun createOutline(
        size: androidx.compose.ui.geometry.Size,
        layoutDirection: LayoutDirection,
        density: androidx.compose.ui.unit.Density,
    ): androidx.compose.ui.graphics.Outline {
        val path = Path().apply {
            val r = cornerRadii.getOrElse(0) { 0f }.coerceAtMost(size.minDimension / 2f)
            addRoundRect(
                RoundRect(
                    0f,
                    0f,
                    size.width,
                    size.height,
                    r,
                    r,
                ),
            )
        }
        return androidx.compose.ui.graphics.Outline.Generic(path)
    }
}

private fun cornerRadiiPx(
    shape: RoundedCornerShape,
    size: androidx.compose.ui.geometry.Size,
    density: androidx.compose.ui.unit.Density,
): FloatArray {
    val maxR = size.minDimension / 2f
    return floatArrayOf(
        shape.topStart.toPx(size, density).coerceAtMost(maxR),
        shape.topEnd.toPx(size, density).coerceAtMost(maxR),
        shape.bottomEnd.toPx(size, density).coerceAtMost(maxR),
        shape.bottomStart.toPx(size, density).coerceAtMost(maxR),
    )
}

/**
 * 液态玻璃宿主：把 [background] 清晰绘制一层，再为每个已登记的玻璃区域分别绘制一份
 * 「折射 + 放大 + 模糊」后的背景副本并裁切到该区域；玻璃卡本身叠在上方只负责 tint 与棱边。
 *
 * 结构约束：玻璃采样层必须与玻璃卡是兄弟关系，且玻璃卡不得被 alpha / scale 包裹，
 * 以保证渲染坐标系一致。
 */
@Composable
fun YeGlassHost(
    backdrop: YeBackdrop,
    modifier: Modifier = Modifier,
    background: @Composable () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                val p = coords.positionInRoot()
                backdrop.originX = p.x
                backdrop.originY = p.y
            },
    ) {
        // 清晰底层
        Box(Modifier.fillMaxSize()) { background() }

        // 每个玻璃区域一份光学处理后的背景副本
        for ((_, region) in backdrop.regions) {
            val effect = yeGlassRenderEffect(
                blurRadiusPx = region.blurPx,
                magnify = region.magnify,
                refractionHeightPx = region.refractionHeightPx,
                refractionAmountPx = region.refractionAmountPx,
                depthEffect = region.depthEffect,
                cornerRadiiPx = region.cornerRadii,
                widthPx = region.width,
                heightPx = region.height,
            )
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(region.toClipShape())
                    .graphicsLayerCompat(effect),
            ) { background() }
        }

        content()
    }
}

/** 统一的渲染层效果挂载。 */
internal fun Modifier.graphicsLayerCompat(effect: RenderEffect?): Modifier =
    if (effect == null || !effect.isSupported()) this
    else this.graphicsLayer { renderEffect = effect }

private var nextGlassId = 0

/**
 * YeUI 液态玻璃卡。
 *
 * @param blurRadius 背景模糊半径
 * @param tintAlpha 玻璃表面浅色叠层透明度
 * @param magnify 中心放大倍率（>1 时身后内容在玻璃中被放大，导航泡泡用它营造透镜感）
 * @param refractionHeight 边缘折射带宽度；null 时取 blurRadius × 0.85
 * @param refractionAmount 折射位移量；null 时与折射带同宽
 * @param depthEffect 景深（0–1），越大边缘越像厚玻璃弯折
 * @param rim 是否绘制棱边高光与光谱
 * @param rainbowFade 薄膜干涉光谱强度（0–1）
 */
@Composable
fun YeGlassCard(
    backdrop: YeBackdrop,
    modifier: Modifier = Modifier,
    shape: RoundedCornerShape = RoundedCornerShape(20.dp),
    blurRadius: Dp = 22.dp,
    tintAlpha: Float = 0.28f,
    magnify: Float = 1f,
    highlight: YeHighlight? = null,
    rim: Boolean = true,
    rimStrength: Float = 1f,
    rainbowFade: Float = 0f,
    active: Boolean = false,
    refractionHeight: Dp? = null,
    refractionAmount: Dp? = null,
    depthEffect: Float = 0f,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val id = remember { nextGlassId++ }
    val density = LocalDensity.current
    val cs = YeTheme.colors
    val isDark = (highlight != null && cs.isDark) || cs.isDark
    val refractH = refractionHeight ?: (blurRadius.value * 0.85f).dp
    val refractA = refractionAmount ?: refractH
    val tint = if (isDark) Color.Black.copy(alpha = 0.30f) else Color.White.copy(alpha = tintAlpha)
    val cornerPx = shape as? CornerBasedShape

    DisposableEffect(Unit) { onDispose { backdrop.remove(id) } }

    Box(
        modifier
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier)
            .drawBehind { drawRect(tint) }
            .onGloballyPositioned { coords ->
                val pos = coords.positionInRoot()
                val sz = coords.size
                val radii = if (cornerPx != null) {
                    cornerRadiiPx(shape, androidx.compose.ui.geometry.Size(sz.width.toFloat(), sz.height.toFloat()), density)
                } else {
                    floatArrayOf(0f, 0f, 0f, 0f)
                }
                backdrop.report(
                    id,
                    YeRegion(
                        left = pos.x - backdrop.originX,
                        top = pos.y - backdrop.originY,
                        width = sz.width.toFloat(),
                        height = sz.height.toFloat(),
                        cornerRadii = radii,
                        blurPx = with(density) { blurRadius.toPx() },
                        magnify = magnify,
                        refractionHeightPx = with(density) { refractH.toPx() },
                        refractionAmountPx = with(density) { refractA.toPx() },
                        depthEffect = depthEffect,
                    ),
                )
            }
            .clip(shape),
    ) {
        if (rim) {
            YeGlassRim(
                cornerRatio = 0.5f,
                rimStrength = rimStrength,
                rainbowFade = rainbowFade,
                active = active,
                isDark = isDark,
            )
        }
        content()
    }
}
