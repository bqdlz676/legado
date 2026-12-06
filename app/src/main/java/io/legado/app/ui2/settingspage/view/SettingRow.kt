package io.legado.app.ui2.settingspage.view

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.settingspage.state.SettingItem
import io.legado.app.ui2.settingspage.state.SettingKind
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 单条设置行：左侧主 / 副文案，右侧按 [SettingItem.kind] 四分派控件，无空分支。
 *
 * 状态与点击后果：
 *  - 控件当前值取自 [item]，行内不改草稿；任何交互都经 [onChange] 回传条目 id，
 *    取值、夹取、脏标记由上层草稿层处理。
 *  - Toggle 开关与 knob 位移动画、Slider 滑轨、Choice 弹层、Plain 只读文本，
 *    颜色全部取自 [LocalSkin.current]，不硬编码色值。
 */
@Composable
fun SettingRow(
    item: SettingItem,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = item.title,
                style = TextStyle(color = Color(spec.palette.textPrimary), fontSize = 15.sp),
            )
            if (item.subtitle.isNotEmpty()) {
                BasicText(
                    text = item.subtitle,
                    style = TextStyle(color = Color(spec.palette.textTertiary), fontSize = 12.sp),
                )
            }
        }
        when (val kind = item.kind) {
            is SettingKind.Toggle -> ToggleControl(on = kind.on, onClick = { onChange(item.id) })
            is SettingKind.Slider -> SliderControl(kind = kind, onChange = { onChange(item.id) })
            is SettingKind.Choice -> ChoiceControl(kind = kind, onChange = { onChange(item.id) })
            is SettingKind.Plain -> PlainValue(value = kind.value)
        }
    }
}

/** 自绘开关：轨道随态变色，knob 以弹簧位移动画在轨道两端滑动。 */
@Composable
private fun ToggleControl(on: Boolean, onClick: () -> Unit) {
    val spec = LocalSkin.current
    val density = LocalDensity.current
    val travelPx = with(density) { (TRACK_W - KNOB_DP - PAD_DP).dp.toPx() }
    val knobOffset by animateFloatAsState(
        targetValue = if (on) 1f else 0f,
        animationSpec = spring(
            stiffness = spec.motion.springStiffness,
            dampingRatio = spec.motion.springDamping,
        ),
        label = "setting-toggle-knob",
    )
    Box(
        Modifier
            .size(TRACK_W.dp, TRACK_H.dp)
            .background(
                color = if (on) Color(spec.palette.accent) else Color(spec.palette.paperSunken),
                shape = RoundedCornerShape(TRACK_H.dp / 2),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .padding(horizontal = PAD_DP.dp)
                .graphicsLayer { translationX = knobOffset * travelPx }
                .size(KNOB_DP.dp)
                .background(Color(spec.palette.gold1), CircleShape),
        )
    }
}

/** 自绘滑轨：底轨 + 已走段 + 端点圆点；点按 / 拖动均只回传 id，取值由上层解。 */
@Composable
private fun SliderControl(kind: SettingKind.Slider, onChange: () -> Unit) {
    val spec = LocalSkin.current
    val span = kind.max - kind.min
    val fraction = if (span > 0f) {
        ((kind.value - kind.min) / span).coerceIn(0f, 1f)
    } else {
        0f
    }
    Box(
        Modifier
            .height(24.dp)
            .fillMaxWidth(0.45f)
            .pointerInput(kind) {
                detectTapGestures(onTap = { onChange() })
            },
    ) {
        Canvas(Modifier.fillMaxWidth().height(24.dp)) {
            val centerY = size.height / 2f
            val railColor = Color(spec.palette.paperSunken)
            val accentColor = Color(spec.palette.accent)
            drawLine(
                color = railColor,
                start = Offset(0f, centerY),
                end = Offset(size.width, centerY),
                strokeWidth = RAIL_W,
            )
            if (fraction > 0f) {
                drawLine(
                    color = accentColor,
                    start = Offset(0f, centerY),
                    end = Offset(size.width * fraction, centerY),
                    strokeWidth = RAIL_W,
                )
            }
            drawCircle(
                color = Color(spec.palette.gold1),
                radius = KNOB_R,
                center = Offset(size.width * fraction, centerY),
            )
        }
    }
}

/** 选项弹层：点按展开候选列，选中项描金；选中后收起并回传条目 id。 */
@Composable
private fun ChoiceControl(kind: SettingKind.Choice, onChange: () -> Unit) {
    val spec = LocalSkin.current
    var expanded by remember { mutableStateOf(false) }
    val current = kind.options.getOrElse(kind.selected) { "" }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            Modifier
                .background(Color(spec.palette.paperSunken), RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .clickable { expanded = !expanded },
        ) {
            BasicText(
                text = current,
                style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 13.sp),
            )
        }
        if (expanded) {
            kind.options.forEachIndexed { index, option ->
                val selected = index == kind.selected
                Box(
                    Modifier
                        .background(
                            Color(spec.palette.surfaceOverlay),
                            RoundedCornerShape(8.dp),
                        )
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                        .clickable {
                            expanded = false
                            onChange()
                        },
                ) {
                    BasicText(
                        text = option,
                        style = TextStyle(
                            color = if (selected) Color(spec.palette.gold1)
                            else Color(spec.palette.textSecondary),
                            fontSize = 13.sp,
                        ),
                    )
                }
            }
        }
    }
}

/** 只读文本：不响应点击，值以副文案色展示。 */
@Composable
private fun PlainValue(value: String) {
    val spec = LocalSkin.current
    BasicText(
        text = value,
        style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 13.sp),
    )
}

private const val TRACK_W = 46
private const val TRACK_H = 26
private const val KNOB_DP = 20
private const val PAD_DP = 3
private const val RAIL_W = 6f
private const val KNOB_R = 8f
