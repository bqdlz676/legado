package io.legado.app.ui2.backuppage.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.backuppage.state.RestorePreviewUi
import io.legado.app.ui2.backuppage.state.formatBackupBytes
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 历史备份列表：只展示最近三条；每条带生成时间、体积与条目数。
 *
 * 状态与点击后果：
 *  - [entries] 按时间倒序由上层排好；本件截取前 [MAX_VISIBLE] 条，多余的不渲染；
 *  - 点按一条经 [onPick] 回传该包，预览与恢复确认由上层接线层承接；
 *  - 空列表由空态组件承接，本件不画占位行。
 */
@Composable
fun BackupHistoryList(
    entries: List<RestorePreviewUi>,
    onPick: (RestorePreviewUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        entries.take(MAX_VISIBLE).forEach { entry ->
            HistoryRow(entry = entry, onPick = { onPick(entry) })
        }
    }
}

@Composable
private fun HistoryRow(
    entry: RestorePreviewUi,
    onPick: () -> Unit,
) {
    val spec = LocalSkin.current
    Row(
        Modifier
            .fillMaxWidth()
            .background(Color(spec.palette.paperRaised), RoundedCornerShape(10.dp))
            .clickable(onClick = onPick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            BasicText(
                text = entry.createdAt.ifBlank { "未命名备份" },
                style = TextStyle(color = Color(spec.palette.textPrimary), fontSize = 14.sp),
            )
            BasicText(
                text = "${entry.itemCount} 条 · ${formatBackupBytes(entry.totalBytes)}",
                style = TextStyle(color = Color(spec.palette.textTertiary), fontSize = 12.sp),
            )
        }
        BasicText(
            text = "恢复",
            style = TextStyle(color = Color(spec.palette.gold1), fontSize = 13.sp),
        )
    }
}

/** 列表最多展示条数：更早的备份进归档，不在首屏铺开。 */
private const val MAX_VISIBLE = 3
