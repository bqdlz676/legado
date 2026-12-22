package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import io.legado.app.ui.components.ComponentTokens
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
            Row(
                modifier = Modifier.padding(vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // 批注条目前置卷轴图标（切片-24 ANNOTATE）；其余条目无登记图标，只画文字。
                if (action == InkHighlightAction.NOTE) {
                    Image(
                        painter = painterResource(ReaderActionIcons.iconFor(ReaderAction.ANNOTATE)),
                        colorFilter = ColorFilter.tint(ComponentTokens.textPrimary),
                        contentDescription = ReaderActionLabels.labelFor(ReaderAction.ANNOTATE),
                        modifier = Modifier.size(18.dp),
                    )
                }
                // ClickableText 在 foundation 已升为 ERROR 级废弃；app 模块不带 material3、不用
                // LinkAnnotation，故改 BasicText + clickable：整行可点语义不变，取色只走 ComponentTokens。
                BasicText(
                    text = action.label(),
                    modifier = Modifier.clickable { onAction(action) },
                    style = TextStyle(fontSize = ComponentTokens.fontSize14, color = ComponentTokens.textPrimary),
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
    InkHighlightAction.SHARE -> "分享"
    InkHighlightAction.DELETE -> "删除"
}
