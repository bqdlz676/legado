package io.legado.app.ui.components.dialog

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * RSS 收藏配置弹窗（旧 `dialog_rss_favorite_config` / `RssFavoritesDialog` 重写）。
 *
 * 旧宿主行为对照：
 * - 标题、分组两个文本字段，回填收藏文章 / 收藏条目既有值；
 * - 左下「删除」回传删除收藏；右下「取消」关闭；「确定」回传改后标题与分组；
 * - 空标题不覆盖原值的兜底由宿主规则层负责。
 *
 * 形参纪律：只收表单快照与回调；不接 DAO / Context。
 */

/** RSS 收藏配置状态快照。 */
data class RssFavoriteState(
    val title: String,
    val group: String,
)

/**
 * @param onTitleChange 标题变更
 * @param onGroupChange 分组变更
 * @param onSave 保存收藏
 * @param onDelete 删除收藏
 * @param onDismiss 关闭弹窗
 */
@Composable
fun RssFavoriteDialog(
    state: RssFavoriteState,
    onTitleChange: (String) -> Unit,
    onGroupChange: (String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    DialogPanel {
        DialogHeader(title = "收藏", onClose = onDismiss)

        DialogTextField(
            hint = "标题",
            value = state.title,
            onValueChange = onTitleChange,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        DialogTextField(
            hint = "分组名",
            value = state.group,
            onValueChange = onGroupChange,
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )

        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            DialogGhostButton("删除", onClick = onDelete, danger = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DialogGhostButton("取消", onClick = onDismiss)
                DialogPrimaryButton("确定", onClick = onSave)
            }
        }
    }
}
