package com.xiaoye.backuptoolkit.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import com.xiaoye.yeui.YeSpring
import com.xiaoye.yeui.rememberYeEnterProgress
import com.xiaoye.yeui.yeRiseEnter

/** Telegram 风格按压回弹：按下缩小，松手带低阻尼过冲弹回。 */
fun Modifier.bouncyClick(
    enabled: Boolean = true,
    scale: Float = 0.90f,
    onClick: () -> Unit,
): Modifier = composed {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val s by animateFloatAsState(
        targetValue = if (pressed && enabled) scale else 1f,
        animationSpec = spring(dampingRatio = 0.30f, stiffness = 620f, visibilityThreshold = 0.0005f),
        label = "bouncyPress",
    )
    this
        .graphicsLayer { scaleX = s; scaleY = s }
        .clickable(enabled = enabled, interactionSource = interaction, indication = null) { onClick() }
}

/** 列表项错峰入场：上浮 + 淡入 + 轻微回弹。 */
@Composable
fun Modifier.bouncyEnter(index: Int, travel: Float = 18f): Modifier {
    val p = rememberYeEnterProgress(index = index, baseDelayMs = 20L, stepMs = 30L, maxDelayMs = 320L)
    return this.yeRiseEnter(p, travelDp = travel)
}

/** 数字/进度弹簧插值。 */
@Composable
fun springFloat(target: Float, damping: Float = 0.55f, stiffness: Float = 360f): Float =
    animateFloatAsState(
        targetValue = target,
        animationSpec = spring(dampingRatio = damping, stiffness = stiffness, visibilityThreshold = 0.0005f),
        label = "springFloat",
    ).value
