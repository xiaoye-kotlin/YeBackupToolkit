package com.xiaoye.yeui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * YeUI 标志性图形：大半圆（270°，缺口朝正下方）包着中央的勾 / 叉。
 *
 * 出场动效：先 400ms 扫出大半圆，提笔呼吸 70ms，再 240ms 一笔写出中央符号，
 * 像有人用笔当场画出来。勾合成为单条 Path，用 PathMeasure 按进度截取后一次绘制，
 * 拐角由 Round join 一笔带过，不产生接缝。
 */
@Composable
fun YeCheckMark(
    size: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    cross: Boolean = false,
    animateEntry: Boolean = true,
) {
    val arcP = remember { Animatable(if (animateEntry) 0f else 1f) }
    val markP = remember { Animatable(if (animateEntry) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (!animateEntry) return@LaunchedEffect
        arcP.animateTo(1f, tween(durationMillis = 400, easing = FastOutSlowInEasing))
        delay(70)
        markP.animateTo(1f, tween(durationMillis = 240, easing = LinearOutSlowInEasing))
    }
    Canvas(modifier.size(size)) {
        val s = this.size.width
        val sw = s * 0.072f
        val inset = sw / 2f
        val c = color.copy(alpha = alpha)
        drawArc(
            color = c,
            startAngle = 135f,
            sweepAngle = 270f * arcP.value,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(s - sw, s - sw),
            style = Stroke(width = sw, cap = StrokeCap.Round),
        )
        val t = markP.value
        if (t <= 0f) return@Canvas
        val mw = sw * 1.25f
        val style = Stroke(width = mw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (cross) {
            fun stroke(ax: Float, ay: Float, bx: Float, by: Float, prog: Float) {
                val p = prog.coerceIn(0f, 1f)
                if (p <= 0f) return
                val path = Path().apply { moveTo(ax, ay); lineTo(bx, by) }
                val measure = PathMeasure().apply { setPath(path, false) }
                val seg = Path()
                if (measure.getSegment(0f, measure.length * p, seg, true)) {
                    drawPath(seg, c, style = style)
                }
            }
            stroke(s * 0.35f, s * 0.35f, s * 0.65f, s * 0.65f, t * 2f)
            stroke(s * 0.65f, s * 0.35f, s * 0.35f, s * 0.65f, (t - 0.5f) * 2f)
        } else {
            val path = Path().apply {
                moveTo(s * 0.31f, s * 0.50f)
                lineTo(s * 0.44f, s * 0.63f)
                lineTo(s * 0.69f, s * 0.37f)
            }
            val measure = PathMeasure().apply { setPath(path, false) }
            val seg = Path()
            if (measure.getSegment(0f, measure.length * t.coerceIn(0f, 1f), seg, true)) {
                drawPath(seg, c, style = style)
            }
        }
    }
}

/** 警示感叹号水印：同款大半圆弧 + 中央「!」，描绘时序与 [YeCheckMark] 完全一致。 */
@Composable
fun YeExclaimMark(
    size: Dp,
    color: Color,
    modifier: Modifier = Modifier,
    alpha: Float = 1f,
    animateEntry: Boolean = true,
) {
    val arcP = remember { Animatable(if (animateEntry) 0f else 1f) }
    val markP = remember { Animatable(if (animateEntry) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (!animateEntry) return@LaunchedEffect
        arcP.animateTo(1f, tween(durationMillis = 400, easing = FastOutSlowInEasing))
        delay(70)
        markP.animateTo(1f, tween(durationMillis = 240, easing = LinearOutSlowInEasing))
    }
    Canvas(modifier.size(size)) {
        val s = this.size.width
        val sw = s * 0.072f
        val inset = sw / 2f
        val c = color.copy(alpha = alpha)
        drawArc(
            color = c,
            startAngle = 135f,
            sweepAngle = 270f * arcP.value,
            useCenter = false,
            topLeft = Offset(inset, inset),
            size = Size(s - sw, s - sw),
            style = Stroke(width = sw, cap = StrokeCap.Round),
        )
        val t = markP.value
        if (t <= 0f) return@Canvas
        val cx = s * 0.5f
        val mw = sw * 1.35f
        val style = Stroke(width = mw, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val barP = (t / 0.55f).coerceIn(0f, 1f)
        if (barP > 0f) {
            val bar = Path().apply { moveTo(cx, s * 0.30f); lineTo(cx, s * 0.56f) }
            val measure = PathMeasure().apply { setPath(bar, false) }
            val seg = Path()
            if (measure.getSegment(0f, measure.length * barP, seg, true)) drawPath(seg, c, style = style)
        }
        val dotP = ((t - 0.55f) / 0.45f).coerceIn(0f, 1f)
        if (dotP > 0f) {
            drawCircle(color = c, radius = sw * 0.80f * dotP, center = Offset(cx, s * 0.70f))
        }
    }
}
