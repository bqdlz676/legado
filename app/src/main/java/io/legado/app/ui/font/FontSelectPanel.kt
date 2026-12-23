package io.legado.app.ui.font

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.dialog.DialogHeader
import io.legado.app.ui.components.dialog.DialogIconButton
import io.legado.app.ui.components.dialog.DialogPanel

/**
 * 字体选择面板（对应旧 `dialog_font_select.xml`）。
 *
 * 旧链路口径（FontSelectDialog.kt / FontAdapter.kt）：
 * - 顶栏三枚动作：恢复默认字体、打开其他字体目录、导入字体文件；
 * - 列表每行展示字体名 + 来源标注（私有目录 / 外部目录），当前字体行带选中勾；
 * - 点行回传字体路径并关闭；默认字体回传空路径。
 *
 * 文件扫描、目录授权、字体安装与 SP 读写全部归宿主；本组件只收纯展示状态与回调 lambda，
 * 不持 Context / VM / SP / DAO / 位图。
 */

/** 字体条目快照。 */
data class FontItemUi(
    val key: String,
    val name: String,
    val sourceLabel: String,
    val selected: Boolean,
)

/** 弹窗快照。 */
data class FontSelectState(
    val title: String,
    val items: List<FontItemUi>,
)

/**
 * @param state 弹窗快照。
 * @param onSelect 点选字体条目，回传字体路径（key）。
 * @param onDefault 恢复默认字体（宿主回传空路径）。
 * @param onOpenFolder 打开其他字体目录。
 * @param onImport 导入本地字体文件。
 * @param onDismiss 关闭弹窗。
 */
@Composable
fun FontSelectPanel(
    state: FontSelectState,
    onSelect: (String) -> Unit,
    onDefault: () -> Unit,
    onOpenFolder: () -> Unit,
    onImport: () -> Unit,
    onDismiss: () -> Unit,
) {
    DialogPanel {
        DialogHeader(
            title = state.title,
            onClose = onDismiss,
            actionSlot = {
                DialogIconButton(glyph = "◐", label = "default font", onClick = onDefault)
                DialogIconButton(glyph = "☰", label = "other folder", onClick = onOpenFolder)
                DialogIconButton(glyph = "↓", label = "import", onClick = onImport)
            },
        )

        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            itemsIndexed(state.items) { _, item ->
                FontRow(
                    item = item,
                    onClick = { onSelect(item.key) },
                )
            }
        }
    }
}

@Composable
private fun FontRow(
    item: FontItemUi,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .width(20.dp)
                .height(20.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(
                    if (item.selected) ComponentTokens.brandGold else ComponentTokens.bgSurface,
                ),
            contentAlignment = Alignment.Center,
        ) {
            if (item.selected) {
                androidx.compose.foundation.text.BasicText(
                    "✓",
                    style = TextStyle(
                        color = ComponentTokens.bgPage,
                        fontSize = 13.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
        }
        Column(Modifier.weight(1f)) {
            androidx.compose.foundation.text.BasicText(
                item.name,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 15.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
            androidx.compose.foundation.text.BasicText(
                item.sourceLabel,
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = 12.sp,
                    fontFamily = InkFonts.composeSansFamily,
                ),
            )
        }
    }
}
