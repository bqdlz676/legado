package io.legado.app.ui2.settingspage.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.settingspage.state.SettingGroup
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 设置分组列表：手写 [LazyColumn]，分组头以普通条目平铺（stickyHeader 在当前 foundation 版本
 * 下无法静态证明可用，已降级；标题内部 fillMaxWidth 保持满宽观感），条目按 [SettingItem.id] 做 key。
 *
 * 状态与点击后果：
 *  - 只读展示传入的 [groups]，内部不持有草稿；条目控件改动经 [onItemChange] 把条目 id
 *    上交上层，由草稿层决定取值与脏标记。
 *  - 空分组由调用方在 Ready/Empty 态分流，本件收到空列表时不画占位、不留空白块。
 */
@Composable
fun SettingsList(
    groups: List<SettingGroup>,
    onItemChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        groups.forEach { group ->
            // 降级：当前 Compose foundation 1.11.4 下无法静态证明 stickyHeader 扩展可用（experimental/签名差异），
            // 同目录亦无成功先例；改用普通 item，标题自身 fillMaxWidth 保持满宽观感，key 沿用稳定字符串。
            item(key = "head-${group.id}") {
                GroupHeader(title = group.title)
            }
            items(items = group.items, key = { it.id }) { item ->
                SettingRow(item = item, onChange = onItemChange)
            }
        }
    }
}

@Composable
private fun GroupHeader(title: String) {
    val spec = LocalSkin.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                color = Color(spec.palette.textSecondary),
                fontSize = 13.sp,
            ),
        )
    }
}
