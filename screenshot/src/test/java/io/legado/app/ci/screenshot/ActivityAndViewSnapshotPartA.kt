package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.rss.source.edit.ink.RssSourceEditShell
import org.junit.Rule
import org.junit.Test

/**
 * Activity / 视图层快照帧 · A 组。
 *
 * 出帧口径与 [ScreensSnapshotPartB] 一致：只灌展示模型与空回调，不起数据库订阅、
 * 不跳转页面、不触平台服务；参数名 / 类型 / 必填逐项对齐主源签名。本批旧壳宿主尚未
 * 切换，新增帧仅覆盖已 Compose 化、且此前缺口未出帧的新侧承接件。
 */
class ActivityAndViewSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** RSS 订阅源编辑壳 · 新建空源态（表单字段空、顶栏粘贴 / 导入 / 保存动作就位）。 */
    @Test
    fun rssSourceEditShellEmpty() {
        paparazzi.snapshot {
            RssSourceEditShell(
                source = null,
                onSave = {},
                onPaste = {},
                onImport = {},
                onBack = {},
            )
        }
    }
}
