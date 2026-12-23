package io.legado.app.ui.main.bookshelf

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * X101 · 书架本地搜索 / 筛选面板（页眉展开条）。
 *
 * 只做画面与回调：查询词、三类 facet 选项与选中位全部由宿主 [InkShelfFragment] 经
 * [ShelfLocalFilter] 纯层算出后注入；本面板不订阅数据库、不自行判定命中。
 *
 * 分区：搜索行（输入框 + 清空叉 + 条数）→ 状态芯片行 → 分组芯片行 → 来源芯片行；
 * 三类芯片多选叠加，选中态暖金描边、未选云灰面。面板不承载空架正文：
 * 筛选后零命中的说明与「清除筛选」出口由书架列表空态分支给出（见 [BookshelfScreen]）。
 */
@Composable
fun ShelfFilterPanel(
    query: String,
    statusFacets: List<ShelfStatusFacet>,
    groupFacets: List<ShelfGroupFacet>,
    sourceFacets: List<ShelfSourceFacet>,
    rawCount: Int,
    resultCount: Int,
    onQueryChange: (String) -> Unit,
    onToggleStatus: (ShelfReadStatus) -> Unit,
    onToggleGroup: (Long) -> Unit,
    onToggleSource: (String) -> Unit,
    onClearFilter: () -> Unit,
    modifier: Modifier = Modifier,
    // 自动聚焦开关：真机浮层一开即落焦输入框，连贯「点页眉 → 直接打字」；离线快照 / 无 IME 环境
    // （layoutlib）下落焦会拉起平台 IME 线程，其 setThreadPriority 触达 layoutlib 缺失的 ART 方法而崩帧，
    // 此类环境关闭自动聚焦即可绕开。默认 true，真机既有聚焦口径不变。
    autoFocus: Boolean = true,
) {
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (autoFocus) focusRequester.requestFocus() }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 搜索行：绢帛面圆角输入框，占位文案在空词时叠显。
        Row(
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 40.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(ShelfTokens.bgSurface)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(modifier = Modifier.weight(1f)) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    textStyle = TextStyle(
                        color = ShelfTokens.textPrimary,
                        fontSize = 15.sp,
                        fontFamily = ShelfTokens.serifBody,
                    ),
                    cursorBrush = SolidColor(ShelfTokens.textAccent),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = ImeAction.Search,
                    ),
                )
                if (query.isBlank()) {
                    BasicText(
                        text = "搜书名、作者",
                        style = TextStyle(
                            color = ShelfTokens.textTertiary,
                            fontSize = 15.sp,
                            fontFamily = ShelfTokens.serifBody,
                        ),
                    )
                }
            }
            if (query.isNotBlank()) {
                ShelfFilterClearButton(onClear = { onQueryChange("") })
            }
        }
        // 实时条数：命中 / 全架；空架时如实报 0。
        BasicText(
            text = "匹配 $resultCount / 共 $rawCount 卷",
            style = TextStyle(
                color = ShelfTokens.textTertiary,
                fontSize = 12.sp,
                fontFamily = ShelfTokens.serifBody,
            ),
        )
    }

    // 状态芯片行：未读 / 在读 / 读完；多选叠加。
    ShelfFacetRow(
        label = "状态",
        facets = statusFacets,
        selected = { it.selected },
        labelOf = { it.status.label },
        countOf = { it.count },
        onToggle = { onToggleStatus(it.status) },
    )

    // 分组芯片行：真实用户组 + 未分组；空组不占芯片位。
    if (groupFacets.isNotEmpty()) {
        ShelfFacetRow(
            label = "分组",
            facets = groupFacets,
            selected = { it.selected },
            labelOf = { it.label },
            countOf = { it.count },
            onToggle = { onToggleGroup(it.groupId) },
        )
    }

    // 来源芯片行：本地文件名 / 联网书源名，按书多排前。
    if (sourceFacets.isNotEmpty()) {
        ShelfFacetRow(
            label = "来源",
            facets = sourceFacets,
            selected = { it.selected },
            labelOf = { it.label },
            countOf = { it.count },
            onToggle = { onToggleSource(it.key) },
        )
    }

    // 任一条件生效时给一条一键清除出口；空条件不占行。
    val hasActive = query.isNotBlank() ||
        statusFacets.any { it.selected } ||
        groupFacets.any { it.selected } ||
        sourceFacets.any { it.selected }
    if (hasActive) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            ShelfFilterActionButton(text = "清除筛选", onClick = onClearFilter)
        }
    }
}

/** 通用芯片行：类目小字 + 可横滑芯片串；选中暖金描边，未选绢帛面云灰字。 */
@Composable
private fun <T> ShelfFacetRow(
    label: String,
    facets: List<T>,
    selected: (T) -> Boolean,
    labelOf: (T) -> String,
    countOf: (T) -> Int,
    onToggle: (T) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ShelfTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = ShelfTokens.serifBody,
                fontWeight = FontWeight.Medium,
            ),
        )
        facets.forEach { facet ->
            ShelfFilterChip(
                label = labelOf(facet),
                count = countOf(facet),
                selected = selected(facet),
                onClick = { onToggle(facet) },
            )
        }
    }
}

/** 单选芯片：44dp 触控高；选中暖金底 14% + 朱砂字，未选绢帛面 + 墨色字。 */
@Composable
private fun ShelfFilterChip(
    label: String,
    count: Int,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val bg = if (selected) ShelfTokens.brandGold.copy(alpha = 0.14f) else ShelfTokens.bgSurface
    val fg = if (selected) ShelfTokens.textAccent else ShelfTokens.textPrimary
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .pointerInput(Unit) { detectTapGestures(onTap = { onClick() }) }
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = fg,
                fontSize = 12.sp,
                fontFamily = ShelfTokens.serifBody,
            ),
        )
        BasicText(
            text = count.toString(),
            style = TextStyle(
                color = ShelfTokens.textTertiary,
                fontSize = 11.sp,
                fontFamily = ShelfTokens.serifBody,
            ),
        )
    }
}

/** 输入框清空叉：两笔斜线自绘，墨触无 ripple；28dp 热区。 */
@Composable
private fun ShelfFilterClearButton(onClear: () -> Unit) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .pointerInput(Unit) { detectTapGestures(onTap = { onClear() }) },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(16.dp)) {
            val stroke = 1.3.dp.toPx()
            val pad = 4.dp.toPx()
            drawLine(
                color = ShelfTokens.textTertiary,
                start = Offset(pad, pad),
                end = Offset(size.width - pad, size.height - pad),
                strokeWidth = stroke,
            )
            drawLine(
                color = ShelfTokens.textTertiary,
                start = Offset(pad, size.height - pad),
                end = Offset(size.width - pad, pad),
                strokeWidth = stroke,
            )
        }
    }
}

/** 面板尾部清除按钮：朱砂面反白字，与书架既有墨触按钮同族。 */
@Composable
private fun ShelfFilterActionButton(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(ShelfTokens.textAccent)
            .pointerInput(Unit) { detectTapGestures(onTap = { onClick() }) }
            .padding(horizontal = 14.dp, vertical = 7.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = text,
            style = TextStyle(
                color = ShelfTokens.bgPage,
                fontSize = 13.sp,
                fontFamily = ShelfTokens.serifBody,
            ),
        )
    }
}
