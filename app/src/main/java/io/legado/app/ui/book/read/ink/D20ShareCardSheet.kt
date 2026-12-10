package io.legado.app.ui.book.read.ink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.legado.app.ui.card.ShareCard
import io.legado.app.ui.card.exportShareCardPng
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkHalfSheet
import kotlinx.coroutines.launch

/**
 * 分享卡预览半屏宿主（patch218 承接 D20-分享 残余）。
 *
 * 挂载位：既有 [InkReadActivity] Compose 面 / 既有半屏体系，不新建 Activity / Fragment。
 * 卡面直接渲染既有 [ShareCard]；截图经既有 Compose 图层通道 `rememberGraphicsLayer()` +
 * `toBitmap()` 取得；落盘委托既有 [exportShareCardPng]（MediaStore Downloads/落文卡片 或
 * 低版本目录降级链），本宿主不复制阴影 / 底色 / 编码 / 命名逻辑。
 *
 * 状态真值在 [D20SharePreviewState]；本件只做图层捕获、回调转发与按钮回显，不另存第二份
 * 卡面入参。无选中段时状态保持关闭，空态由既有分享面板承担。
 */
@Composable
fun D20ShareCardSheet(
    state: D20SharePreviewState,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val params = state.params

    InkHalfSheet(
        visible = state.visible,
        onDismiss = onDismiss,
        title = "分享卡片",
        modifier = modifier,
        content = {
            if (params == null) {
                InkEmptyState(message = "暂无选中文段，选中正文后可分享", compact = true)
                return@InkHalfSheet
            }
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // 卡面图层：截图目标挂在同一 graphicsLayer 上；尺寸由半屏内容槽宽度约束，
                // 高度 220dp 为书摘卡预览档，导出位图比例随图层实际布局。
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .graphicsLayer { graphicsLayer = layer },
                ) {
                    ShareCard(
                        text = params.text,
                        source = params.source,
                        vertical = params.vertical,
                        bg = params.bg,
                        sheetName = params.sheetName,
                        date = params.date,
                    )
                }

                InkButton(
                    text = if (state.status == D20SharePreviewStatus.EXPORTED) {
                        "已保存到 Download/落文卡片"
                    } else {
                        "保存为 PNG"
                    },
                    onClick = {
                        val request = state.beginExport() ?: return@InkButton
                        val bitmap = layer.toBitmap()
                        scope.launch {
                            val uri = exportShareCardPng(
                                context = context,
                                bitmap = bitmap,
                                book = request.bookName,
                                date = request.date,
                            )
                            state.onExportResult(uri?.toString())
                        }
                    },
                    enabled = state.canExport,
                    modifier = Modifier.fillMaxWidth(),
                    variant = InkButtonVariant.PRIMARY,
                )
            }
        },
    )
}
