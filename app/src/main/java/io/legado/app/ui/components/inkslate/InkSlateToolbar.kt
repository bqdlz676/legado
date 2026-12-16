package io.legado.app.ui.components.inkslate

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.rememberInkGesture
import io.legado.app.ui.components.inkslate.contract.InkDerivedColors
import io.legado.app.ui.components.inkslate.contract.InkPalette
import io.legado.app.ui2.typo.typeface.TypographyTokens

/**
 * U7 画板工具栏（切片-12 §8.2）。
 *
 * 顶部一行：画笔 · 直线 · 箭头 · 矩形 · 圆形 · 文字 · 橡皮，全部露出，无「⋯ 更多」；
 * 底部一行：六色圆点 · 线宽 · 撤销 · 重做 · 图层 · 导出，全部露出。
 * 反馈走墨触手势（无 Material ripple），颜色只走 token / [InkPalette]。
 */

private val ToolLabel: Map<InkTool, String> = mapOf(
    InkTool.BRUSH to "画笔",
    InkTool.LINE to "直线",
    InkTool.ARROW to "箭头",
    InkTool.RECT to "矩形",
    InkTool.CIRCLE to "圆形",
    InkTool.TEXT to "文字",
    InkTool.ERASER to "橡皮",
)

/** 线宽三档预设（dp 当量），在 [InkSlatePalette.WIDTH_MIN, WIDTH_MAX] 内。 */
private val widthPresets: List<Float> = listOf(2f, 4f, 8f)

@Composable
fun InkSlateTopBar(
    state: InkSlateState,
    onState: (InkSlateState) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 顶栏七件画笔/图形/文字/橡皮（切片-12 §8.2 顶行口径）；图标取 PaintToolIcons 逐枚映射。
        InkTool.entries.forEach { tool ->
            val selected = state.tool == tool
            val gesture = rememberInkGesture(enabled = true) {
                onState(state.selectTool(tool))
            }
            val iconRes = PaintToolIcons.iconFor(tool)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .then(gesture.gestureModifier),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Image(
                        painter = painterResource(iconRes),
                        // 图标随选中态取金饰 / 次级墨色，与文字同一档位，不另立色值。
                        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(
                            if (selected) ComponentTokens.brandGold
                            else ComponentTokens.textSecondary
                        ),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    androidx.compose.foundation.text.BasicText(
                        text = ToolLabel[tool] ?: "",
                        style = TextStyle(
                            color = if (selected) ComponentTokens.brandGold
                            else ComponentTokens.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                        ),
                    )
                }
                if (selected) {
                    Canvas(
                        Modifier
                            .size(width = 20.dp, height = 2.dp)
                            .align(Alignment.BottomCenter),
                    ) {
                        drawLine(
                            color = ComponentTokens.brandGold,
                            start = Offset(0f, size.height / 2f),
                            end = Offset(size.width, size.height / 2f),
                            strokeWidth = 2.dp.toPx(),
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun InkSlateBottomBar(
    state: InkSlateState,
    onState: (InkSlateState) -> Unit,
    modifier: Modifier = Modifier,
    onExport: () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 六色圆点：体系色六枚（切片-24 SYSTEM_COLORS）接在预设色选择处——色条即选色槽，
        // 图标内嵌规格原色，preset ↔ 图标的对应由 SystemColorIcons 单测逐项钉死，不许错配。
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            InkPalette.bar.forEach { preset ->
                val presetColor = InkDerivedColors.resolvedColor(preset)
                val selected = state.color == presetColor
                val gesture = rememberInkGesture(enabled = true) {
                    onState(state.selectColor(preset))
                }
                Box(
                    Modifier
                        .size(if (selected) 22.dp else 18.dp)
                        .then(gesture.gestureModifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(SystemColorIcons.iconFor(preset)),
                        // 体系色图标自带规格原色与外圈环，不 tint，避免覆盖图标色值。
                        contentDescription = null,
                        modifier = Modifier.size(if (selected) 22.dp else 18.dp),
                    )
                }
            }
        }

        // 线宽三档
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            widthPresets.forEach { w ->
                val selected = kotlin.math.abs(state.width - w) < 0.01f
                val gesture = rememberInkGesture(enabled = true) {
                    onState(state.setWidth(w))
                }
                Box(
                    Modifier
                        .size(24.dp)
                        .then(gesture.gestureModifier),
                    contentAlignment = Alignment.Center,
                ) {
                    Canvas(Modifier.size(width = 16.dp, height = 2.dp * w)) {
                        drawLine(
                            color = if (selected) ComponentTokens.brandGold
                            else ComponentTokens.textSecondary,
                            start = Offset(0f, size.height / 2f),
                            end = Offset(size.width, size.height / 2f),
                            strokeWidth = w.dp.toPx(),
                            cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        )
                    }
                }
            }
        }

        // 撤销 / 重做（不可用时压透明度兜底，不隐藏入口）；图标取画板工具映射的 undo/redo。
        BarAction(
            label = "撤销",
            enabled = state.canUndo,
            iconRes = PaintToolIcons.undo,
            onClick = { onState(state.undo()) },
        )
        BarAction(
            label = "重做",
            enabled = state.canRedo,
            iconRes = PaintToolIcons.redo,
            onClick = { onState(state.redo()) },
        )

        // 图层切换：62 枚登记表内无图层图标（ic_paint_layers 未纳入本轮登记），回落纯文字。
        BarAction(
            label = if (state.layer == InkLayer.INK) "墨迹层" else "底图层",
            enabled = true,
            iconRes = null,
            onClick = {
                val next = if (state.layer == InkLayer.INK) InkLayer.BASE else InkLayer.INK
                onState(state.setLayer(next))
            },
        )

        // 导出（PNG/SVG 由宿主层落盘，这里只发回调）；图标取画板导出件。
        BarAction(
            label = "导出",
            enabled = true,
            iconRes = PaintToolIcons.export,
            onClick = onExport,
        )
    }
}

@Composable
private fun BarAction(
    label: String,
    enabled: Boolean,
    iconRes: Int?,
    onClick: () -> Unit,
) {
    val gesture = rememberInkGesture(enabled = enabled, onClick = onClick)
    Box(
        Modifier
            .size(44.dp)
            .then(gesture.gestureModifier),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (iconRes != null) {
                Image(
                    painter = painterResource(iconRes),
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(
                        if (enabled) ComponentTokens.textPrimary
                        else ComponentTokens.textTertiary
                    ),
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
            }
            androidx.compose.foundation.text.BasicText(
                text = label,
                style = TextStyle(
                    color = if (enabled) ComponentTokens.textPrimary
                    else ComponentTokens.textTertiary,
                    fontSize = 12.sp,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                ),
            )
        }
    }
}
