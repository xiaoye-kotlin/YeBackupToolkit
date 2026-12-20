package com.xiaoye.yeui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 统一页面内容边距与底部导航留白。 */
val YePagePadding = PaddingValues(horizontal = 12.dp)
val YeNavClearance = 124.dp

/** 卡片配色：默认白底 + 品牌浅蓝按压态。 */
data class YeCardColors(
    val color: Color,
    val contentColor: Color,
    val pressedColor: Color,
)

@Composable
fun yeCardColors(
    color: Color = YeTheme.colors.surfaceContainer,
    contentColor: Color = YeTheme.colors.onSurface,
    pressedColor: Color = YeTheme.colors.primaryContainer,
): YeCardColors = YeCardColors(color, contentColor, pressedColor)

/** 分组圆角卡：内部行之间无缝，形成整组卡片。 */
@Composable
fun YeCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 16.dp,
    colors: YeCardColors = yeCardColors(),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(cornerRadius)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.color)
            .then(if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick) else Modifier)
            .padding(vertical = 4.dp),
        content = content,
    )
}

/** 分组小标题。 */
@Composable
fun YeSectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = YeTheme.colors.onSurfaceSecondary,
) {
    YeText(
        text,
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        color = color,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
    )
}

/** 子页顶栏：透明背景，露出页面底色与身后的液态玻璃采样层。 */
@Composable
fun YeTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    actions: @Composable RowScope.() -> Unit = {},
    haptic: (YeHapticKind) -> Unit = {},
) {
    val cs = YeTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .clickable { haptic(YeHapticKind.Tick); onBack() },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(20.dp)) {
                    val s = size.minDimension
                    drawLine(
                        color = cs.onSurface,
                        start = Offset(s * 0.75f, s * 0.18f),
                        end = Offset(s * 0.28f, s * 0.5f),
                        strokeWidth = s * 0.11f,
                        cap = StrokeCap.Round,
                    )
                    drawLine(
                        color = cs.onSurface,
                        start = Offset(s * 0.28f, s * 0.5f),
                        end = Offset(s * 0.75f, s * 0.82f),
                        strokeWidth = s * 0.11f,
                        cap = StrokeCap.Round,
                    )
                }
            }
        } else {
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            YeText(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (subtitle.isNotEmpty()) YeCaption(subtitle)
        }
        Row(verticalAlignment = Alignment.CenterVertically, content = actions)
    }
}

/** 状态小胶囊。 */
@Composable
fun YeTag(
    text: String,
    color: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier.clip(RoundedCornerShape(50)).background(color),
        contentAlignment = Alignment.Center,
    ) {
        YeText(
            text,
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            maxLines = 1,
        )
    }
}

/** 按钮视觉风格。 */
enum class YeButtonStyle { Primary, Secondary, Ghost, Danger, DangerGhost }

@Composable
private fun yeButtonPalette(style: YeButtonStyle, hovered: Boolean, pressed: Boolean, enabled: Boolean): Pair<Color, Color> {
    val cs = YeTheme.colors
    val (bg, fg) = when (style) {
        YeButtonStyle.Primary -> cs.primary to cs.onPrimary
        YeButtonStyle.Danger -> cs.error to cs.onError
        YeButtonStyle.Secondary -> cs.primary.copy(alpha = 0.09f) to cs.primary
        YeButtonStyle.Ghost -> Color.Transparent to cs.primary
        YeButtonStyle.DangerGhost -> Color.Transparent to cs.error
    }
    val hoverBg = when (style) {
        YeButtonStyle.Primary -> cs.primary.copy(alpha = 0.88f)
        YeButtonStyle.Danger -> cs.error.copy(alpha = 0.88f)
        YeButtonStyle.Secondary -> cs.primary.copy(alpha = 0.15f)
        YeButtonStyle.Ghost -> cs.primary.copy(alpha = 0.08f)
        YeButtonStyle.DangerGhost -> cs.error.copy(alpha = 0.08f)
    }
    val pressBg = when (style) {
        YeButtonStyle.Primary -> cs.primary.copy(alpha = 0.76f)
        YeButtonStyle.Danger -> cs.error.copy(alpha = 0.76f)
        YeButtonStyle.Secondary -> cs.primary.copy(alpha = 0.20f)
        YeButtonStyle.Ghost -> cs.primary.copy(alpha = 0.13f)
        YeButtonStyle.DangerGhost -> cs.error.copy(alpha = 0.13f)
    }
    if (!enabled) {
        val disabledBg = if (bg == Color.Transparent) bg else cs.onSurface.copy(alpha = 0.07f)
        return disabledBg to cs.onSurface.copy(alpha = 0.32f)
    }
    return when {
        pressed -> pressBg to fg
        hovered -> hoverBg to fg
        else -> bg to fg
    }
}

