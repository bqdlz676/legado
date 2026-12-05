package io.legado.app.ui.book.read.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import io.legado.app.R
import io.legado.app.ui.book.read.host.PresetAction
import io.legado.app.ui.book.read.host.PresetState

/**
 * FU-258 横排预设面板视觉层（字号 / 行距 / 边距 / 栏数 + 预设列表）。
 *
 * 只渲染宿主 [PresetState]，动作只回抛 [PresetAction.Apply] / [PresetAction.SaveAs]；
 * 预设缺失时由 [HorizontalPresetVisualPlan] 回退内置默认并标注「使用默认」。
 *
 * 三态落点：
 *  - 无数据（DISABLED）：入口置灰；
 *  - 应用中（SKELETON）：骨架占位；
 *  - 失败（FAILURE）：原因提示，当前排版与已有预设保留。
 */
@Composable
fun HorizontalPresetView(
    state: PresetState,
    applying: Boolean,
    onAction: (PresetAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val plan = remember(state, applying) { HorizontalPresetVisualPlan.plan(state, applying) }
    val context = LocalContext.current

    val surface = Color(ContextCompat.getColor(context, R.color.ink_bg_surface))
    val primary = Color(ContextCompat.getColor(context, R.color.ink_text_primary))
    val secondary = Color(ContextCompat.getColor(context, R.color.ink_text_secondary))
    val tertiary = Color(ContextCompat.getColor(context, R.color.ink_text_tertiary))
    val accent = Color(ContextCompat.getColor(context, R.color.ink_text_accent))

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        when (plan.render) {
            PresetRender.DISABLED -> {
                repeat(HorizontalPresetVisualPlan.SKELETON_SLOTS) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .background(surface, RoundedCornerShape(8.dp))
                    )
                }
            }

            PresetRender.SKELETON -> {
                repeat(plan.skeletonSlots) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(28.dp)
                            .background(surface, RoundedCornerShape(8.dp))
                    )
                }
            }

            PresetRender.FAILURE -> {
                ParamRows(
                    fontPt = plan.fontPt,
                    lineGap = plan.lineGap,
                    marginPt = plan.marginPt,
                    columns = plan.columns,
                    primary = primary,
                    secondary = secondary
                )
                BasicText(
                    text = plan.errorText ?: "",
                    style = TextStyle(color = accent, fontSize = 12.sp)
                )
                PresetRowList(
                    rows = plan.rows,
                    surface = surface,
                    primary = primary,
                    tertiary = tertiary,
                    onApply = { id -> onAction(PresetAction.Apply(id)) }
                )
            }

            PresetRender.READY -> {
                ParamRows(
                    fontPt = plan.fontPt,
                    lineGap = plan.lineGap,
                    marginPt = plan.marginPt,
                    columns = plan.columns,
                    primary = primary,
                    secondary = secondary
                )
                if (plan.showDefaultBadge) {
                    BasicText(
                        text = HorizontalPresetVisualPlan.DEFAULT_ROW_LABEL,
                        style = TextStyle(color = tertiary, fontSize = 12.sp)
                    )
                }
                PresetRowList(
                    rows = plan.rows,
                    surface = surface,
                    primary = primary,
                    tertiary = tertiary,
                    onApply = { id -> onAction(PresetAction.Apply(id)) }
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .clickable {
                                val name = plan.rows.firstOrNull { it.selected }?.id
                                    ?: HorizontalPresetVisualPlan.DEFAULT_ROW_ID
                                onAction(PresetAction.SaveAs(name))
                            }
                            .background(surface, RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        BasicText(
                            text = "另存当前排版",
                            style = TextStyle(color = secondary, fontSize = 13.sp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ParamRows(
    fontPt: Float,
    lineGap: Float,
    marginPt: Float,
    columns: Int,
    primary: Color,
    secondary: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        ParamRow("字号", "$fontPt 磅", primary, secondary)
        ParamRow("行距", lineGap.toString(), primary, secondary)
        ParamRow("边距", "$marginPt 磅", primary, secondary)
        ParamRow("栏数", "$columns 栏", primary, secondary)
    }
}

@Composable
private fun ParamRow(
    label: String,
    value: String,
    primary: Color,
    secondary: Color
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        BasicText(text = label, style = TextStyle(color = secondary, fontSize = 13.sp))
        Spacer(modifier = Modifier.width(12.dp))
        BasicText(text = value, style = TextStyle(color = primary, fontSize = 13.sp))
    }
}

@Composable
private fun PresetRowList(
    rows: List<PresetRowPlan>,
    surface: Color,
    primary: Color,
    tertiary: Color,
    onApply: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        rows.forEach { row ->
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onApply(row.id) }
                    .background(surface, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                BasicText(
                    text = row.label,
                    style = TextStyle(
                        color = if (row.selected) primary else tertiary,
                        fontSize = 13.sp
                    )
                )
            }
        }
    }
}
