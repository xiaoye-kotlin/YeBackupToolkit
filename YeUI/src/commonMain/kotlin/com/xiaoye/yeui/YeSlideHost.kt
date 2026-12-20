package com.xiaoye.yeui

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** 切页风格：整屏联动的页签切换 / 带视差的下钻推入。 */
enum class YeSlideStyle { Pager, Push }

private val PagerSpring: AnimationSpec<Float> = spring(dampingRatio = 0.84f, stiffness = 380f)
private val PushSpring: AnimationSpec<Float> = spring(dampingRatio = 0.86f, stiffness = 420f)
private val RubberSpring: AnimationSpec<Float> = spring(dampingRatio = 0.5f, stiffness = 420f)

private const val PUSH_PARALLAX = 0.25f
private const val PUSH_DIM = 0.14f
private const val COMMIT_FRACTION = 0.4f
private const val FLING_SCREENS = 0.9f

@Stable
private class SlideHostState<S>(
    initial: S,
    private val style: YeSlideStyle,
    private val scope: CoroutineScope,
) {
    var from by mutableStateOf(initial)
    var to by mutableStateOf<S?>(null)
    var dir by mutableIntStateOf(1)
    var p by mutableFloatStateOf(0f)
    var rubber by mutableFloatStateOf(0f)

    private var target: S = initial
    private var job: Job? = null
    private var dragOffset = 0f
    private val spec get() = if (style == YeSlideStyle.Pager) PagerSpring else PushSpring

    private fun finish(dest: S) {
        from = dest
        to = null
        p = 0f
        rubber = 0f
    }

    fun go(dest: S, isForward: (S, S) -> Boolean) {
        if (dest == target && (job?.isActive == true || (to == null && from == dest))) return
        target = dest
        job?.cancel()
        val cur = to
        if (cur != null && cur != dest && p >= 0.5f) finish(cur)
        if (dest == from) {
            job = scope.launch { settleBack(0f) }
            return
        }
        if (to != dest) {
            to = dest
            dir = if (isForward(from, dest)) 1 else -1
        }
        job = scope.launch { settleForward(0f) }
    }

    private suspend fun settleForward(velocity: Float) {
        val dest = to ?: return
        rubber = 0f
        animate(p, 1f, velocity, spec) { v, _ -> p = v }
        finish(dest)
    }

    private suspend fun settleBack(velocity: Float) {
        if (rubber != 0f) {
            animate(rubber, 0f, 0f, RubberSpring) { v, _ -> rubber = v }
        }
        if (to != null) {
            animate(p, 0f, velocity, spec) { v, _ -> p = v }
            to = null
            p = 0f
        }
    }

    fun dragStart(width: Float): Boolean {
        if (width <= 0f) return false
        if (style == YeSlideStyle.Push && to != null) return false
        job?.cancel()
        dragOffset = if (to != null) -dir * p * width else rubber
        return true
    }

    fun drag(dx: Float, width: Float, neighbor: (S, Int) -> S?) {
        dragOffset += dx
        if (style == YeSlideStyle.Push) dragOffset = dragOffset.coerceAtLeast(0f)
        if (dragOffset == 0f) {
            p = 0f
            rubber = 0f
            return
        }
        val want = if (dragOffset < 0f) 1 else -1
        if (to == null || dir != want) {
            to = neighbor(from, want)
            dir = want
        }
        if (to == null) {
            p = 0f
            rubber = if (style == YeSlideStyle.Pager) rubberBand(dragOffset, width) else 0f
        } else {
            rubber = 0f
            p = (abs(dragOffset) / width).coerceIn(0f, 1f)
        }
    }

    fun release(velocityX: Float, width: Float): S? {
        val dest = to ?: run {
            job = scope.launch { settleBack(0f) }
            return null
        }
        val vp = (-velocityX * dir / width).coerceIn(-6f, 6f)
        val commit = if (abs(vp) > FLING_SCREENS) vp > 0f else p > COMMIT_FRACTION
        if (commit) {
            target = dest
            job = scope.launch { settleForward(vp) }
            return dest
        }
        job = scope.launch { settleBack(vp) }
        return null
    }

    fun xOf(page: S, width: Float): Float {
        val t = to ?: return rubber
        val isFrom = page == from
        if (!isFrom && page != t) return 0f
        return when (style) {
            YeSlideStyle.Pager -> if (isFrom) -dir * p * width + rubber else dir * (1f - p) * width
            YeSlideStyle.Push -> if (dir == 1) {
                if (isFrom) -PUSH_PARALLAX * width * p else width * (1f - p)
            } else {
                if (isFrom) width * p else -PUSH_PARALLAX * width * (1f - p)
            }
        }
    }

    fun DrawScope.drawUnder(page: S, width: Float) {
        val t = to ?: return
        val under = if (dir == 1) from else t
        if (page != under) return
        val covered = (if (dir == 1) p else 1f - p).coerceIn(0f, 1f)
        if (covered <= 0f) return
        drawRect(Color.Black, alpha = PUSH_DIM * covered)
        val top = if (dir == 1) t else from
        val edge = xOf(top, width) - xOf(under, width)
        val shadowW = 14.dp.toPx()
        if (edge > 0f && edge < size.width + shadowW) {
            drawRect(
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.10f)),
                    startX = edge - shadowW,
                    endX = edge,
                ),
                topLeft = Offset(edge - shadowW, 0f),
                size = Size(shadowW, size.height),
            )
        }
    }
}

