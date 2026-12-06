package io.legado.app.ui2.importpage.view

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui2.importpage.skeleton.ImportMotion
import io.legado.app.ui2.importpage.state.ImportItemUi
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 候选条目列表：[LazyColumn] 逐行渲染，行首自绘勾选框，行尾自绘格式徽标。
 *
 * 勾选翻转回调 [onToggle]；本组件不持有选中态，状态由上层回灌。
 * 列表为空时不画占位行，上层叠加空态 / 骨架；行入场走 [ImportMotion.rowEnter] 错峰。
 * 颜色全部取自皮肤色板，不硬编码。
 */
@Composable
fun ImportList(
    items: List<ImportItemUi>,
    onToggle: (ImportItemUi) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(items) { index, item ->
            AnimatedVisibility(
                visible = true,
                enter = ImportMotion.rowEnter(index),
            ) {
                ItemRow(item = item, onToggle = { onToggle(item) })
            }
        }
    }
}

/** 单行：勾选框 + 名称 / 路径 + 格式徽标；整行点击等价于翻转勾选。 */
@Composable
private fun ItemRow(item: ImportItemUi, onToggle: () -> Unit) {
    val spec = LocalSkin.current
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CheckBox(checked = item.checked)
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BasicText(
                text = item.name,
                style = TextStyle(
                    color = Color(spec.palette.textPrimary),
                    fontSize = 15.sp * spec.type.scale,
                ),
            )
            BasicText(
                text = item.path,
                style = TextStyle(
                    color = Color(spec.palette.textTertiary),
                    fontSize = 12.sp * spec.type.scale,
                ),
            )
        }
        FormatBadge(format = item.format, sizeBytes = item.sizeBytes)
    }
}

/** 自绘勾选框：未选空心细线，已选描金底 + 墨色对勾。 */
@Composable
private fun CheckBox(checked: Boolean) {
    val spec = LocalSkin.current
    Box(
        Modifier
            .size(22.dp)
            .background(
                color = if (checked) Color(spec.palette.gold2) else Color(spec.palette.paperSunken),
                shape = RoundedCornerShape(6.dp),
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (checked) {
            BasicText(
                text = "✓",
                style = TextStyle(
                    color = Color(spec.palette.ink1),
                    fontSize = 13.sp,
                ),
            )
        }
    }
}

/** 格式徽标：暖金淡底 + 格式缩写，下方附可读字节数。 */
@Composable
private fun FormatBadge(format: String, sizeBytes: Long) {
    val spec = LocalSkin.current
    Column(horizontalAlignment = Alignment.End) {
        Box(
            Modifier
                .background(
                    Color(spec.palette.gold2).copy(alpha = 0.18f),
                    RoundedCornerShape(8.dp),
                )
                .padding(horizontal = 8.dp, vertical = 3.dp),
        ) {
            BasicText(
                text = format.ifBlank { "unknown" },
                style = TextStyle(
                    color = Color(spec.palette.textSecondary),
                    fontSize = 11.sp,
                ),
            )
        }
        BasicText(
            text = formatSize(sizeBytes),
            style = TextStyle(
                color = Color(spec.palette.textTertiary),
                fontSize = 11.sp,
            ),
        )
    }
}

/** 字节数可读化：不足 1 KB 记字节，否则 KB / MB；负值按 0 兜底。 */
private fun formatSize(sizeBytes: Long): String {
    val bytes = sizeBytes.coerceAtLeast(0)
    val kb = bytes / 1024
    val mb = kb / 1024
    return when {
        mb > 0 -> "$mb MB"
        kb > 0 -> "$kb KB"
        else -> "$bytes B"
    }
}
