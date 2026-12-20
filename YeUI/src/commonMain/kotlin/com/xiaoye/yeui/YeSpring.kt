package com.xiaoye.yeui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/**
 * YeUI 全局统一 Q 弹弹簧规范。
 * 全端交互共用这套低阻尼过冲弹簧，替代零散的线性补间：
 * - [Press]  按压缩放：回弹快而明显
 * - [Pop]    出现 / 选中 / 入场：明显过冲
 * - [Glide]  位移滑入 / 退场：轻微过冲、干脆落定
 * - [Settle] 进度 / 数字 / 尺寸：温和过冲
 * - [Swift]  轻量快速反馈
 * - [Rubber] 越界拖拽的橡皮筋回位
 */
object YeSpring {
    val Press: FiniteAnimationSpec<Float> = spring(dampingRatio = 0.42f, stiffness = 480f)
    val Pop: FiniteAnimationSpec<Float> = spring(dampingRatio = 0.55f, stiffness = 420f)
    val Glide: FiniteAnimationSpec<Float> = spring(dampingRatio = 0.60f, stiffness = 420f)
    val Settle: FiniteAnimationSpec<Float> = spring(dampingRatio = 0.62f, stiffness = 300f)
    val Swift: FiniteAnimationSpec<Float> = spring(dampingRatio = 0.50f, stiffness = 600f)
    val Rubber: FiniteAnimationSpec<Float> = spring(dampingRatio = 0.50f, stiffness = 420f)

    /** 泛型入口，按目标类型（Float / Dp / IntOffset / Color）自动推断。 */
    fun <T> press(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.42f, stiffness = 480f)
    fun <T> pop(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.55f, stiffness = 420f)
    fun <T> glide(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.60f, stiffness = 420f)
    fun <T> settle(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.62f, stiffness = 300f)
    fun <T> swift(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.50f, stiffness = 600f)
    fun <T> rubber(): FiniteAnimationSpec<T> = spring(dampingRatio = 0.50f, stiffness = 420f)
}

/** 页面错峰入场进度：按 [index] 延迟后用低阻尼弹簧跑到 1，带轻微回弹。 */
@Composable
fun rememberYeEnterProgress(
    index: Int = 0,
    baseDelayMs: Long = 40L,
    stepMs: Long = 45L,
    maxDelayMs: Long = 420L,
): Float {
    var target by remember { mutableStateOf(0f) }
    LaunchedEffect(Unit) {
        delay((baseDelayMs + index * stepMs).coerceAtMost(maxDelayMs))
        target = 1f
    }
    val p by animateFloatAsState(
        targetValue = target,
        // 显式小阈值：默认阈值会截断回弹过冲
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f, visibilityThreshold = 0.0005f),
        label = "yeEnter$index",
    )
    return p
}

/** 非玻璃元素入场：上浮 + 淡入 + 轻微回弹缩放。 */
fun Modifier.yeRiseEnter(p: Float, travelDp: Float = 22f): Modifier {
    val v = p.coerceIn(0f, 1f)
    return this
        .offset { IntOffset(0, ((1f - p) * travelDp).dp.roundToPx()) }
        .alpha(v)
        .scale(0.97f + 0.03f * v)
}

/**
 * 玻璃元素入场：只允许 placement 位移，禁止 alpha / scale / graphicsLayer，
 * 避免玻璃采样层与渲染层错位。
 */
fun Modifier.yeGlassEnter(p: Float, travelDp: Float = 26f): Modifier =
    this.offset { IntOffset(0, ((1f - p) * travelDp).dp.roundToPx()) }

/** 玻璃元素横向入场。 */
fun Modifier.yeGlassEnterX(p: Float, travelDp: Float = -36f): Modifier =
    this.offset { IntOffset(((1f - p) * travelDp).dp.roundToPx(), 0) }

/** 玻璃「凝结」时的模糊半径插值。 */
fun yeGlassCondenseBlur(p: Float, targetDp: Float): Dp {
    val v = p.coerceIn(0f, 1f)
    return (4f + (targetDp - 4f) * v).dp
}

/** 按压 / 悬停交互状态。 */
@Stable
class YeInteraction(
    val source: MutableInteractionSource,
    val hovered: Boolean,
    val pressed: Boolean,
)

@Composable
fun rememberYeInteraction(): YeInteraction {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val pressed by source.collectIsPressedAsState()
    return YeInteraction(source, hovered, pressed)
}

/** 按压回弹缩放（非玻璃元素或玻璃内部子元素使用）。 */
@Composable
fun Modifier.yePressScale(pressed: Boolean, pressedScale: Float = 0.965f): Modifier {
    val s by animateFloatAsState(
        if (pressed) pressedScale else 1f,
        spring(dampingRatio = 0.6f, stiffness = 520f, visibilityThreshold = 0.0005f),
        label = "yePressScale",
    )
    return this.scale(s)
}

/**
 * 页签切换宿主：新页按导航方向弹簧滑入，只用 offset 位移，
 * 因此页面内的液态玻璃子元素保持合法。
 */
@Composable
fun <S> YePageHost(
    target: S,
    order: (S) -> Int,
    modifier: Modifier = Modifier,
    content: @Composable (S) -> Unit,
) {
    var shown by remember { mutableStateOf(target) }
    var dir by remember { mutableIntStateOf(1) }
    val shift = remember { Animatable(0f) }
    LaunchedEffect(target) {
        if (target == shown) return@LaunchedEffect
        dir = if (order(target) >= order(shown)) 1 else -1
        shown = target
        shift.snapTo(dir.toFloat())
        shift.animateTo(
            0f,
            spring(dampingRatio = 0.8f, stiffness = 300f, visibilityThreshold = 0.0005f),
        )
    }
    Box(modifier) {
        key(shown) {
            Box(
                Modifier
                    .fillMaxSize()
                    .offset { IntOffset(0, (shift.value * 48.dp.toPx()).roundToInt()) },
            ) {
                content(shown)
            }
        }
    }
}

/** 供自定义手势使用的进度型弹簧动画器构造。 */
@Composable
fun rememberYeAnimatable(initial: Float): Animatable<Float, AnimationVector1D> =
    remember { Animatable(initial) }
