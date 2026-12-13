package io.legado.app.ui.book.manga.config

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.legado.app.ui.components.dialog.DialogPanel
import io.legado.app.ui.components.dialog.DialogSectionLabel
import io.legado.app.ui.components.dialog.DialogSliderRow

/**
 * 漫画颜色滤镜面板（对应旧 `dialog_manga_color_filter.xml`）。
 *
 * 旧链路口径（MangaColorFilterDialog.kt）：五条滑杆——亮度 l、红 r、绿 g、蓝 b、透明度 a，
 * 范围均为 0..255；任一滑杆拖动即回写配置并经宿主回调刷新漫画渲染；关闭时由宿主落库。
 *
 * 本组件只收纯展示状态与回调 lambda；配置实体、SP 落库与渲染刷新归宿主，不持 Context / VM / DAO。
 *
 * @param config 滤镜快照（r/g/b/a/l，0..255）。
 * @param onChange 任一滑杆取值变化时回传新配置。
 */
@Composable
fun MangaColorFilterPanel(
    config: MangaColorFilterConfig,
    onChange: (MangaColorFilterConfig) -> Unit,
) {
    DialogPanel {
        DialogSectionLabel("Color filter")

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DialogSliderRow(
                title = "Brightness",
                value = config.l,
                max = 255,
                onValueChange = { onChange(config.copy(l = it)) },
            )
            DialogSliderRow(
                title = "R",
                value = config.r,
                max = 255,
                onValueChange = { onChange(config.copy(r = it)) },
            )
            DialogSliderRow(
                title = "G",
                value = config.g,
                max = 255,
                onValueChange = { onChange(config.copy(g = it)) },
            )
            DialogSliderRow(
                title = "B",
                value = config.b,
                max = 255,
                onValueChange = { onChange(config.copy(b = it)) },
            )
            DialogSliderRow(
                title = "A",
                value = config.a,
                max = 255,
                onValueChange = { onChange(config.copy(a = it)) },
            )
        }
    }
}
