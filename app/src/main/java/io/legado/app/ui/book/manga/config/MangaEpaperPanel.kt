package io.legado.app.ui.book.manga.config

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.components.dialog.DialogGhostButton
import io.legado.app.ui.components.dialog.DialogPanel
import io.legado.app.ui.components.dialog.DialogSectionLabel
import io.legado.app.ui.components.dialog.DialogSliderRow

/**
 * 漫画墨水屏阈值面板（对应旧 `dialog_manga_epaper.xml`）。
 *
 * 旧链路口径（MangaEpaperDialog.kt）：单条滑杆，范围 0..255，取值为墨水屏二值化阈值；
 * 拖动即经宿主回调刷新，关闭时由宿主落库。
 *
 * 本组件只收纯展示状态与回调 lambda；配置实体与落库归宿主。
 *
 * @param threshold 当前阈值（0..255）。
 * @param onChange 阈值变化时回传新值。
 * @param onReset 「恢复默认」回调；null 时不渲染重置键。
 */
@Composable
fun MangaEpaperPanel(
    threshold: Int,
    onChange: (Int) -> Unit,
    onReset: (() -> Unit)? = null,
) {
    DialogPanel {
        DialogSectionLabel(stringResource(R.string.manga_epaper_setting))

        Column(modifier = Modifier.fillMaxWidth()) {
            DialogSliderRow(
                title = stringResource(R.string.manga_epaper_threshold),
                value = threshold,
                max = 255,
                valueLabel = "$threshold / 255",
                onValueChange = onChange,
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
