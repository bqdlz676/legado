package io.legado.app.ui2.sourcepage.view

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.sourcepage.state.SourceItemUi
import io.legado.app.ui2.sourcepage.state.groupBy

/**
 * 书源分组列表：[LazyColumn] 先画分组头（组名 + 条数），再逐行画条目。
 * 启用项行首挂暖金竖条；停用项不挂条，保持整列墨色沉静。
 * 分组口径见 [groupBy]：组名升序、组内保序；空列表由上层空态层接管，本件不画占位行。
 */
@Composable
fun SourceList(
    sources: List<SourceItemUi>,
    nowMs: Long,
    onToggle: (SourceItemUi, Boolean) -> Unit,
    onOpen: (SourceItemUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val grouped = groupBy(sources)

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        grouped.forEach { (group, items) ->
            item(key = "header-$group") {
                GroupHeader(group = group, count = items.size)
            }
            itemsIndexed(items, key = { _, item -> item.id }) { _, item ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (item.enabled) {
                        GoldBar()
                    }
                    SourceRow(
                        source = item,
                        nowMs = nowMs,
                        onToggle = { checked -> onToggle(item, checked) },
                        onClick = { onOpen(item) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

/** 分组头：组名取主墨色，右侧附条数，描细墨线分隔。 */
@Composable
private fun GroupHeader(group: String, count: Int) {
    val spec = LocalSkin.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        BasicText(
            text = group,
            style = TextStyle(
                color = Color(spec.palette.textSecondary),
                fontSize = 13.sp,
            ),
        )
        BasicText(
            text = "$count",
            style = TextStyle(
                color = Color(spec.palette.textTertiary),
                fontSize = 12.sp,
            ),
        )
    }
}

/** 启用项行首暖金竖条：3dp 宽、28dp 高，描金三阶取色。 */
@Composable
private fun GoldBar() {
    val spec = LocalSkin.current
    Box(
        Modifier
            .width(3.dp)
            .height(28.dp)
            .background(Color(spec.palette.gold2)),
    )
}
