package com.xiaoye.yeui

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics

/** YeUI 内置导航图形，全部为原生路径绘制，不依赖外部图标资源。 */
enum class YeGlyph { Classroom, Assistant, Tasks, Profile }

/**
 * 自绘导航图标。支持纯色、笔刷与薄膜干涉色散错位三种模式；
 * 色散模式下先以光谱笔刷向左右微偏移叠画，再绘制主体描边。
 */
@Composable
fun YeNavIcon(
    glyph: YeGlyph,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    brush: Brush? = null,
    alpha: Float = 1f,
    chromatic: Boolean = false,
    contentDescription: String? = null,
) {
    Canvas(modifier.semantics { if (contentDescription != null) this.contentDescription = contentDescription }) {
        if (chromatic) {
            val shift = size.minDimension * 0.022f
            drawYeGlyph(
                glyph, size, color = null, brush = yeSpectralBrush(alpha = 0.55f * alpha),
                blendMode = BlendMode.Screen, shift = Offset(-shift, 0f),
            )
            drawYeGlyph(
                glyph, size, color = null, brush = yeSpectralBrush(alpha = 0.40f * alpha),
                blendMode = BlendMode.Screen, shift = Offset(shift, 0f),
            )
        }
        if (brush != null) {
            drawYeGlyph(glyph, size, color = null, brush = brush, blendMode = BlendMode.SrcOver)
        } else {
            drawYeGlyph(glyph, size, color = tint.copy(alpha = tint.alpha * alpha), brush = null)
        }
    }
}

/** 在任意 DrawScope 中直接绘制 YeUI 导航图形。 */
fun DrawScope.drawYeGlyph(
    glyph: YeGlyph,
    size: Size,
    color: Color? = null,
    brush: Brush? = null,
    blendMode: BlendMode = BlendMode.SrcOver,
    shift: Offset = Offset.Zero,
    strokeWidthFactor: Float? = null,
) {
    val s = size.minDimension
    val stroke = Stroke(width = s * (strokeWidthFactor ?: 0.16f), cap = androidx.compose.ui.graphics.StrokeCap.Round, join = StrokeJoin.Round)
    fun drawPath(p: Path, w: Float = stroke.width) {
        val st = Stroke(width = w, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = StrokeJoin.Round)
        if (color != null) drawPath(p, color = color, style = st, blendMode = blendMode)
        else if (brush != null) drawPath(p, brush = brush, style = st, blendMode = blendMode)
    }
    fun drawRect(tl: Offset, sz: Size, w: Float = stroke.width) {
        val st = Stroke(width = w, cap = androidx.compose.ui.graphics.StrokeCap.Round, join = StrokeJoin.Round)
        val o = tl + shift
        if (color != null) drawRect(color = color, topLeft = o, size = sz, style = st, blendMode = blendMode)
        else if (brush != null) drawRect(brush = brush, topLeft = o, size = sz, style = st, blendMode = blendMode)
    }
    fun drawLine(a: Offset, b: Offset, w: Float = stroke.width) {
        val st = Stroke(width = w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        if (color != null) drawLine(color = color, start = a + shift, end = b + shift, strokeWidth = st.width, cap = st.cap, blendMode = blendMode)
        else if (brush != null) drawLine(brush = brush, start = a + shift, end = b + shift, strokeWidth = st.width, cap = st.cap, blendMode = blendMode)
    }
    fun drawCircleAt(c: Offset, r: Float, w: Float = stroke.width, filled: Boolean = false) {
        if (color != null) {
            if (filled) drawCircle(color = color, radius = r, center = c + shift, blendMode = blendMode)
            else drawCircle(color = color, radius = r, center = c + shift, style = Stroke(width = w), blendMode = blendMode)
        } else if (brush != null) {
            if (filled) drawCircle(brush = brush, radius = r, center = c + shift, blendMode = blendMode)
            else drawCircle(brush = brush, radius = r, center = c + shift, style = Stroke(width = w), blendMode = blendMode)
        }
    }

    when (glyph) {
        YeGlyph.Classroom -> {
            val roof = Path().apply {
                moveTo(s * 0.50f + shift.x, s * 0.10f + shift.y)
                lineTo(s * 0.08f + shift.x, s * 0.46f + shift.y)
                lineTo(s * 0.92f + shift.x, s * 0.46f + shift.y)
                close()
            }
            drawPath(roof)
            drawRect(Offset(s * 0.24f, s * 0.46f), Size(s * 0.52f, s * 0.44f))
        }

        YeGlyph.Assistant -> {
            val glow = s * (strokeWidthFactor ?: 0.11f)
            val shoulders = Path().apply {
                moveTo(s * 0.02f + shift.x, s * 0.85f + shift.y)
                cubicTo(s * 0.05f + shift.x, s * 0.70f + shift.y, s * 0.15f + shift.x, s * 0.625f + shift.y, s * 0.24f + shift.x, s * 0.645f + shift.y)
                cubicTo(s * 0.35f + shift.x, s * 0.67f + shift.y, s * 0.43f + shift.x, s * 0.74f + shift.y, s * 0.48f + shift.x, s * 0.80f + shift.y)
            }
            drawRect(Offset(s * 0.36f, s * 0.05f), Size(s * 0.59f, s * 0.55f), glow)
            drawLine(Offset(s * 0.55f, s * 0.30f), Offset(s * 0.83f, s * 0.30f), glow)
            drawCircleAt(Offset(s * 0.23f, s * 0.44f), s * 0.115f, glow)
            drawPath(shoulders, glow)
            drawLine(Offset(s * 0.46f, s * 0.79f), Offset(s * 0.585f, s * 0.565f), glow)
        }

        YeGlyph.Tasks -> {
            val glow = s * (strokeWidthFactor ?: 0.12f)
            val check = Path().apply {
                moveTo(s * 0.25f + shift.x, s * 0.375f + shift.y)
                lineTo(s * 0.335f + shift.x, s * 0.46f + shift.y)
                lineTo(s * 0.50f + shift.x, s * 0.30f + shift.y)
            }
            drawRect(Offset(s * 0.10f, s * 0.10f), Size(s * 0.80f, s * 0.80f), glow)
            drawPath(check, glow)
            drawLine(Offset(s * 0.585f, s * 0.36f), Offset(s * 0.755f, s * 0.36f), glow)
            drawLine(Offset(s * 0.585f, s * 0.60f), Offset(s * 0.755f, s * 0.60f), glow)
            drawCircleAt(Offset(s * 0.335f, s * 0.655f), s * 0.075f, glow)
        }

        YeGlyph.Profile -> {
            drawCircleAt(Offset(s * 0.50f, s * 0.36f), s * 0.17f)
            val arcPath = Path().apply {
                moveTo(s * 0.22f + shift.x, s * 0.50f + shift.y)
                cubicTo(s * 0.22f + shift.x, s * 0.78f + shift.y, s * 0.78f + shift.x, s * 0.78f + shift.y, s * 0.78f + shift.x, s * 0.50f + shift.y)
            }
            drawPath(arcPath)
        }
    }
}
