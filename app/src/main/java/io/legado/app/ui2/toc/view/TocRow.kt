package io.legado.app.ui2.toc.view

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.toc.state.ChapterNode

/**
 * 目录单行：标题单行省略、字数右对齐；当前章染描金色并在左侧画暖金竖条。
 * 点击经 spring 按压（轻微缩放回弹）后回调 [onClick]，由上层跳转对应章节。
 * 卷头加大字号、加深墨色；普通章行为常规字号。颜色全部取自当前皮肤色板，不硬编码。
 */
@Composable
fun TocRow(
    node: ChapterNode,
    isCurrent: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(
            stiffness = spec.motion.springStiffness,
            dampingRatio = spec.motion.springDamping,
        ),
        label = "toc-row-press",
    )

    val titleColor = when {
        isCurrent -> Color(spec.palette.gold1)
        node.isVolume -> Color(spec.palette.ink1)
        else -> Color(spec.palette.textPrimary)
    }

    Row(
        modifier = modifier
            .background(Color(spec.palette.paperRaised), RoundedCornerShape(8.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .graphicsLayer(scaleX = scale, scaleY = scale),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (isCurrent) {
            Canvas(Modifier.size(width = 3.dp, height = 20.dp)) {
                drawRect(Color(spec.palette.gold1))
            }
            Spacer(Modifier.width(10.dp))
        }
        BasicText(
            text = node.title,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = titleColor,
                fontSize = if (node.isVolume) 18.sp else 15.sp,
                fontWeight = if (node.isVolume) FontWeight.SemiBold else FontWeight.Normal,
            ),
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        BasicText(
            text = if (node.charCount > 0) "${node.charCount} 字" else "",
            style = TextStyle(
                color = Color(spec.palette.textTertiary),
                fontSize = 12.sp,
            ),
        )
    }
}
