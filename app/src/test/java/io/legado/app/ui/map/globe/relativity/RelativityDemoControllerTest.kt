package io.legado.app.ui.map.globe.relativity

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 相对论四段序列控制器 + 装配器单测（纯 JVM，不引 Android / Compose）。
 *
 * 〔锚点口径〕读数断言对照冻结数据包 `app/src/main/assets/topics/relativity/`：
 * GPS 示范值 sr=-7.2087 / gr=45.6608 / net=38.4521 μs/日，与 derivation.json stages 一致；
 * 展示层只查 JSON，控制器不复算频差。
 */
class RelativityDemoControllerTest {

    private companion object {
        /** 与既有 globe 基准测试同范式：从 user.dir 向上找含相对论数据包的仓库根。 */
        fun repoRoot(): File {
            val cwd = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
            return generateSequence(cwd) { it.parentFile }
                .first { File(it, "app/src/main/assets/topics/relativity/satellites.json").isFile }
        }

        val fileReader = RelativityAssetReader { rel ->
            repoRoot().resolve("app/src/main/assets/$rel").readText()
        }

        const val GPS_SR = -7.2087
        const val GPS_GR = 45.6608
        const val GPS_NET = 38.4521
    }

    private fun load(): RelativityDataset = RelativityAssets.load(fileReader)

    // ─────────────────────────── 装配器：五件 JSON 归并 ───────────────────────────

    @Test
    fun `装配六星且 GPS 钟差与 derivation 示范值一致`() {
        val ds = load()
        assertEquals(6, ds.satellites.size)
        val gps = ds.satellite("gps") ?: error("GPS 缺件")
        assertEquals(GPS_SR, gps.clock.refSrUsPerDay, 1e-9)
        assertEquals(GPS_GR, gps.clock.refGrUsPerDay, 1e-9)
        assertEquals(GPS_NET, gps.clock.refNetUsPerDay, 1e-9)
        // 轨迹归并：GPS 120 点，可见圈中心角有值。
        assertTrue(gps.subsats.size >= 120)
        assertTrue((gps.footprintCentralAngleRad ?: 0.0) > 0.0)
    }

    @Test
    fun `derivation 四段口径齐整 段4 带文献对照`() {
        val ds = load()
        assertEquals(4, ds.stages.size)
        val fourth = ds.stage(4) ?: error("段4 缺件")
        assertEquals(38.5, fourth.literatureReferenceUsPerDay ?: 0.0, 1e-9)
        assertEquals(-0.0479, fourth.literatureDiffUsPerDay ?: 0.0, 1e-9)
        // 段1 参考钟示范值恒零。
        assertEquals(0.0, ds.stage(1)?.valueUsPerDay ?: 1.0, 1e-9)
    }

    @Test
    fun `晶振漂移口径独立陈列 不进相对论数值`() {
        val ds = load()
        assertTrue((ds.separation.driftPpm ?: 0.0) > 0.0)
        assertTrue(!ds.separation.rule.isNullOrBlank())
    }

    // ─────────────────────────── 控制器：四段序列状态机 ───────────────────────────

    @Test
    fun `默认选中 GPS 段1 段1 读数恒零`() {
        val controller = RelativityDemoController(load())
        assertEquals("gps", controller.selectedId)
        assertEquals(1, controller.stage)
        val rows = controller.rows()
        assertEquals(4, rows.size)
        assertEquals(0.0, rows[0].value, 1e-9)
        assertEquals(GPS_SR, rows[1].value, 1e-9)
        assertEquals(GPS_GR, rows[2].value, 1e-9)
        assertEquals(GPS_NET, rows[3].value, 1e-9)
    }

    @Test
    fun `下一段到段4 停住 上一段回段1 停住`() {
        val controller = RelativityDemoController(load())
        repeat(4) { controller.nextStage() }
        assertEquals(4, controller.stage)
        controller.nextStage()
        assertEquals(4, controller.stage)
        repeat(4) { controller.backStage() }
        assertEquals(1, controller.stage)
        controller.backStage()
        assertEquals(1, controller.stage)
    }

    @Test
    fun `暂停只冻结进度 不改段序与读数`() {
        val controller = RelativityDemoController(load())
        controller.togglePause()
        assertTrue(controller.paused)
        controller.tick(1f)
        // progress01 是 Float，delta 必须同型 Float：1e-6 是 Double，K2 直接报候选全不匹配。
        assertEquals(0f, controller.progress01, 1e-6f)
        controller.togglePause()
        assertFalse(controller.paused)
        controller.tick(10f)
        assertEquals(1f, controller.progress01, 1e-6f)
    }

    @Test
    fun `球面与平面同一控制器 四段读数逐位一致`() {
        val controller = RelativityDemoController(load())
        controller.switchMode(DemoMode.GLOBE)
        val globeRows = controller.rows().map { it.value }
        controller.switchMode(DemoMode.PLANAR)
        val planarRows = controller.rows().map { it.value }
        assertEquals(globeRows, planarRows)
    }

    @Test
    fun `切星回段1 未知星不选中`() {
        val controller = RelativityDemoController(load())
        controller.nextStage()
        controller.nextStage()
        controller.select("tiangong")
        assertEquals(1, controller.stage)
        assertEquals("tiangong", controller.selectedId)
        controller.select("no-such-satellite")
        assertEquals("tiangong", controller.selectedId)
    }

    @Test
    fun `空数据集兜底不崩 读数落零`() {
        val controller = RelativityDemoController(RelativityDataset.EMPTY)
        assertNull(controller.satellite)
        val rows = controller.rows()
        assertEquals(4, rows.size)
        assertTrue(rows.all { it.value == 0.0 })
    }
}
