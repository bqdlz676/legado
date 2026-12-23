package io.legado.app.ui.book.read.ink

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.legado.app.R
import io.legado.app.ui.book.read.config.ReadStyleConfigPanel
import io.legado.app.ui.components.InkHalfSheet

/**
 * 正文样式半屏面板宿主（承接件壳层）。
 *
 * 复用壳内既有 [InkHalfSheet] 半屏容器；面板主体为 [ReadStyleConfigPanel]（四条滑杆：
 * 正文行距 / 标题行距 / 标题数字间距 / 提示字号）。拖动回写配置后经 [onStyleChanged]
 * 交宿主走壳内既有样式变更 / 重组路径刷新正文；面板关闭由宿主收口并落盘持久化。
 *
 * 本件不持 Activity / View 引用，不另存草稿进度；初值自 `ReadBookConfig` / `ReadTipConfig` 现读。
 *
 * @param visible 面板在场态；false 时不组合遮罩与面板。
 * @param onDismiss 遮罩 / 返回 / 下拉关闭请求；宿主在此收口开合并持久化配置。
 * @param onStyleChanged 每条滑杆回写配置后触发，宿主据此触发正文重组。
 */
@Composable
fun InkStylePanelSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onStyleChanged: () -> Unit,
) {
    if (!visible) return

    // 返回键层级裁决：面板在场先关面板，不落到 Activity 退出阅读（与 InkContentEditSheet 同口径）。
    BackHandler(enabled = visible) { onDismiss() }

    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = stringResource(R.string.reader_body_style),
        dialog = true,
        content = {
            ReadStyleConfigPanel(onStyleChanged = onStyleChanged)
        },
    )
}
