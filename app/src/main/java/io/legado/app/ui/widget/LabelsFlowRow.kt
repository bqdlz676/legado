package io.legado.app.ui.widget

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens

/**
 * 落文 · 分类标签流式换行条（旧 `LabelsBar` / FlexboxLayout 的 Compose 对等件）。
 *
 * 旧口径对账：
 * - `item_search.xml:91-104`：标签条宽 0dp（约束内铺满）、`flexDirection=row`、
 *   `flexWrap=wrap`、`justifyContent=flex_start`、`alignItems=center`；
 * - `LabelsBar.kt:39-57`：标签单行、末端省略；标签间横向 2dp，折行后纵向 2dp。
 *
 * 纯数据快照见 [LabelsRowUiState]；本件只负责真实折行渲染，不做状态裁决。
 *
 * @param labels 标签文案
 * @param modifier 条体修饰符（宽度约束由外层传入，默认约束内铺满）
 * @param selected 每标签选中态；缺省与标签等长的全 false
 */
@Composable
fun LabelsFlowRow(
    labels: List<String>,
    modifier: Modifier = Modifier,
    selected: List<Boolean> = List(labels.size) { false },
) {
    val state = LabelsRowUiState.from(labels, selected)
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(LabelsRowUiState.TAG_GAP_DP.dp),
        verticalArrangement = Arrangement.spacedBy(LabelsRowUiState.TAG_LINE_GAP_DP.dp),
    ) {
        labels.forEachIndexed { index, label ->
            LabelChip(
                label = label,
                selected = state.selected.getOrElse(index) { false },
            )
        }
    }
}

/** 单枚标签：圆角浅底 + 单行省略；选中暖金底朱砂字，未选石青字。 */
@Composable
private fun LabelChip(
    label: String,
    selected: Boolean,
) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier
            .clip(RoundedCornerShape(ComponentTokens.chipRadius))
            .background(if (selected) ComponentTokens.colorGlow else ComponentTokens.bgSurface)
            .padding(horizontal = LabelsRowUiState.TAG_PADDING_H_DP.dp, vertical = 2.dp),
    ) {
        BasicText(
            text = label,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = TextStyle(
                color = if (selected) ComponentTokens.textAccent else ComponentTokens.stoneBlue,
                fontSize = 11.sp,
                fontFamily = InkFonts.composeSansFamily,
            ),
        )
    }
}
