package io.legado.app.ui.components.dialog

import io.legado.app.R

import androidx.compose.ui.res.stringResource

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens

/**
 * 分组选择弹窗（对应旧 `dialog_book_group_picker.xml`）。
 *
 * 旧链路口径（GroupSelectDialog.kt）：
 * - 顶栏标题“分组选择”，菜单“添加”拉起分组编辑弹窗；
 * - 列表行：勾选框 + 分组名；勾选态按位与合并到当前 groupId；行内编辑按钮拉起编辑弹窗；
 * - 行支持拖拽排序，松手后批量回写分组顺序；
 * - 取消关闭；确定回调宿主 `upGroup(requestCode, groupId)`。
 *
 * 本组件只收纯展示状态与回调；groupId 位运算 / 排序落库归宿主，组件不碰 DAO。
 * [onReorder] 为宿主拖拽排序预留的顺序回调槽位；组件帧内不主动触发。
 */
data class GroupRowUi(
    val id: Long,
    val name: String,
    val checked: Boolean,
)

data class GroupSelectState(
    val title: String,
    val requestCode: Int,
    val groups: List<GroupRowUi>,
)

@Composable
fun GroupSelectDialog(
    state: GroupSelectState,
    onToggle: (Long, Boolean) -> Unit,
    onEdit: (Long) -> Unit,
    onAddGroup: () -> Unit,
    onReorder: (from: Int, to: Int) -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    DialogPanel {
        DialogHeader(
            title = state.title,
            actionSlot = { DialogIconButton(glyph = "＋", label = "add_group", onClick = onAddGroup) },
        )

        LazyColumn(
            Modifier
                .fillMaxWidth()
                .heightIn(max = 320.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(state.groups) { index, group ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                        .background(if (group.checked) ComponentTokens.colorGlow else ComponentTokens.bgSurface)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    DialogCheckRow(
                        label = group.name,
                        checked = group.checked,
                        onCheckedChange = { onToggle(group.id, it) },
                        modifier = Modifier.weight(1f),
                    )
                    BasicText(
                        "⋮⋮",
                        style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 14.sp),
                    )
                    DialogIconButton(
                        glyph = "✎",
                        label = "edit",
                        onClick = { onEdit(group.id) },
                    )
                }
            }
        }

        DialogFooter(
            primaryLabel = stringResource(R.string.ok),
            onPrimary = onConfirm,
            secondaryLabel = stringResource(R.string.cancel),
            onSecondary = onCancel,
        )
    }
}