/** 弹性按钮容器：悬停变色 + 按压回弹。 */
@Composable
fun YeButtonBase(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: YeButtonStyle = YeButtonStyle.Primary,
    enabled: Boolean = true,
    compact: Boolean = false,
    haptic: (YeHapticKind) -> Unit = {},
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = rememberYeInteraction()
    val (bgTarget, fgTarget) = yeButtonPalette(style, interaction.hovered, interaction.pressed, enabled)
    val bg by animateColorAsState(bgTarget, tween(140), label = "yeBtnBg")
    val fg by animateColorAsState(fgTarget, tween(140), label = "yeBtnFg")
    val shape = RoundedCornerShape(if (compact) 10.dp else 12.dp)
    Row(
        modifier
            .yePressScale(interaction.pressed && enabled)
            .heightIn(min = if (compact) 32.dp else 40.dp)
            .clip(shape)
            .background(bg)
            .hoverable(interaction.source, enabled)
            .clickable(interactionSource = interaction.source, indication = null, enabled = enabled) {
                haptic(YeHapticKind.Light)
                onClick()
            }
            .padding(PaddingValues(horizontal = if (compact) 10.dp else 16.dp, vertical = if (compact) 5.dp else 8.dp)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
        content = content,
    )
}

/** 文字按钮。 */
@Composable
fun YeButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: YeButtonStyle = YeButtonStyle.Primary,
    enabled: Boolean = true,
    compact: Boolean = false,
    loading: Boolean = false,
    haptic: (YeHapticKind) -> Unit = {},
) {
    val (_, fg) = yeButtonPalette(style, false, false, enabled && !loading)
    YeButtonBase(onClick, modifier, style, enabled && !loading, compact, haptic) {
        if (loading) {
            YeSpinner(Modifier.size(16.dp), color = fg)
            Spacer(Modifier.width(8.dp))
        }
        YeText(
            text,
            color = fg,
            fontSize = if (compact) 13.sp else 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
        )
    }
}

/** 加载中占位（自绘无限旋转弧）。 */
@Composable
fun YeSpinner(
    modifier: Modifier = Modifier,
    color: Color = YeTheme.colors.primary,
    text: String? = null,
) {
    if (text != null) {
        Column(
            modifier.fillMaxWidth().padding(vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            YeSpinner(Modifier.size(28.dp), color)
            YeCaption(text)
        }
        return
    }
    val transition = rememberInfiniteTransition(label = "yeSpinner")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "yeSpinnerAngle",
    )
    Canvas(modifier.rotate(angle)) {
        val s = size.minDimension
        drawArc(
            color = color,
            startAngle = 0f,
            sweepAngle = 260f,
            useCenter = false,
            topLeft = Offset(0f, 0f),
            size = Size(s, s),
            style = Stroke(width = s * 0.11f, cap = StrokeCap.Round),
        )
    }
}

/** 空态占位。 */
@Composable
fun YeEmpty(text: String, modifier: Modifier = Modifier) {
    YeCard(modifier) {
        Box(
            Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            YeText(
                text,
                color = YeTheme.colors.onSurfaceVariantSummary,
                fontSize = 13.5.sp,
                textAlign = TextAlign.Center,
            )
        }
    }
}

/** 弹性开关。 */
@Composable
fun YeSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val cs = YeTheme.colors
    val p by animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        spring(dampingRatio = 0.5f, stiffness = 500f, visibilityThreshold = 0.0005f),
        label = "yeSwitch",
    )
    val track = if (checked) cs.primary else cs.outline
    Canvas(
        modifier
            .size(46.dp, 28.dp)
            .clip(RoundedCornerShape(14.dp))
            .then(if (enabled) Modifier.clickable { onCheckedChange(!checked) } else Modifier),
    ) {
        val w = size.width
        val h = size.height
        drawRoundRect(
            color = track,
            topLeft = Offset.Zero,
            size = Size(w, h),
            cornerRadius = CornerRadius(h / 2f),
        )
        val r = h * 0.40f
        val cx = r + (w - r * 2f) * p
        drawCircle(color = Color.White, radius = r, center = Offset(cx, h / 2f))
    }
}

/** 单行/多行输入框。 */
@Composable
fun YeTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String = "",
    singleLine: Boolean = true,
    enabled: Boolean = true,
    password: Boolean = false,
) {
    val cs = YeTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(cs.surfaceContainer)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            enabled = enabled,
            singleLine = singleLine,
            visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
            textStyle = androidx.compose.ui.text.TextStyle(
                color = cs.onSurface,
                fontSize = 14.sp,
            ),
            modifier = Modifier.weight(1f),
            decorationBox = { inner ->
                Box {
                    if (value.isEmpty() && label.isNotEmpty()) {
                        YeText(label, color = cs.onSurfaceVariantSummary, fontSize = 14.sp)
                    }
                    inner()
                }
            },
        )
    }
}
