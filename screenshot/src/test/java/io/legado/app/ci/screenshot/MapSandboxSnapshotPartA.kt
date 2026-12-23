package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.map.crossing.engine.CampaignController
import io.legado.app.ui.map.crossing.shell.CrossingCampaignShell
import io.legado.app.ui.main.TerrainGlobeView
import io.legado.app.ui.main.TerrainTarget
import org.junit.Rule
import org.junit.Test

/**
 * 探索 / 地图域快照帧 · A 组（绢帛军图主视图 / 战役路径图层 / 3D 地形视图）。
 *
 * 出帧口径与 [ScreensSnapshotPartA] 一致：只灌真实控制器与空回调，不起数据库订阅、不跳转页面、
 * 不触平台服务；帧文件名由 Paparazzi 按 包名_类名_方法名 生成。
 *
 * 覆盖口径：
 *  - 主视图：明绢程序化底纹 + 石青水系 + 地形栅格同框；
 *  - 路径层：己方朱砂行军主线 + 暖金营寨棋子 + 渡口金柱；
 *  - 3D 地形：[TerrainGlobeView] 底盘与回落态；地形网格由后台 DEM 采样装配，静态 Paparazzi
 *    帧不保证拍到网格三角面，隆起真实渲染以真机 / 云端 CI 渲染为准（取舍见 `docs/研究/接线/接线-MP.md`）。
 */
class MapSandboxSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** 地图主视图：绢帛程序化底纹、地形栅格与石青水系同框。 */
    @Test
    fun `地图主视图 绢帛底与水系`() {
        paparazzi.snapshot {
            CrossingCampaignShell(controller = CampaignController.demo())
        }
    }

    /** 战役路径图层：朱砂行军主线压在绢底之上，暖金营寨棋子与渡口金柱同框。 */
    @Test
    fun `战役路径图层 朱砂主线金营寨`() {
        val controller = CampaignController.demo()
        repeat(2) { controller.step() }
        paparazzi.snapshot {
            CrossingCampaignShell(controller = controller)
        }
    }

    /** 3D 地形视图：底盘墨绢底 + 相机姿态契约；网格隆起装配口径见接线回执取舍节。 */
    @Test
    fun `3D 地形视图 底盘与回落态`() {
        paparazzi.snapshot {
            TerrainGlobeView(
                target = TerrainTarget(
                    lat = 34.27,
                    lng = 108.95,
                    zoom = 5,
                    label = "长安",
                    worldBranch = true,
                ),
                onUnavailable = {},
            )
        }
    }
}
