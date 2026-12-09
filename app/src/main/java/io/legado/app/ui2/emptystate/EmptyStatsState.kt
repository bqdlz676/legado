package io.legado.app.ui2.emptystate

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin

/** 空统计：尚无阅读记录、记录未同步或所选区间无阅读分钟时出现；必须给一句成因说明与重新同步出口，不留空图。 */
@Composable
fun EmptyStatsState(
    modifier: Modifier = Modifier,
    reason: String = "还没开始读",
    description: String? = null,
    actionLabel: String? = "重新同步",
    onAction: (() -> Unit)? = null,
) {
    val skin = LocalSkin.current
    val palette = skin.palette

    // 入场规格复用 [StateBlockMotion]；reduced 时位移 / 时长归一为 0，瞬切不抛异常。
    val motion = StateBlockMotion.rememberSpec(reduced = skin.motion.reduced)
    val riseAnimated by animateFloatAsState(
        targetValue = motion.riseOffsetPx.toFloat(),
        animationSpec = StateBlockMotion.riseSpring(motion),
        label = "emptyStatsRise",
    )
    val alphaAnimated by animateFloatAsState(
        targetValue = 1f,
        animationSpec = StateBlockMotion.fadeIn(motion),
        label = "emptyStatsFade",
    )

    val resolvedReason = reason.ifBlank { "还没开始读" }
    val resolvedDescription = description ?: hintFor(resolvedReason)

    Column(
        modifier
            .fillMaxSize()
            .background(Color(palette.paperBase))
            .graphicsLayer(alpha = alphaAnimated, translationY = riseAnimated)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        StatsMedallion()

        BasicText(
            text = resolvedReason,
            style = TextStyle(
                color = Color(palette.textPrimary),
                fontFamily = FontFamily.Serif,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
            ),
        )

        if (resolvedDescription.isNotBlank()) {
            BasicText(
                text = resolvedDescription,
                style = TextStyle(
                    color = Color(palette.textSecondary),
                    fontFamily = FontFamily.Serif,
                    fontSize = 13.sp,
                ),
            )
        }

        if (!actionLabel.isNullOrBlank() && onAction != null) {
            ActionButton(label = actionLabel, onClick = onAction)
        }
    }
}

/** 热度格徽记：三列空白热度格 + 一格落定金点，表达「记录还没填进格子」。 */
@Composable
private fun StatsMedallion() {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .size(56.dp)
            .background(Color(palette.paperRaised), CircleShape)
            .border(1.dp, Color(palette.strokeStrong), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(28.dp)) {
            val cell = size.minDimension * 0.16f
            val gap = size.minDimension * 0.06f
            val cols = 3
            val rows = 3
            val startX = (size.width - (cols * cell + (cols - 1) * gap)) / 2f
            val startY = (size.height - (rows * cell + (rows - 1) * gap)) / 2f

            for (col in 0 until cols) {
                for (row in 0 until rows) {
                    val topLeft = Offset(startX + col * (cell + gap), startY + row * (cell + gap))
                    val isMarked = col == cols - 1 && row == 0
                    drawRect(
                        if (isMarked) Color(palette.gold1) else Color(palette.paperSunken),
                        topLeft = topLeft,
                        size = Size(cell, cell),
                    )
                }
            }
        }
    }
}

/** 描金动作键：浮起纸面 + 描金细边；回调由上层上抛。 */
@Composable
private fun ActionButton(label: String, onClick: () -> Unit) {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .background(Color(palette.paperRaised), CircleShape)
            .border(1.dp, Color(palette.gold1), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = Color(palette.textPrimary),
                fontFamily = FontFamily.Serif,
                fontSize = 14.sp,
            ),
        )
    }
}

/** 按成因给一句副提示；未匹配已知文案时给通用兜底。 */
private fun hintFor(reason: String): String = when {
    reason.contains("读") -> "翻开第一本书后，这里会记下你的阅读轨迹。"
    reason.contains("同步") -> "联网后会把本地记录合并到统计里。"
    reason.contains("区间") || reason.contains("时间段") -> "换个区间看看，或稍后再来。"
    else -> "记录整理好后会显示在这里。"
}
