package io.legado.app.ui2.settingspage.view

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.datapage.DataStoreActivity
import io.legado.app.ui2.settingspage.state.SettingGroup
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 设置分组列表：手写 [LazyColumn]，分组头用 stickyHeader 吸顶，条目按 [SettingItem.id] 做 key。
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
        // 数据馆固定入口：数据包清单 / 安装状态 / 下载进度 / 本地导入；点击直跳独立页。
        item(key = "entry-data-store") {
            val context = LocalContext.current
            DataStoreEntryRow(onOpen = {
                context.startActivity(Intent(context, DataStoreActivity::class.java))
            })
        }
        groups.forEach { group ->
            stickyHeader(key = "head-${group.id}") {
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

/**
 * 数据馆入口行：主标题 + 副文案 + 右侧线稿箭头；点击上交 [onOpen] 跳转独立页。
 * 视觉口径与 [SettingRow] 对齐，颜色取皮肤色板，不硬编码。
 */
@Composable
private fun DataStoreEntryRow(onOpen: () -> Unit) {
    val spec = LocalSkin.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .clickable(onClick = onOpen),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            BasicText(
                text = "数据馆",
                style = TextStyle(color = Color(spec.palette.textPrimary), fontSize = 15.sp),
            )
            BasicText(
                text = "数据包清单、安装进度与本地导入",
                style = TextStyle(color = Color(spec.palette.textTertiary), fontSize = 12.sp),
            )
        }
        BasicText(
            text = "›",
            style = TextStyle(color = Color(spec.palette.textSecondary), fontSize = 18.sp),
        )
    }
}
