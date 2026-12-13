package io.legado.app.ci.screenshot

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.book.manga.config.MangaColorFilterConfig
import io.legado.app.ui.book.manga.config.MangaColorFilterPanel
import io.legado.app.ui.book.manga.config.MangaEpaperPanel
import io.legado.app.ui.book.manga.config.MangaFooterConfig
import io.legado.app.ui.book.manga.config.MangaFooterSettingPanel
import io.legado.app.ui.book.read.config.PageKeyPanel
import io.legado.app.ui.book.read.config.PageKeyState
import org.junit.Rule
import org.junit.Test

/**
 * 弹窗清退 · DXR 批次 A 帧（ retirement 回归锚点）。
 *
 * 出帧口径：只灌纯展示模型与空回调，不起 ViewModel / Room / 网络 / 路由 / Context；
 * 依赖宿主状态的入口一律空 lambda。每个组件形参只收状态数据类 + 回调 lambda。
 *
 * 本批锚定已接 Compose 并清退旧 XML 的四件：漫画颜色滤镜 / 墨水屏阈值 / 页脚配置 / 翻页键。
 * C 类新建组件（`SimulatedReadingDialog`、阅读标题/页眉页脚配置面板）落地后，帧追加到本文件。
 * 帧文件名由 Paparazzi 按 包名_类名_方法名 生成。
 */
class DialogRetireSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** 漫画颜色滤镜：亮度 + RGBA 五条滑杆（旧 `dialog_manga_color_filter.xml`）。 */
    @Test
    fun dxrMangaColorFilter() {
        paparazzi.snapshot {
            Centered {
                MangaColorFilterPanel(
                    config = MangaColorFilterConfig(r = 40, g = 20, b = 10, a = 255, l = 120),
                    onChange = {},
                )
            }
        }
    }

    /** 漫画墨水屏阈值：单条滑杆（旧 `dialog_manga_epaper.xml`）。 */
    @Test
    fun dxrMangaEpaper() {
        paparazzi.snapshot {
            Centered {
                MangaEpaperPanel(threshold = 150, onChange = {})
            }
        }
    }

    /** 漫画页脚配置：三组隐藏勾选 + 显隐 / 对齐单选（旧 `dialog_manga_footer_setting.xml`）。 */
    @Test
    fun dxrMangaFooterSetting() {
        paparazzi.snapshot {
            Centered {
                MangaFooterSettingPanel(
                    config = MangaFooterConfig(),
                    onChange = {},
                )
            }
        }
    }

    /** 翻页键：上一页 / 下一页两槽 + 恢复（旧 `dialog_page_key.xml`）。 */
    @Test
    fun dxrPageKey() {
        paparazzi.snapshot {
            Centered {
                PageKeyPanel(
                    state = PageKeyState(prev = "VolumeDown", next = "VolumeUp"),
                    onPrevChange = {},
                    onNextChange = {},
                    onReset = {},
                    onCancel = {},
                    onOk = {},
                )
            }
        }
    }

    @Composable
    private fun Centered(content: @Composable () -> Unit) {
        Box(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center) {
                content()
            }
        }
    }
}
