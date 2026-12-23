package io.legado.app.ui.book.manga.config

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.components.dialog.DialogCheckRow
import io.legado.app.ui.components.dialog.DialogGhostButton
import io.legado.app.ui.components.dialog.DialogPanel
import io.legado.app.ui.components.dialog.DialogRadioOption
import io.legado.app.ui.components.dialog.DialogSectionLabel
import io.legado.app.ui.widget.ReaderInfoBarView

/**
 * 漫画页脚配置面板（对应旧 `dialog_manga_footer_setting.xml`）。
 *
 * 旧链路口径（MangaFooterSettingDialog.kt）：
 * - 三组隐藏勾选：章节文案 / 章节 / 章节名称；页数文案 / 页数；总进度文案 / 总进度；
 * - 页脚显隐单选（显示 / 隐藏）；页脚对齐单选（靠左 / 居中）；
 * - 任一变更即回写配置并经事件总线刷新漫画页脚，关闭时由宿主落库。
 *
 * 本组件只收纯展示状态与回调 lambda；配置实体、事件总线与落库归宿主。
 *
 * @param config 页脚配置快照。
 * @param onChange 任一勾选 / 单选变化时回传新配置。
 * @param onReset 「恢复默认」回调；null 时不渲染重置键。
 */
@Composable
fun MangaFooterSettingPanel(
    config: MangaFooterConfig,
    onChange: (MangaFooterConfig) -> Unit,
    onReset: (() -> Unit)? = null,
) {
    DialogPanel {
        DialogSectionLabel(stringResource(R.string.manga_footer_title))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 章节和文案隐藏
            DialogSectionLabel(stringResource(R.string.manga_footer_chapter_group))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DialogCheckRow(
                    label = stringResource(R.string.manga_footer_chapter_label),
                    checked = config.hideChapterLabel,
                    onCheckedChange = { onChange(config.copy(hideChapterLabel = it)) },
                )
                DialogCheckRow(
                    label = stringResource(R.string.manga_footer_chapter),
                    checked = config.hideChapter,
                    onCheckedChange = { onChange(config.copy(hideChapter = it)) },
                )
                DialogCheckRow(
                    label = stringResource(R.string.manga_footer_chapter_name),
                    checked = config.hideChapterName,
                    onCheckedChange = { onChange(config.copy(hideChapterName = it)) },
                )
            }

            // 页数和文案隐藏
            DialogSectionLabel(stringResource(R.string.manga_footer_page_group))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DialogCheckRow(
                    label = stringResource(R.string.manga_footer_page_label),
                    checked = config.hidePageNumberLabel,
                    onCheckedChange = { onChange(config.copy(hidePageNumberLabel = it)) },
                )
                DialogCheckRow(
                    label = stringResource(R.string.manga_footer_page),
                    checked = config.hidePageNumber,
                    onCheckedChange = { onChange(config.copy(hidePageNumber = it)) },
                )
            }

            // 总进度和文案隐藏
            DialogSectionLabel(stringResource(R.string.manga_footer_progress_group))
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                DialogCheckRow(
                    label = stringResource(R.string.manga_footer_progress_label),
                    checked = config.hideProgressRatioLabel,
                    onCheckedChange = { onChange(config.copy(hideProgressRatioLabel = it)) },
                )
                DialogCheckRow(
                    label = stringResource(R.string.manga_footer_progress),
                    checked = config.hideProgressRatio,
                    onCheckedChange = { onChange(config.copy(hideProgressRatio = it)) },
                )
            }

            // 页脚显隐
            DialogSectionLabel(stringResource(R.string.manga_footer_config))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DialogRadioOption(
                    label = stringResource(R.string.manga_footer_show),
                    selected = !config.hideFooter,
                    onClick = { onChange(config.copy(hideFooter = false)) },
                )
                DialogRadioOption(
                    label = stringResource(R.string.manga_footer_hide),
                    selected = config.hideFooter,
                    onClick = { onChange(config.copy(hideFooter = true)) },
                )
            }

            // 页脚对齐
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                DialogRadioOption(
                    label = stringResource(R.string.manga_footer_align_left),
                    selected = config.footerOrientation == ReaderInfoBarView.ALIGN_LEFT,
                    onClick = { onChange(config.copy(footerOrientation = ReaderInfoBarView.ALIGN_LEFT)) },
                )
                DialogRadioOption(
                    label = stringResource(R.string.manga_footer_align_center),
                    selected = config.footerOrientation == ReaderInfoBarView.ALIGN_CENTER,
                    onClick = { onChange(config.copy(footerOrientation = ReaderInfoBarView.ALIGN_CENTER)) },
                )
            }

            if (onReset != null) {
                DialogGhostButton(
                    text = stringResource(R.string.manga_reset_default),
                    onClick = onReset,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                )
            }
        }
    }
}