/** 越拉越重、最多约 0.3 屏的橡皮筋阻尼。 */
private fun rubberBand(offset: Float, width: Float): Float {
    val d = abs(offset) / width
    val r = (1f - 1f / (d * 1.2f + 1f)) * width * 0.5f
    return if (offset < 0f) -r else r
}

/**
 * 弹性切页容器：弹簧驱动的页签联动与下钻推入。
 * 手指拖多少页面走多少；松手按位移（>40%）或甩动速度决定翻页还是橡皮筋弹回；
 * 动画中途再点 / 再拖都从当前位置和速度接着走，不跳帧。
 *
 * 页面只做 placement 位移与纯绘制（压暗 / 投影），不套 alpha / graphicsLayer。
 */
@Composable
fun <S> YeSlideHost(
    targetState: S,
    modifier: Modifier = Modifier,
    style: YeSlideStyle = YeSlideStyle.Push,
    isForward: (from: S, to: S) -> Boolean,
    swipeEnabled: Boolean = false,
    swipeNeighbor: (from: S, dir: Int) -> S? = { _, _ -> null },
    onSwipeCommit: (S) -> Unit = {},
    onSwipeProgress: ((from: S, to: S?, p: Float) -> Unit)? = null,
    onSwipeEnd: ((committed: S?) -> Unit)? = null,
    content: @Composable (S) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val state = remember { SlideHostState(targetState, style, scope) }
    val forward by rememberUpdatedState(isForward)
    val neighbor by rememberUpdatedState(swipeNeighbor)
    val commit by rememberUpdatedState(onSwipeCommit)
    val progress by rememberUpdatedState(onSwipeProgress)
    val end by rememberUpdatedState(onSwipeEnd)
    LaunchedEffect(targetState) { state.go(targetState, forward) }

    var width by remember { mutableFloatStateOf(0f) }
    val bg = YeTheme.colors.background
    val gesture = if (swipeEnabled) {
        Modifier.pointerInput(state) {
            val tracker = VelocityTracker()
            var accepted = false
            fun finishDrag(vx: Float) {
                if (!accepted) return
                accepted = false
                val to = state.release(vx, width)
                if (to != null) commit(to)
                end?.invoke(to)
            }
            detectHorizontalDragGestures(
                onDragStart = {
                    tracker.resetTracking()
                    accepted = state.dragStart(width)
                },
                onDragEnd = { finishDrag(tracker.calculateVelocity().x) },
                onDragCancel = { finishDrag(0f) },
                onHorizontalDrag = { change, dx ->
                    if (accepted) {
                        tracker.addPosition(change.uptimeMillis, change.position)
                        change.consume()
                        state.drag(dx, width, neighbor)
                        progress?.invoke(state.from, state.to, state.p)
                    }
                },
            )
        }
    } else {
        Modifier
    }

    Box(modifier.onSizeChanged { width = it.width.toFloat() }.then(gesture)) {
        val from = state.from
        val to = state.to
        val pages = when {
            to == null -> listOf(from)
            style == YeSlideStyle.Push && state.dir == -1 -> listOf(to, from)
            else -> listOf(from, to)
        }
        for (page in pages) {
            key(page) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .offset { IntOffset(state.xOf(page, width).roundToInt(), 0) }
                        .background(bg)
                        .then(
                            if (style == YeSlideStyle.Push) {
                                Modifier.drawWithContent {
                                    drawContent()
                                    with(state) { drawUnder(page, width) }
                                }
                            } else {
                                Modifier
                            },
                        ),
                ) {
                    content(page)
                }
            }
        }
    }
}
