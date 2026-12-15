package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Image
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkIconSet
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
            ) {
                // 动作徽记：样式=划线（POPUP_HIGHLIGHT）、复制=复制块（POPUP_COPY）；其余条目无规格图标，回落纯文字。
                action.iconRes()?.let { res ->
                    Image(
                        painter = painterResource(res),
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(ComponentTokens.textPrimary),
                        modifier = Modifier
                            .size(18.dp)
                            .padding(end = ComponentTokens.spaceSm),
                    )
                }
                // ClickableText 在 foundation 已升为 ERROR 级废弃；app 模块不带 material3、不用
                // LinkAnnotation，故改 BasicText + clickable：整行可点语义不变，取色只走 ComponentTokens。
                BasicText(
                    text = action.label(),
                    modifier = Modifier.clickable { onAction(action) },
                    style = TextStyle(fontSize = 14.sp, color = ComponentTokens.textPrimary),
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

/** 条目徽记（切片-24 弹出菜单）：样式取划线、复制取复制块；批注 / 规则 / 删除无规格图标回落 null。 */
private fun InkHighlightAction.iconRes(): Int? = when (this) {
    InkHighlightAction.STYLE -> InkIconSet.POPUP_HIGHLIGHT
    InkHighlightAction.COPY -> InkIconSet.POPUP_COPY
    else -> null
}
