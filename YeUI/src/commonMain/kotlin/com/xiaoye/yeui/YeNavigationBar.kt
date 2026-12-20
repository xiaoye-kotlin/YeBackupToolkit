package com.xiaoye.yeui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** 底部导航项。 */
data class YeNavItem(
    val label: String,
    val glyph: YeGlyph,
)

/** 就近 tab：tab 中心在 (i+0.5)*tabW，两 tab 边界在 i*tabW，用 floor 即得最近项。 */
private fun yeTabIndexFromX(x: Float, tabW: Float, itemCount: Int): Int {
    if (tabW <= 0f) return 0
    return (x / tabW).toInt().coerceIn(0, itemCount - 1)
}

/** 连续预览位置：tab 中心对齐整数索引，两 tab 边界才是 0.5 混合。 */
private fun yeTabIndexFloatFromX(x: Float, tabW: Float, itemCount: Int): Float {
    if (tabW <= 0f) return 0f
    return (x / tabW - 0.5f).coerceIn(0f, (itemCount - 1).toFloat())
}

/** 把内容裁剪到水平带 [left, right]（局部坐标 px），用于泡泡经过时只给框住的那段文字染色。 */
private class HorizontalBandShape(
    private val left: Float,
    private val right: Float,
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val l = left.coerceIn(0f, size.width)
        val r = right.coerceIn(0f, size.width)
        val rr = if (l > r) l else r
        return Outline.Rectangle(Rect(l, 0f, rr, size.height))
    }
}

/**
 * YeUI 底部液态玻璃导航栏。
 *
 * 由「玻璃胶囊托盘 + 可交互液体泡泡 + 标签行」三层组成：
 * - 托盘与泡泡均为真实背景采样玻璃：少模糊 + 宽折射带 + 景深 + 双峰镜面高光；
 * - 泡泡静止态就略高于托盘并探出边缘，长按 / 点选时弹高、拉宽，并叠加薄膜干涉彩虹；
 * - 手势：点击滑行、120ms 长按拾取、横向跟手、速度低通驱动的液体拉伸、松手就近吸合；
 * - 图标与文字随泡泡覆盖边界实时染主色，靠近棱边时出现红/青色散与光谱镶边。
 *
 * @param backdrop 由 [rememberYeBackdrop] 创建并传给 [YeGlassHost]
 * @param selected 当前选中项索引
 * @param onSelect 点击或拖拽吸合后的选中回调
 * @param badges 角标（索引 → 数量，<=0 不显示）
 * @param haptic 轻反馈回调（可接入设备震动，默认空）
 */
