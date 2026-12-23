package io.legado.app.ui.book.read.headerfooter

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import io.legado.app.ui.components.InkHalfSheet

/**
 * 页眉 / 页脚面板半屏宿主（X113，阅读页 chrome 开合壳件）。
 *
 * 与既有 `typography/TypographyPanelSheet` 同口径：复用壳内既有 [InkHalfSheet] 半屏容器
 * （遮罩 / 金杠 / 圆角 / 弹簧动效单源在组件库），面板主体为 [HeaderFooterPanel]。
 * 开关 / 勾选 / 步进回写配置后经 [onStyleChanged] 交宿主走壳内既有样式变更 / 重组路径刷新正文；
 * 面板关闭由宿主收口并落盘持久化。
 *
 * 本件不持 Activity / View 引用，不另存草稿进度；初值自 `ReadBookConfig` / `ReadTipConfig` 现读。
 *
 * @param visible 面板在场态；false 时不组合遮罩与面板。
 * @param onDismiss 遮罩 / 返回 / 下拉关闭请求；宿主在此收口开合并持久化配置。
 * @param onStyleChanged 每条配置值回写后触发，宿主据此触发正文重组。
 */
@Composable
fun HeaderFooterPanelSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onStyleChanged: () -> Unit,
) {
    if (!visible) return

    // 返回键层级裁决：面板在场先关面板，不落到 Activity 退出阅读（与排版面板同口径）。
    BackHandler(enabled = visible) { onDismiss() }

    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        title = "页眉页脚",
        dialog = true,
        content = {
            HeaderFooterPanel(onStyleChanged = onStyleChanged)
        },
    )
}
