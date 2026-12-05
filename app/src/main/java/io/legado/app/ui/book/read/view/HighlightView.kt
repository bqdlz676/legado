package io.legado.app.ui.book.read.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.legado.app.R
import io.legado.app.ui.book.read.host.HighlightHost2Action
import io.legado.app.ui.book.read.host.HighlightHost2State
import io.legado.app.ui.book.read.host.HighlightStyle2

/**
 * FU-260 五种高亮样式渲染层（簪毫 / 朱砂 / 泥金 / 水墨 / 下划线）。
 *
 * 只渲染宿主 [HighlightHost2State]，动作只回抛 [HighlightHost2Action.SelectStyle]。
 * 透明度 / 圆角 / 笔触宽从宿主 paint 快照透传，本层不写死绘制参数；颜色取既有资源语义色，
 * 叠加以主题侧给出的透明度。
 *
 * 三态落点：
 *  - 无数据（EMPTY）：空区间占位，不画高亮骨架；
 *  - 应用中（SKELETON）：骨架占位；
 *  - 失败（FAILURE）：原因提示，已有高亮保留。
 */
@Composable
fun HighlightView(
    state: HighlightHost2State,
    applying: Boolean,
    onAction: (HighlightHost2Action) -> Unit,
    modifier: Modifier = Modifier
) {
    val plan = remember(state, applying) { HighlightVisualPlan.plan(state, applying) }
    val context = LocalContext.current

    val surface = Color(ContextCompat.getColor(context, R.color.ink_bg_surface))
    val primary = Color(ContextCompat.getColor(context, R.color.ink_text_primary))
    val secondary = Color(ContextCompat.getColor(context, R.color.ink_text_secondary))
    val accent = Color(ContextCompat.getColor(context, R.color.ink_text_accent))

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (plan.render) {
            HighlightRender.EMPTY -> {
                BasicText(
                    text = "暂无高亮",
                    style = TextStyle(color = secondary, fontSize = 13.sp)
                )
            }

            HighlightRender.SKELETON -> {
                repeat(plan.chips.size) {
                    Box(
                        modifier = Modifier
                            .height(32.dp)
                            .background(surface, RoundedCornerShape(8.dp))
                    )
                }
            }

            HighlightRender.FAILURE -> {
                BasicText(
                    text = plan.errorText ?: "",
                    style = TextStyle(color = accent, fontSize = 12.sp)
                )
                ChipRow(
                    chips = plan.chips,
                    surface = surface,
                    primary = primary,
                    secondary = secondary,
                    accent = accent,
                    alpha = plan.alpha,
                    onSelect = { style -> onAction(HighlightHost2Action.SelectStyle(style)) }
                )
            }

            HighlightRender.READY -> {
                BasicText(
                    text = "已标注 ${plan.rangeCount} 处",
                    style = TextStyle(color = secondary, fontSize = 12.sp)
                )
                ChipRow(
                    chips = plan.chips,
                    surface = surface,
                    primary = primary,
                    secondary = secondary,
                    accent = accent,
                    alpha = plan.alpha,
                    onSelect = { style -> onAction(HighlightHost2Action.SelectStyle(style)) }
                )
            }
        }
    }
}

@Composable
private fun ChipRow(
    chips: List<HighlightStyleChipPlan>,
    surface: Color,
    primary: Color,
    secondary: Color,
    accent: Color,
    alpha: Float,
    onSelect: (HighlightStyle2) -> Unit
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        chips.forEach { chip ->
            Box(
                modifier = Modifier
                    .clickable { onSelect(chip.style) }
                    .background(
                        if (chip.active) accent else surface,
                        RoundedCornerShape(8.dp)
                    )
                    .alpha(if (chip.active) alpha.coerceIn(0f, 1f) else 1f)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                BasicText(
                    text = chip.label,
                    style = TextStyle(
                        color = if (chip.active) primary else secondary,
                        fontSize = 13.sp
                    )
                )
            }
        }
    }
}
