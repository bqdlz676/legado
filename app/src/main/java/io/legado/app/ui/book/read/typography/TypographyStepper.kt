package io.legado.app.ui.book.read.typography

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens

/**
 * 排版面板 · 步进 / 循环 / 开关行件。
 *
 * 视觉口径与既有 `InkStyleSlider` 同族：绢帛底轨道、暖金强调、衬线标签、等宽数值；
 * 不挂 Material ripple，按压不另造动效。行内只做展示与回调，不读 / 写配置。
 *
 * - [TypoStepperRow]：整数步进项（字号 / 行距 / 段距 / 边距四边），两端到限时按钮禁用。
 * - [TypoCycleRow]：离散档位循环项（首行缩进 / 字体），左右切换上一档 / 下一档。
 * - [TypoToggleRow]：二态开关项（对齐：两端对齐 / 左对齐）。
 */

@Composable
internal fun TypoStepperRow(
    label: String,
    valueText: String,
    canDecrease: Boolean,
    canIncrease: Boolean,
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
            ),
            modifier = Modifier.weight(1f),
        )
        StepperButton(symbol = "−", enabled = canDecrease, onClick = onDecrement)
        BasicText(
            text = valueText,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 14.sp,
                fontFamily = FontFamily.SansSerif,
            ),
            modifier = Modifier.padding(horizontal = 10.dp),
        )
        StepperButton(symbol = "+", enabled = canIncrease, onClick = onIncrement)
    }
}

@Composable
internal fun TypoCycleRow(
    label: String,
    valueText: String,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
            ),
            modifier = Modifier.weight(1f),
        )
        StepperButton(symbol = "‹", enabled = true, onClick = onPrev)
        BasicText(
            text = valueText,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 14.sp,
                fontFamily = FontFamily.SansSerif,
            ),
            modifier = Modifier
                .padding(horizontal = 10.dp)
                .fillMaxWidth(0.42f),
            maxLines = 1,
        )
        StepperButton(symbol = "›", enabled = true, onClick = onNext)
    }
}

@Composable
internal fun TypoToggleRow(
    label: String,
    checked: Boolean,
    checkedLabel: String,
    uncheckedLabel: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 14.sp,
                fontFamily = FontFamily.Serif,
            ),
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(width = 88.dp, height = 32.dp)
                .background(ComponentTokens.bgSurface, RoundedCornerShape(50))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onToggle,
                ),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = if (checked) checkedLabel else uncheckedLabel,
                style = TextStyle(
                    color = if (checked) ComponentTokens.brandGold else ComponentTokens.textPrimary,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.SansSerif,
                ),
            )
        }
    }
}

/** 圆形步进按钮：暖金描边底 / 禁用降透明度；无 ripple。 */
@Composable
private fun StepperButton(
    symbol: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .alpha(if (enabled) 1f else ComponentTokens.disabledAlpha)
            .background(ComponentTokens.bgSurface, RoundedCornerShape(50))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = symbol,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontSize = 16.sp,
                fontFamily = FontFamily.SansSerif,
            ),
        )
    }
}
