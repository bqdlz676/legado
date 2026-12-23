package io.legado.app.ui.book.read.typography

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.contract.ComponentSystemParams

/**
 * 排版面板行件：[TypoSliderRow] 连续滑杆（支持负区间）、[TypoCycleRow] 循环档位、
 * [TypoToggleRow] 二态开关。行内只展示与回调，不读写配置；命中区统一外扩到
 * [ComponentSystemParams.MIN_TOUCH_TARGET_DP]，视觉与 InkStyleSlider 同族、无 ripple。
 */

/** 滑杆行：标题 + 等宽现值 + 自绘轨道，拖动 / 点按定位，取值由调用方夹紧。 */
@Composable
internal fun TypoSliderRow(
    label: String,
    valueText: String,
    min: Int,
    max: Int,
    value: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val range = (max - min).coerceAtLeast(1)
    val fraction = ((value - min).toFloat() / range).coerceIn(0f, 1f)
    var trackWidth by remember { mutableIntStateOf(0) }
    val thumbStartDp = with(LocalDensity.current) {
        (fraction * trackWidth).toInt().coerceAtLeast(0).toDp()
    }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            BasicText(label, style = rowLabelStyle, modifier = Modifier.weight(1f))
            BasicText(valueText, style = rowValueStyle)
        }
        Box(
            Modifier.fillMaxWidth()
                .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
                .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                .onSizeChanged { trackWidth = it.width }
                .pointerInput(min, max) {
                    detectTapGestures { offset ->
                        if (trackWidth > 0) onValueChange(min + progressOf(offset.x, trackWidth, range))
                    }
                }
                .pointerInput(min, max) {
                    detectHorizontalDragGestures { change, _ ->
                        if (trackWidth > 0) onValueChange(min + progressOf(change.position.x, trackWidth, range))
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(ComponentTokens.bgSurface))
            Box(Modifier.fillMaxWidth(fraction).height(4.dp).clip(RoundedCornerShape(2.dp)).background(ComponentTokens.brandGold))
            Box(
                Modifier.padding(start = thumbStartDp).size(20.dp)
                    .clip(RoundedCornerShape(10.dp)).background(ComponentTokens.brandGold)
                    .border(ComponentTokens.borderWidth, ComponentTokens.colorDivider, RoundedCornerShape(10.dp)),
            )
        }
    }
}

/** 循环档位行：左右切档按钮命中区外扩到触控下限。 */
@Composable
internal fun TypoCycleRow(
    label: String,
    valueText: String,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(label, style = rowLabelStyle, modifier = Modifier.weight(1f))
        CycleButton("‹", onPrev)
        BasicText(
            valueText, style = rowValueStyle,
            modifier = Modifier.padding(horizontal = 10.dp).fillMaxWidth(0.42f), maxLines = 1,
        )
        CycleButton("›", onNext)
    }
}

/** 二态开关行：绢帛胶囊底，选中填暖金；整行命中区外扩到触控下限。 */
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
        modifier = modifier.fillMaxWidth().heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(label, style = rowLabelStyle, modifier = Modifier.weight(1f))
        Box(
            modifier = Modifier.size(width = 88.dp, height = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
                .clip(RoundedCornerShape(50)).background(ComponentTokens.bgSurface)
                .clickable(remember { MutableInteractionSource() }, null, onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                if (checked) checkedLabel else uncheckedLabel,
                style = TextStyle(
                    color = if (checked) ComponentTokens.brandGold else ComponentTokens.textPrimary,
                    fontSize = 13.sp, fontFamily = InkFonts.composeSansFamily,
                ),
            )
        }
    }
}

@Composable
private fun CycleButton(symbol: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp).clip(RoundedCornerShape(50))
            .background(ComponentTokens.bgSurface)
            .clickable(remember { MutableInteractionSource() }, null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(symbol, style = rowValueStyle)
    }
}

private fun progressOf(x: Float, trackWidth: Int, range: Int): Int =
    (x / trackWidth.toFloat() * range).toInt().coerceIn(0, range)

/** 口径说明行：次级色小字提示，用于面板条目下方补充字号 / 缩放口径，不承接触控。 */
@Composable
internal fun TypoNoteRow(
    text: String,
    modifier: Modifier = Modifier,
) {
    BasicText(
        text,
        style = rowNoteStyle,
        modifier = modifier.fillMaxWidth().padding(horizontal = 2.dp),
    )
}

private val rowLabelStyle: TextStyle = TextStyle(
    color = ComponentTokens.textSecondary, fontSize = 14.sp, fontFamily = InkFonts.composeFamily,
)

private val rowNoteStyle: TextStyle = TextStyle(
    color = ComponentTokens.textSecondary, fontSize = 12.sp, fontFamily = InkFonts.composeFamily,
)

private val rowValueStyle: TextStyle = TextStyle(
    color = ComponentTokens.textPrimary, fontSize = 14.sp, fontFamily = InkFonts.composeSansFamily,
)
