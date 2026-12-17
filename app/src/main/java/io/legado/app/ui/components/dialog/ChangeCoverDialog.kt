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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui2.skin.compose.LocalSkin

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
    // 为什么在这里读 LocalSkin：封面发丝描边要随当前皮肤色板切换；LocalSkin.current 只允许在 @Composable 组合期求值，本函数即组合期作用域，不进普通 getter / 方法。
    val spec = LocalSkin.current
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(3f / 4f)
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            // 为什么换 strokeHairline：旧 EasternTokens.goldStroke 是旧体系金 45% 描边，落文契约封面发丝线走当前皮肤 strokeHairline 槽；1dp 线宽与卡片圆角原样保留，点击仍走无涟漪 clickableNoRipple。
            .border(1.dp, Color(spec.palette.strokeHairline), RoundedCornerShape(ComponentTokens.cardRadius))
            .clickableNoRipple(onClick)
            .padding(6.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            cover.label.ifBlank { "封面" },
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}
