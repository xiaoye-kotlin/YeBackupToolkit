package com.xiaoye.yeui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/** 轻量提示条状态：非挂起调用，发完立即返回。 */
class YeSnackbarHostState {
    var message by mutableStateOf<String?>(null)
        internal set
    private var job: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun show(message: String, durationMs: Long = 2400L) {
        job?.cancel()
        this.message = message
        job = scope.launch {
            delay(durationMs)
            this@YeSnackbarHostState.message = null
        }
    }
}

@Composable
fun rememberYeSnackbarHostState(): YeSnackbarHostState = remember { YeSnackbarHostState() }

val LocalYeSnackbar = staticCompositionLocalOf { YeSnackbarHostState() }

fun YeSnackbarHostState.toast(message: String) = show(message)

/** YeUI 页面根容器：提供全局提示条与弹层宿主。 */
@Composable
fun YeScaffold(
    modifier: Modifier = Modifier,
    snackbar: YeSnackbarHostState = rememberYeSnackbarHostState(),
    bottomClearance: androidx.compose.ui.unit.Dp = 0.dp,
    content: @Composable () -> Unit,
) {
    val cs = YeTheme.colors
    CompositionLocalProvider(LocalYeSnackbar provides snackbar) {
        Box(modifier.fillMaxSize().background(cs.background)) {
            content()
            YeSnackbarHost(snackbar, bottomClearance)
        }
    }
}

/** 提示条：底部居中深色胶囊，弹性入场。 */
@Composable
private fun YeSnackbarHost(state: YeSnackbarHostState, bottomClearance: androidx.compose.ui.unit.Dp) {
    val msg = state.message ?: return
    val p by animateFloatAsState(
        targetValue = 1f,
        animationSpec = YeSpring.pop(),
        label = "yeSnackbar",
    )
    Box(
        Modifier
            .fillMaxSize()
            .padding(bottom = 40.dp + bottomClearance),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Box(
            Modifier
                .alpha(p.coerceIn(0f, 1f))
                .scale(0.92f + 0.08f * p)
                .clip(RoundedCornerShape(22.dp))
                .background(Color(0xFF263247).copy(alpha = 0.94f))
                .padding(horizontal = 18.dp, vertical = 11.dp),
        ) {
            YeText(msg, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

/**
 * 确认弹窗：窗口内覆盖层 + 上浮淡入弹性弹簧，支持任意自定义内容。
 */
@Composable
fun YeConfirmDialog(
    show: Boolean,
    title: String,
    summary: String? = null,
    confirmText: String = "确定",
    cancelText: String = "取消",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    content: (@Composable () -> Unit)? = null,
) {
    if (!show) return
    val cs = YeTheme.colors
    val p by animateFloatAsState(
        targetValue = 1f,
        animationSpec = YeSpring.pop(),
        label = "yeDialog",
    )
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .fillMaxSize()
                .alpha((p.coerceIn(0f, 1f)) * 0.32f)
                .background(Color.Black)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDismiss() },
        )
        Column(
            Modifier
                .widthIn(min = 280.dp, max = 440.dp)
                .alpha(p.coerceIn(0f, 1f))
                .scale(0.94f + 0.06f * p)
                .clip(RoundedCornerShape(24.dp))
                .background(cs.surfaceContainer)
                .padding(horizontal = 22.dp, vertical = 20.dp),
        ) {
            YeText(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            if (summary != null) {
                Spacer(Modifier.height(8.dp))
                YeText(summary, color = cs.onSurfaceSecondary, fontSize = 13.sp)
            }
            if (content != null) {
                Spacer(Modifier.height(12.dp))
                content()
            }
            Spacer(Modifier.height(20.dp))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
            ) {
                YeButton(cancelText, onDismiss, style = YeButtonStyle.Secondary, compact = true)
                YeButton(confirmText, onConfirm, compact = true)
            }
        }
    }
}

/**
 * 底部弹层：抓手 + 弹簧滑入 + 遮罩；内容中的 `close()` 触发退场，
 * 退场动画播完才回调 [onDismiss]。
 */
@Composable
fun YeBottomSheet(
    show: Boolean,
    onDismiss: () -> Unit,
    title: String? = null,
    content: @Composable ColumnScope.(close: () -> Unit) -> Unit,
) {
    if (!show) return
    val cs = YeTheme.colors
    val scope = rememberCoroutineScope()
    val slide = remember { Animatable(1f) }
    LaunchedEffect(Unit) { slide.animateTo(0f, YeSpring.glide()) }
    fun close() {
        scope.launch {
            slide.animateTo(1f, YeSpring.swift())
            onDismiss()
        }
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        Box(
            Modifier
                .fillMaxSize()
                .alpha((1f - slide.value).coerceIn(0f, 1f) * 0.34f)
                .background(Color.Black)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close() },
        )
        Column(
            Modifier
                .fillMaxWidth()
                .imePadding()
                .offset { IntOffset(0, (slide.value * 420f).dp.roundToPx()) }
                .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                .background(cs.surfaceContainer)
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .padding(bottom = 16.dp),
        ) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier
                        .size(38.dp, 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(cs.outline),
                )
            }
            Spacer(Modifier.height(8.dp))
            if (title != null) {
                YeText(title, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(10.dp))
            }
            content(::close)
        }
    }
}

