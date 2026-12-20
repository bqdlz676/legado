package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.typo.typeface.TypographyTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState

/**
 * D20 书摘分享面板（交付 4 壳层接线）。
 *
 * 卡面入参快照只取既有预览状态机 [D20SharePreviewState.params]，面板不另算一份；
 * 截图 / 导出仍走既有卡片链路，本面板不持 Bitmap、不造第二套卡片几何。
 *
 * 兜底：无选中文段时状态机保持 CLOSED、[D20SharePreviewState.params] 为 `null`，
 * 展示空态且不产出空卡。
 */
@Composable
fun D20SharePanel(
    state: D20ShareEntryState,
    preview: D20SharePreviewState,
    onConfirm: (ShareExportRequest) -> Unit,
    onPickBatch: () -> Unit,
    modifier: Modifier = Modifier,
) {
    D20PanelColumn(modifier) {
        D20SectionTitle("书摘分享")
        // X89 多选摘录入口：划线 / 书签多选出卡，不依赖当前选中文段；无书摘时清单半屏自身出空态。
        InkButton(
            text = "多选摘录出卡",
            onClick = onPickBatch,
            modifier = Modifier.fillMaxWidth(),
            variant = InkButtonVariant.SECONDARY,
        )
        val snapshot = preview.params
        if (snapshot == null) {
            InkEmptyState(message = "暂无选中文段，选中正文后可分享", compact = true)
            return@D20PanelColumn
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BasicText(
                text = snapshot.text,
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontSize = ComponentTokens.fontSize15,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                ),
            )
            BasicText(
                text = snapshot.source,
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontSize = ComponentTokens.fontSize12,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                ),
            )
            // 已导出回执：既有导出函数回灌的可访问 Uri 串；未导出 / 失败保持为空不显示。
            preview.exportedUri?.let { uri ->
                BasicText(
                    text = uri,
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = ComponentTokens.fontSize12,
                        fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                    ),
                )
            }
            InkButton(
                text = when (preview.status) {
                    D20SharePreviewStatus.EXPORTING -> "导出中…"
                    D20SharePreviewStatus.EXPORTED -> "已导出"
                    D20SharePreviewStatus.FAILED -> "重试导出"
                    D20SharePreviewStatus.READY -> "生成分享卡片"
                    D20SharePreviewStatus.CLOSED -> "生成分享卡片"
                },
                onClick = {
                    val request = preview.beginExport()
                    if (request != null) onConfirm(request)
                },
                modifier = Modifier.fillMaxWidth(),
                variant = InkButtonVariant.PRIMARY,
                enabled = preview.canExport,
                loading = preview.status == D20SharePreviewStatus.EXPORTING,
            )
        }
    }
}
