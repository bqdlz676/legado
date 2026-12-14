package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.data.entities.BookHighlight

/**
 * 高亮动作菜单（点中已有高亮 / 新建高亮后弹出）。
 *
 * 五项对照旧 `showHighlightActionMenu`（旧 `ReadBookActivity.kt:1553-1559`）：
 * 样式 / 批注 / 生成规则 / 复制 / 删除；动作回调交控制器裁决，菜单层不落库。
 *
 * @param target 菜单目标高亮；null 时菜单不渲染条目（空态兜底）。
 * @param onAction 条目动作回调。
 */
@Composable
fun InkHighlightActionMenu(
    target: BookHighlight?,
    onAction: (InkHighlightAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (target == null) return
    Column(modifier = modifier.padding(8.dp)) {
        InkHighlightAction.entries.forEach { action ->
            Row(modifier = Modifier.padding(vertical = 6.dp)) {
                // ClickableText 已被 Compose 标为废弃（改用 Text + LinkAnnotation）；此处只需整行点击，
                // 用 Text + clickable 更轻且不掉语义，避免 warnings-as-errors 打断 screenshot 单测编译。
                Text(
                    text = action.label(),
                    modifier = Modifier.clickable { onAction(action) },
                )
            }
        }
    }
}

/** 条目文案（对齐旧 string 资源名：样式 / 批注 / 生成规则 / 复制 / 删除）。 */
private fun InkHighlightAction.label(): String = when (this) {
    InkHighlightAction.STYLE -> "样式"
    InkHighlightAction.NOTE -> "批注"
    InkHighlightAction.CREATE_RULE -> "生成规则"
    InkHighlightAction.COPY -> "复制"
    InkHighlightAction.DELETE -> "删除"
}
