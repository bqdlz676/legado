package io.legado.app.ci.screenshot

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import io.legado.app.ui.map.sandbox.CameraRig
import io.legado.app.ui.map.sandbox.LatLng
import io.legado.app.ui.map.sandbox.MarchTrail
import io.legado.app.ui.map.sandbox.PowerLayer
import io.legado.app.ui.map.sandbox.SandboxScene
import io.legado.app.ui.map.sandbox.SandboxScreenHost
import io.legado.app.ui.map.sandbox.SeedSandbox
import io.legado.app.ui.map.sandbox.SyntheticTerrainElevation
import io.legado.app.ui.map.sandbox.TerrainElevation
import org.junit.Rule
import org.junit.Test
import kotlin.math.exp
import kotlin.math.abs

/**
 * 沙盘 3D 地形上屏快照帧 · A 组（隆起明暗主视图 / 战役路线叠加）。
 *
 * 出帧口径与 [MapSandboxSnapshotPartA] 一致：只灌真实模型与空回调，不起数据库订阅、
 * 不跳转页面、不触平台服务；帧文件名由 Paparazzi 按 包名_类名_方法名 生成。
 *
 * 覆盖口径：
 *  - 主视图：纯 JVM 高程网格同步装配上屏，坡面 Lambert 明暗可辨（山脊受光暖金、背坡绢帛暗面）；
 *  - 路线层：暖金行军尾迹折线贴地压在地形晕渲之上。
 *
 * 装配口径：DEM → 网格走 [io.legado.app.ui.map.sandbox.SandboxTerrainMeshBuilder] 同步纯函数，
 * 静态帧不依赖后台 DEM 解码；本帧注入确定性合成高程（对角山脊 + 缓丘），不读 assets。
 */
class Sandbox3DSnapshotPartA {

    @get:Rule
    val paparazzi = Paparazzi(deviceConfig = DeviceConfig.NEXUS_5)

    /** 地形主视图：山脊隆起明暗同框，绢帛暗底不白屏。 */
    @Test
    fun `地形主视图 山脉隆起明暗`() {
        paparazzi.snapshot {
            SandboxScreenHost(
                scene = sandboxScene(ridgeElevation(), trails = emptyList()),
                rig = CameraRig(focus = LatLng(35.6, 112.0)),
            )
        }
    }

    /** 战役路线叠加：暖金尾迹折线贴地，压在地形坡面晕渲之上。 */
    @Test
    fun `战役路线叠加 暖金尾迹贴地`() {
        paparazzi.snapshot {
            SandboxScreenHost(
                scene = sandboxScene(ridgeElevation(), trails = listOf(demoMarchTrail())),
                rig = CameraRig(focus = LatLng(35.6, 112.0)),
            )
        }
    }

    /** 合成高程场景：种子势力 / 城池 / 水系 / 关隘 + 注入高程与尾迹。 */
    private fun sandboxScene(elevation: TerrainElevation, trails: List<MarchTrail>): SandboxScene =
        SandboxScene(
            powers = PowerLayer(SeedSandbox.powers),
            cities = SeedSandbox.cities,
            rivers = SeedSandbox.rivers,
            sites = SeedSandbox.sites,
            chokes = SeedSandbox.chokes,
            trails = trails,
            elevation = elevation,
        )

    /** 演示行军尾迹：长安 → 函谷关 → 洛阳，粒子数落在 8–12 配额内。 */
    private fun demoMarchTrail(): MarchTrail = MarchTrail(
        id = "demo_march",
        points = listOf(
            LatLng(34.34, 108.94),
            LatLng(34.63, 110.94),
            LatLng(34.62, 112.45),
        ),
        particleCount = 10,
    )

    /**
     * 确定性合成高程：16×16 灰度补丁，对角山脊（u≈v 一线隆起）+ 东南缓丘。
     * 包围盒对齐网格半宽 6°（focus 35.6 / 112.0 → lat 29.6–41.6，lng 106–118）；
     * 不读 assets、不挂后台解码，静态帧可直接拍到三角面明暗。
     */
    private fun ridgeElevation(): TerrainElevation {
        val w = 16
        val h = 16
        val gray = IntArray(w * h)
        for (r in 0 until h) {
            for (c in 0 until w) {
                val u = c / (w - 1.0)
                val v = r / (h - 1.0)
                val ridge = (1.0 - abs(u - v) * 2.0).coerceAtLeast(0.0)
                val bump = exp(-((u - 0.62) * (u - 0.62) + (v - 0.4) * (v - 0.4)) * 6.0)
                val g = (120 + 110 * ridge + 60 * bump).toInt().coerceIn(0, 255)
                gray[r * w + c] = g
            }
        }
        return SyntheticTerrainElevation.fromGray8(
            gray, w, h,
            minX = 106.0, maxX = 118.0,
            minY = 29.6, maxY = 41.6,
        )
    }
}
