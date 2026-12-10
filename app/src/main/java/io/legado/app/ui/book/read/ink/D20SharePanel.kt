package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState

/**
 * D20 书摘分享面板（交付 4 壳层接线）。
 *
 * 只装配既有 [io.legado.app.ui.card.ShareCard] 所需入参快照 [ShareCardParams]，
 * 截图 / 导出仍走既有卡片链路，本面板不持 Bitmap、不造第二套卡片几何。
 *
 * 兜底：无选中文段时 [prepare] 返回 `null`，展示空态且不产出空卡。
 */
@Composable
fun D20SharePanel(
    state: D20ShareEntryState,
    params: ShareCardParams?,
    onConfirm: (ShareCardParams) -> Unit,
    modifier: Modifier = Modifier,
) {
    D20PanelColumn(modifier) {
        D20SectionTitle("书摘分享")
        val snapshot = params
        if (snapshot == null) {
            InkEmptyState(message = "暂无选中文段，选中正文后可分享", compact = true)
            return@D20PanelColumn
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BasicText(
                text = snapshot.text,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = 15.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            BasicText(
                text = snapshot.source,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = 12.sp,
                    fontFamily = FontFamily.Serif,
                ),
            )
            InkButton(
                text = "生成分享卡片",
                onClick = { onConfirm(snapshot) },
                modifier = Modifier.fillMaxWidth(),
                variant = InkButtonVariant.PRIMARY,
            )
        }
    }
}
