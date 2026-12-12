package io.legado.app.ui.components.dialog

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui.components.InkEmptyState

/**
 * 换封面弹窗（对应旧 `dialog_change_cover.xml`）。
 *
 * 旧链路口径（ChangeCoverDialog.kt）：
 * - 顶栏标题“更换来源”；开始/停止搜索菜单项；顶部进度条反映搜索态；
 * - 三列封面网格；点选封面回调宿主更换封面并关闭弹窗。
 *
 * 本组件只收纯展示状态与回调；封面以 URL 槽位表达，不进位图 / ImageLoader / Context。
 */
data class CoverRowUi(
    val url: String,
    val label: String,
)

data class ChangeCoverState(
    val title: String,
    val loading: Boolean,
    val covers: List<CoverRowUi>,
    val emptyMessage: String = "暂无可用封面",
)

@Composable
fun ChangeCoverDialog(
    state: ChangeCoverState,
    onPickCover: (String) -> Unit,
    onStartStop: () -> Unit,
    onDismiss: () -> Unit,
) {
    DialogPanel {
        DialogHeader(
            title = state.title,
            onClose = onDismiss,
            actionSlot = { DialogIconButton(glyph = "⟳", label = "refresh", onClick = onStartStop) },
        )

        when {
            state.covers.isEmpty() -> InkEmptyState(
                message = if (state.loading) "封面检索中…" else state.emptyMessage,
                modifier = Modifier.fillMaxWidth(),
            )

            else -> LazyVerticalGrid(
                columns = GridCells.Fixed(3),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 320.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                itemsIndexed(state.covers) { _, cover ->
                    CoverThumb(cover = cover, onClick = { onPickCover(cover.url) })
                }
            }
        }
    }
}

@Composable
private fun CoverThumb(cover: CoverRowUi, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(3f / 4f)
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .border(1.dp, EasternTokens.goldStroke, RoundedCornerShape(ComponentTokens.cardRadius))
            .clickableNoRipple(onClick)
            .padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            cover.label.ifBlank { "封面" },
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontSize = 12.sp,
                fontFamily = FontFamily.Serif,
            ),
        )
    }
}
