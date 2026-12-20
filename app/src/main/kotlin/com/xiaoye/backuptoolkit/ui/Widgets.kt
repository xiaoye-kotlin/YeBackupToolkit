package com.xiaoye.backuptoolkit.ui

import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.xiaoye.yeui.YeCaption
import com.xiaoye.yeui.YeSwitch
import com.xiaoye.yeui.YeText
import com.xiaoye.yeui.YeTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

private class AndroidDrawablePainter(private val drawable: Drawable) : Painter() {
    override val intrinsicSize = androidx.compose.ui.geometry.Size(
        drawable.intrinsicWidth.toFloat().coerceAtLeast(1f),
        drawable.intrinsicHeight.toFloat().coerceAtLeast(1f),
    )
    override fun DrawScope.onDraw() {
        drawIntoCanvas { canvas ->
            drawable.setBounds(0, 0, size.width.roundToInt(), size.height.roundToInt())
            drawable.draw(canvas.nativeCanvas)
        }
    }
}

@Composable
fun AppIcon(drawable: Drawable?, label: String, size: Dp = 40.dp) {
    val cs = YeTheme.colors
    if (drawable == null) {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(10.dp)).background(cs.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            YeText(label.take(1).uppercase(), color = cs.primary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        }
    } else {
        val painter = remember(drawable) { AndroidDrawablePainter(drawable) }
        Image(
            painter = painter, contentDescription = null,
            modifier = Modifier.size(size).clip(RoundedCornerShape(10.dp)),
        )
    }
}

@Composable
fun CheckMark(checked: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val cs = YeTheme.colors
    val bg by animateColorAsState(if (checked) cs.primary else Color.Transparent, label = "checkBg")
    val border by animateColorAsState(if (checked) cs.primary else cs.outline, label = "checkBorder")
    val scale = springFloat(if (checked) 1.08f else 1f, damping = 0.42f, stiffness = 460f)
    Box(
        modifier
            .size(22.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .border(1.5.dp, border, RoundedCornerShape(6.dp))
            .bouncyClick(scale = 0.86f, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) YeText("✓", color = cs.onPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SwitchRow(title: String, desc: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            YeText(title, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            if (desc.isNotBlank()) YeCaption(desc)
        }
        Spacer(Modifier.width(10.dp))
        YeSwitch(checked, onChecked)
    }
}

fun fmtSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "%.1f KB".format(bytes / 1024.0)
    bytes < 1024L * 1024 * 1024 -> "%.1f MB".format(bytes / (1024.0 * 1024))
    else -> "%.2f GB".format(bytes / (1024.0 * 1024 * 1024))
}

fun formatTime(ts: Long): String = if (ts <= 0) "从未备份" else
    SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(ts))

fun formatFullTime(ts: Long): String = if (ts <= 0) "-" else
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date(ts))
