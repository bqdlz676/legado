package io.legado.app.ui2.settingspage.view

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkDivider
import io.legado.app.ui.components.InkDividerVariant
import io.legado.app.ui2.settingspage.SettingsRowTokens
import io.legado.app.ui2.settingspage.state.SettingGroup

/**
 * 设置分组列表（落文语言）：纸底 [ComponentTokens.bgPage]，分组头云灰小字 + 上方留白，
 * 组内行与行之间用 [InkDividerVariant.CLOUD_LINE] 发丝线分隔，不套每行卡片。
 *
 * 容器语法裁定：同屏只走「纸底列表 + 发丝线」一种容器；不叠绢帛卡组，避免卡片套卡片。
 * LazyColumn 的 stickyHeader 独占吸顶槽位，组卡无法跨吸头条目与回收条目干净包边（滚动时会碎边），
 * 故本屏不取整组绢帛卡语法；绢帛卡组仅留给单卡详情类页面。
 *
 * 状态与点击后果：
 *  - 只读展示传入的 [groups]，内部不持有草稿；条目控件改动经 [onItemChange] 把条目 id
 *    上交上层，由草稿层决定取值与脏标记。
 *  - 空分组由调用方在 Ready/Empty 态分流，本件收到空列表时不画占位、不留空白块。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SettingsList(
    groups: List<SettingGroup>,
    onItemChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .background(ComponentTokens.bgPage),
        // 分组间隔 16dp（切片-25:56「分组间隔 16dp」），组内行间只走云灰发丝线分隔。
        verticalArrangement = Arrangement.spacedBy(SettingsRowTokens.GROUP_GAP_DP.dp),
        contentPadding = PaddingValues(
            horizontal = ComponentTokens.spaceMd,
            vertical = ComponentTokens.spaceMd,
        ),
    ) {
        groups.forEach { group ->
            stickyHeader(key = "head-${group.id}") {
                GroupHeader(title = group.title)
            }
            itemsIndexed(items = group.items, key = { _, item -> item.id }) { index, item ->
                Column {
                    SettingRow(item = item, onChange = onItemChange)
                    if (index < group.items.lastIndex) {
                        InkDivider(InkDividerVariant.CLOUD_LINE)
                    }
                }
            }
        }
    }
}

/** 分组头：云灰小字 Serif Medium，上方留白与组内条目拉开呼吸；底色随纸底保证吸顶不串色。 */
@Composable
private fun GroupHeader(title: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .background(ComponentTokens.bgPage)
            .padding(
                start = ComponentTokens.spaceSm,
                end = ComponentTokens.spaceSm,
                top = ComponentTokens.spaceMd,
                bottom = ComponentTokens.spaceXs,
            ),
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}
