package com.xiaoye.yeui

import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * YeUI 基础文字组件。直接基于原生文本绘制，统一读取 [YeTheme] 语义色。
 */
@Composable
fun YeText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color.Unspecified,
    fontSize: TextUnit = TextUnit.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = Int.MAX_VALUE,
    style: TextStyle = YeTheme.typography.body,
) {
    val resolvedColor = if (color == Color.Unspecified) YeTheme.colors.onSurface else color
    val resolvedStyle = style.copy(
        color = resolvedColor,
        fontSize = if (fontSize == TextUnit.Unspecified) style.fontSize else fontSize,
        fontWeight = fontWeight ?: style.fontWeight,
        textAlign = textAlign ?: style.textAlign,
    )
    BasicText(
        text = text,
        modifier = modifier,
        style = resolvedStyle,
        maxLines = maxLines,
    )
}

/** 小号标签文字。 */
@Composable
fun YeCaption(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = YeTheme.colors.onSurfaceSecondary,
) {
    YeText(text, modifier, color = color, fontSize = 12.sp, style = YeTheme.typography.caption)
}