@Composable
fun YeLiquidNavigationBar(
    backdrop: YeBackdrop,
    items: List<YeNavItem>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    badges: Map<Int, Int> = emptyMap(),
    onPreview: (Int) -> Unit = {},
    onPreviewFloat: (Float) -> Unit = {},
    haptic: (YeHapticKind) -> Unit = {},
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val cs = YeTheme.colors

    val expanded = remember { mutableStateOf(false) }
    val dragging = remember { mutableStateOf(false) }
    val settling = remember { mutableStateOf(false) }
    val dragCenter = remember { mutableStateOf(0f) }
    val dragVel = remember { mutableStateOf(0f) }
    val tapExpand = remember { mutableStateOf(false) }
    val tabW = remember { mutableStateOf(0f) }
    val centerAnim = remember { Animatable(0f) }

    val barHeight = 66.dp
    val bubbleRestH = 76.dp
    val bubbleActiveH = 100.dp
    val barBottomGap = 24.dp
    val containerHeight = barHeight + barBottomGap * 2
    val bubbleWFactor = 1.34f

    val bubbleWBoost by animateFloatAsState(
        targetValue = if (expanded.value || tapExpand.value) 0.42f else 0f,
        animationSpec = if (settling.value) spring(dampingRatio = 0.8f, stiffness = 650f)
        else spring(dampingRatio = 0.65f, stiffness = 800f),
        label = "yeBubbleWBoost",
    )
    val indicatorW = tabW.value * (bubbleWFactor + bubbleWBoost)
    val indicatorWdp = (indicatorW / density.density).dp

    val focusT by animateFloatAsState(
        targetValue = if (expanded.value) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 380f),
        label = "yeFocusT",
    )

    var centerPositioned by remember { mutableStateOf(false) }
    LaunchedEffect(tabW.value) {
        if (tabW.value > 0f && !centerPositioned) {
            centerPositioned = true
            centerAnim.snapTo(selected * tabW.value + tabW.value / 2f)
        }
    }
    LaunchedEffect(selected) {
        if (tabW.value > 0f && !dragging.value) {
            centerAnim.animateTo(
                selected * tabW.value + tabW.value / 2f,
                YeSpring.glide(),
            )
        }
    }

    val stretch by animateFloatAsState(
        targetValue = (if (dragging.value) (abs(dragVel.value) * 0.045f).coerceIn(0f, 0.5f) else 0f)
            .coerceAtLeast(if (!dragging.value) (abs(centerAnim.velocity) * 0.00045f).coerceIn(0f, 0.26f) else 0f),
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 240f),
        label = "yeStretch",
    )
    val bubbleCenter = if (dragging.value) dragCenter.value else centerAnim.value
    val bubbleOffsetX = bubbleCenter - indicatorW / 2f

    val targetCenter = selected * tabW.value + tabW.value / 2f
    val active = expanded.value || dragging.value || tapExpand.value ||
        (abs(centerAnim.value - targetCenter) > 2f && !settling.value)

    val bubbleScale by animateFloatAsState(
        targetValue = if (active) 1.12f else 1f,
        animationSpec = if (settling.value) spring(dampingRatio = 0.8f, stiffness = 650f)
        else spring(dampingRatio = 0.34f, stiffness = 320f),
        label = "yeBubbleScale",
    )
    val bubbleHeight by animateDpAsState(
        targetValue = if (active) bubbleActiveH else bubbleRestH,
        animationSpec = if (settling.value) spring(dampingRatio = 0.8f, stiffness = 650f)
        else spring(dampingRatio = 0.58f, stiffness = 360f),
        label = "yeBubbleHeight",
    )
    val rainbowDone = !active && bubbleHeight <= bubbleRestH
    val rainbowFade by animateFloatAsState(
        targetValue = if (rainbowDone) 0f else 1f,
        animationSpec = tween(
            durationMillis = if (rainbowDone) 260 else 150,
            easing = if (rainbowDone) LinearOutSlowInEasing else FastOutSlowInEasing,
        ),
        label = "yeRainbowFade",
    )
    val trayScale by animateFloatAsState(
        targetValue = if (expanded.value) 1.035f else 1f,
        animationSpec = if (settling.value)
            spring(dampingRatio = 0.4f, stiffness = 800f, visibilityThreshold = 0.0005f)
        else spring(dampingRatio = 0.55f, stiffness = 320f),
        label = "yeTrayScale",
    )

    /**
     * 统一滑行入口：带速度改奔新目标，快速连点轨迹连续不瞬移；
     * 每跨过一栏给一次轻反馈。
     */
    fun slideBubbleTo(targetX: Float) {
        scope.launch {
            if (tabW.value <= 0f) {
                centerAnim.animateTo(targetX, YeSpring.glide())
                return@launch
            }
            var lastCol = (centerAnim.value / tabW.value).toInt()
            centerAnim.animateTo(targetX, YeSpring.glide()) {
                val col = (value / tabW.value).toInt()
                if (col != lastCol) {
                    lastCol = col
                    haptic(YeHapticKind.Tick)
                }
            }
        }
    }

    Box(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 58.dp)
            .height(containerHeight),
    ) {
        // 1) 底部玻璃胶囊托盘
        YeGlassCard(
            backdrop = backdrop,
            shape = RoundedCornerShape(33.dp),
            blurRadius = 8.dp,
            tintAlpha = 0.10f,
            magnify = 1.06f,
            refractionHeight = 26.dp,
            refractionAmount = 34.dp,
            depthEffect = 0.6f,
            rim = false,
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .align(Alignment.Center)
                .scale(trayScale),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val h = size.height
                val r = h / 2f
                val edge = h * 0.011f
                drawRoundRect(
                    color = Color.Black.copy(alpha = 0.045f),
                    topLeft = Offset(edge / 2f, edge / 2f),
                    size = Size(size.width - edge, h - edge),
                    cornerRadius = CornerRadius(r - edge / 2f),
                    style = Stroke(width = edge),
                )
                val rimW = h * 0.032f
                drawRoundRect(
                    color = Color.White.copy(alpha = 0.32f),
                    topLeft = Offset(rimW, rimW),
                    size = Size(size.width - rimW * 2f, h - rimW * 2f),
                    cornerRadius = CornerRadius(r - rimW),
                    style = Stroke(width = rimW),
                    blendMode = BlendMode.Screen,
                )
            }
        }

        // 2) 可交互玻璃泡泡（不被托盘裁剪，可弹出）
        val shadowPadX = 18.dp
        val shadowPadY = 14.dp
        val bubbleActive = expanded.value || tapExpand.value
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .offset {
                    IntOffset(
                        (bubbleOffsetX - shadowPadX.value * density.density).roundToInt(),
                        0,
                    )
                }
                .width(indicatorWdp + shadowPadX * 2)
                .height(bubbleHeight + shadowPadY * 2),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(50.dp))
                    .width(indicatorWdp)
                    .height(bubbleHeight)
                    .scale(
                        bubbleScale * (1f + stretch),
                        bubbleScale * (1f - stretch * 0.5f),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                YeGlassCard(
                    backdrop = backdrop,
                    shape = RoundedCornerShape(50),
                    blurRadius = if (bubbleActive) 6.dp else 4.dp,
                    tintAlpha = if (bubbleActive) 0.10f else 0.07f,
                    magnify = if (bubbleActive) 1.36f else 1.26f,
                    refractionHeight = 22.dp,
                    refractionAmount = 30.dp,
                    depthEffect = 0.8f,
                    rim = false,
                    active = bubbleActive,
                    rainbowFade = rainbowFade,
                ) {
                    Canvas(Modifier.fillMaxSize()) {
                        drawYeGlassRim(
                            w = size.width,
                            h = size.height,
                            cornerRatio = 0.5f,
                            rimStrength = 1f,
                            rainbowFade = rainbowFade,
                            active = bubbleActive,
                            isDark = cs.isDark,
                        )
                    }
                }
            }
        }

        // 3) 标签行（最上层，承载手势）
        Row(
            Modifier
                .fillMaxWidth()
                .height(barHeight)
                .align(Alignment.Center)
                .onSizeChanged { tabW.value = it.width.toFloat() / items.size.coerceAtLeast(1) }
                .pointerInput(Unit) {
                    yeNavGestures(
                        scope = scope,
                        tabW = tabW,
                        itemCount = items.size,
                        expanded = expanded,
                        dragging = dragging,
                        settling = settling,
                        dragCenter = dragCenter,
                        dragVel = dragVel,
                        bubbleWFactor = bubbleWFactor,
                        centerAnim = centerAnim,
                        tapExpand = tapExpand,
                        onSlideTo = { slideBubbleTo(it) },
                        onGestureStart = { /* 泡泡驾驶权由本组件统一托管 */ },
                        onSelect = onSelect,
                        onPreview = onPreview,
                        onPreviewFloat = onPreviewFloat,
                        haptic = haptic,
                    )
                },
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEachIndexed { i, item ->
                val tx = tabW.value * (i + 0.5f)
                val scaleH = bubbleScale * (1f + stretch)
                val half = (indicatorW / 2f) * scaleH
                val ble = bubbleCenter - half
                val bre = bubbleCenter + half
                val rim = if (tabW.value > 1f) {
                    val dL = abs(tx - ble)
                    val dR = abs(tx - bre)
                    val dEdge = if (dL < dR) dL else dR
                    (1f - dEdge / (tabW.value * 0.6f)).coerceIn(0f, 1f)
                } else 0f
                val preview = yeTabIndexFromX(bubbleCenter, tabW.value, items.size).coerceIn(0, items.size - 1)
                Box(
                    Modifier.weight(1f).fillMaxSize(),
                    contentAlignment = Alignment.Center,
                ) {
                    YeNavTab(
                        item = item,
                        selected = i == preview,
                        dimT = if (i == preview) 0f else focusT,
                        rim = rim,
                        coverL = ble,
                        coverR = bre,
                        tabCenterX = tx,
                        tabLeftX = tabW.value * i,
                    )
                    val badge = badges[i] ?: 0
                    if (badge > 0 && selected != i) {
                        Box(
                            Modifier
                                .align(Alignment.TopEnd)
                                .offset(x = (-12).dp, y = 8.dp)
                                .size(if (badge > 9) 20.dp else 18.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFFF3B30)),
                            contentAlignment = Alignment.Center,
                        ) {
                            YeText(
                                if (badge > 99) "99+" else badge.toString(),
                                color = Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 轻反馈类型，接入设备时映射为不同强度的触感。 */
enum class YeHapticKind { Tick, Light, Medium }

private suspend fun PointerInputScope.yeNavGestures(
    scope: CoroutineScope,
    tabW: MutableState<Float>,
    itemCount: Int,
    expanded: MutableState<Boolean>,
    dragging: MutableState<Boolean>,
    settling: MutableState<Boolean>,
    dragCenter: MutableState<Float>,
    dragVel: MutableState<Float>,
    bubbleWFactor: Float,
    centerAnim: Animatable<Float, AnimationVector1D>,
    tapExpand: MutableState<Boolean>,
    onSelect: (Int) -> Unit,
    onPreview: (Int) -> Unit,
    onPreviewFloat: (Float) -> Unit,
    onSlideTo: (Float) -> Unit,
    onGestureStart: () -> Unit,
    haptic: (YeHapticKind) -> Unit,
) {
    val longPressMs = 120L
    val tapExpandMs = 350L
    val moveCancelPx = 12f
    var tapExpandJob: Job? = null
    var releaseJob: Job? = null
    awaitPointerEventScope {
        while (true) {
            val down = awaitPointerEvent().changes.firstOrNull { it.pressed } ?: continue
            settling.value = false
            tapExpandJob?.cancel()
            releaseJob?.cancel()
            onGestureStart()
            val downX = down.position.x
            var engaged = false
            var isTap = true
            val minC = tabW.value * 0.5f
            val maxC = tabW.value * (itemCount - 0.5f)
            val downTab = yeTabIndexFromX(downX, tabW.value, itemCount)
            val grabOffset = downTab * tabW.value + tabW.value / 2f - downX
            var lastCx = (downX + grabOffset).coerceIn(minC, maxC)
            val job = scope.launch {
                delay(longPressMs)
                engaged = true
                expanded.value = true
                dragging.value = true
                dragCenter.value = lastCx
                onPreview(downTab)
                onPreviewFloat(yeTabIndexFloatFromX(lastCx, tabW.value, itemCount))
            }
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (!change.pressed) break
                if (!engaged) {
                    val dx = change.position.x - downX
                    val dy = change.position.y - down.position.y
                    if (abs(dx) > moveCancelPx) {
                        job.cancel()
                        engaged = true
                        expanded.value = true
                        dragging.value = true
                    } else if (abs(dy) > moveCancelPx) {
                        job.cancel()
                        isTap = false
                        break
                    } else {
                        continue
                    }
                }
                isTap = false
                val cx = (change.position.x + grabOffset).coerceIn(minC, maxC)
                val dv = cx - lastCx
                lastCx = cx
                dragVel.value = dragVel.value * 0.6f + dv * 0.4f
                dragCenter.value = cx
                onPreview(yeTabIndexFromX(cx, tabW.value, itemCount))
                onPreviewFloat(yeTabIndexFloatFromX(cx, tabW.value, itemCount))
                change.consume()
            }
            job.cancel()
            dragVel.value = 0f
            if (engaged) {
                tapExpandJob?.cancel()
                val ni = yeTabIndexFromX(dragCenter.value, tabW.value, itemCount)
                releaseJob = scope.launch {
                    centerAnim.snapTo(dragCenter.value)
                    dragging.value = false
                    settling.value = true
                    expanded.value = false
                    try {
                        centerAnim.animateTo(
                            targetValue = ni * tabW.value + tabW.value / 2f,
                            animationSpec = spring(dampingRatio = 0.62f, stiffness = 380f),
                        )
                    } finally {
                        expanded.value = false
                    }
                }
                onSelect(ni)
            } else if (isTap) {
                val ti = yeTabIndexFromX(downX, tabW.value, itemCount)
                onSlideTo(ti * tabW.value + tabW.value / 2f)
                val halfW = tabW.value * bubbleWFactor / 2f
                if (abs(downX - centerAnim.value) <= halfW + 8f) {
                    tapExpandJob?.cancel()
                    tapExpandJob = scope.launch {
                        tapExpand.value = true
                        try {
                            delay(tapExpandMs)
                        } finally {
                            tapExpand.value = false
                        }
                    }
                }
                haptic(YeHapticKind.Tick)
                onSelect(ti)
            }
        }
    }
}

@Composable
private fun YeNavTab(
    item: YeNavItem,
    selected: Boolean,
    dimT: Float = 0f,
    rim: Float = 0f,
    coverL: Float = 0f,
    coverR: Float = 0f,
    tabCenterX: Float = 0f,
    tabLeftX: Float = 0f,
) {
    val cs = YeTheme.colors
    val baseColor = if (selected) cs.primary else cs.onSurfaceSecondary
    val scale by animateFloatAsState(
        targetValue = if (selected) 1.12f else 1f,
        animationSpec = spring(dampingRatio = 0.7f, stiffness = 420f),
        label = "yeTabScale",
    )
    val dimAlpha = 1f - 0.62f * dimT
    val dimScale = 1f - 0.08f * dimT
    val r = rim.coerceIn(0f, 1f)
    val w = if (selected) FontWeight.Bold else FontWeight.Medium
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(dimAlpha)
            .scale(dimScale),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Canvas(Modifier.size(28.dp).scale(scale)) {
            drawYeGlyph(item.glyph, size, color = baseColor, strokeWidthFactor = 0.085f)
            val visScale = scale * dimScale
            val cx = size.minDimension / 2f
            if (visScale > 0.01f) {
                val cl = ((coverL - tabCenterX + cx * visScale) / visScale).coerceIn(0f, size.width)
                val cr = ((coverR - tabCenterX + cx * visScale) / visScale).coerceIn(0f, size.width)
                if (cr - cl > 0.5f) {
                    clipRect(left = cl, right = cr) {
                        drawYeGlyph(item.glyph, size, color = cs.primary, strokeWidthFactor = 0.085f)
                    }
                }
            }
            if (r > 0.01f) {
                val off = r * size.minDimension * 0.10f
                withTransform({ translate(off, off * 0.3f) }) {
                    drawYeGlyph(item.glyph, size, color = Color(0xFFFF2D55).copy(alpha = r), strokeWidthFactor = 0.16f)
                }
                withTransform({ translate(-off, -off * 0.3f) }) {
                    drawYeGlyph(item.glyph, size, color = Color(0xFF00E5FF).copy(alpha = r), strokeWidthFactor = 0.16f)
                }
                drawYeGlyph(item.glyph, size, brush = yeSpectralBrush(alpha = r), strokeWidthFactor = 0.16f)
            }
        }
        Spacer(Modifier.height(4.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            if (r > 0.01f) {
                val spectral = listOf(
                    Color(0xFFFF0040), Color(0xFFFFA500), Color(0xFFFFFF00),
                    Color(0xFF00FF66), Color(0xFF00BFFF), Color(0xFF8A2BE2),
                )
                spectral.forEachIndexed { k, c ->
                    val dx = ((k - 2.5f) * r).dp
                    YeText(
                        item.label,
                        color = c.copy(alpha = r * 0.55f),
                        fontSize = 13.sp,
                        fontWeight = w,
                        modifier = Modifier.offset(x = dx, y = 0.dp),
                    )
                }
            }
            YeText(
                item.label,
                color = baseColor,
                fontSize = 13.sp,
                fontWeight = w,
                textAlign = TextAlign.Center,
            )
            if (!selected && coverR - coverL > 0.5f) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(HorizontalBandShape(coverL - tabLeftX, coverR - tabLeftX)),
                    contentAlignment = Alignment.Center,
                ) {
                    YeText(
                        item.label,
                        color = cs.primary,
                        fontSize = 13.sp,
                        fontWeight = w,
                    )
                }
            }
        }
    }
}