/** 动作菜单锚点。 */
enum class YeMenuAnchor { TopStart, TopEnd, BottomCenter }

/** 动作菜单项。 */
class YeMenuAction(
    val label: String,
    val onClick: () -> Unit,
    val destructive: Boolean = false,
)

/**
 * 锚定式横向长条动作菜单：约 44dp 高，小图标 + 小字内联，
 * 支持贴气泡定位（anchorRect）与屏幕对齐，进出场带 Q 弹缩放与薄膜光谱。
 */
@Composable
fun YeActionMenu(
    visible: Boolean,
    actions: List<YeMenuAction>,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    anchor: YeMenuAnchor = YeMenuAnchor.BottomCenter,
    anchorRect: Rect? = null,
) {
    if (!visible) return
    val cs = YeTheme.colors
    val scope = rememberCoroutineScope()
    val p = remember { Animatable(1f) }
    LaunchedEffect(Unit) { p.animateTo(0f, YeSpring.pop()) }
    fun dismiss() {
        scope.launch {
            p.animateTo(1f, YeSpring.swift())
            onDismiss()
        }
    }
    var screenSize by remember { mutableStateOf(IntSize.Zero) }
    var cardSize by remember { mutableStateOf(IntSize.Zero) }
    val density = LocalDensity.current

    Box(
        Modifier.fillMaxSize().onSizeChanged { screenSize = it },
        contentAlignment = if (anchorRect != null) Alignment.TopStart else when (anchor) {
            YeMenuAnchor.TopStart -> Alignment.TopStart
            YeMenuAnchor.TopEnd -> Alignment.TopEnd
            YeMenuAnchor.BottomCenter -> Alignment.BottomCenter
        },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .alpha(0.24f * (1f - p.value))
                .background(Color.Black)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { dismiss() },
        )
        val enterV = 1f - p.value
        Box(
            modifier
                .onSizeChanged { cardSize = it }
                .then(
                    if (anchorRect != null) {
                        Modifier.offset {
                            val drift = (p.value * 20f * density.density).roundToInt()
                            if (cardSize == IntSize.Zero || screenSize == IntSize.Zero) {
                                IntOffset(0, drift)
                            } else {
                                val gap = (6f * density.density).roundToInt()
                                val edge = (10f * density.density).roundToInt()
                                val maxX = (screenSize.width - cardSize.width - edge).coerceAtLeast(edge)
                                val x = (anchorRect.center.x - cardSize.width / 2f)
                                    .coerceIn(edge.toFloat(), maxX.toFloat()).roundToInt()
                                var y = (anchorRect.top - cardSize.height - gap).roundToInt()
                                if (y < edge) y = (anchorRect.bottom + gap).roundToInt()
                                y = y.coerceIn(edge, (screenSize.height - cardSize.height - edge).coerceAtLeast(edge))
                                IntOffset(x, y + drift)
                            }
                        }
                    } else {
                        Modifier.padding(
                            horizontal = 16.dp,
                            vertical = if (anchor == YeMenuAnchor.BottomCenter) 150.dp else 108.dp,
                        )
                    },
                )
                .alpha(enterV.coerceIn(0f, 1f))
                .scale((0.92f + 0.08f * enterV).coerceIn(0.9f, 1.04f))
                .clip(RoundedCornerShape(22.dp))
                .background(cs.surfaceContainer),
        ) {
            Row(
                Modifier.padding(horizontal = 6.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                actions.forEach { action ->
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    Row(
                        Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(
                                if (pressed) {
                                    if (action.destructive) cs.error.copy(alpha = 0.12f) else cs.primaryContainer
                                } else Color.Transparent,
                            )
                            .clickable(interactionSource = interaction, indication = null) {
                                action.onClick()
                                dismiss()
                            }
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Canvas(Modifier.size(16.dp)) {
                            val s = size.minDimension
                            drawRoundRect(
                                color = if (action.destructive) cs.error else cs.onSurfaceSecondary,
                                topLeft = Offset(s * 0.12f, s * 0.12f),
                                size = Size(s * 0.76f, s * 0.76f),
                                cornerRadius = CornerRadius(s * 0.16f),
                                style = androidx.compose.ui.graphics.drawscope.Stroke(width = s * 0.12f),
                            )
                        }
                        YeText(
                            action.label,
                            color = if (action.destructive) cs.error else cs.onSurface,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
