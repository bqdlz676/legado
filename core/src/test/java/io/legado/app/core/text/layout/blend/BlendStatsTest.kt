package io.legado.app.core.text.layout.blend

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BlendStats] 统计口径与输入一致性单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件口径：层数 / 空层 / 模式次数 / 五类标记 / 亮度与极值全部与手算快照一致；
 * 空链给零统计，不拿空除。
 */
class BlendStatsTest {

    private companion object {
        /** 亮度浮点比对余量。 */
        const val EPS: Double = 1e-9
    }

    /** ⑪统计与输入一致：三层（一不透、一空层、一半透且模式名非法）逐项对账。 */
    @Test
    fun `统计口径与合成输入一致`() {
        val layers = listOf(
            Layer.of(listOf(200, 100, 50), 1.0, BlendMode.NORMAL),
            Layer.of(listOf(0, 0, 0), 0.0, BlendMode.NORMAL),
            Layer.parse(listOf(50, 150, 250), 0.5, "BILINEAR"),
        )
        val result = Stack().stack(listOf(100, 100, 100), layers)
        val stats = BlendStats.summarize(result)

        assertEquals(3, stats.layerCount)
        assertEquals(2, stats.appliedCount)
        assertEquals(1, stats.skippedEmpty)
        assertEquals(1, stats.opaque)
        assertEquals(0, stats.transparent)
        assertEquals(0, stats.clamped)
        assertEquals(1, stats.invalid)
        assertEquals(0, stats.overCap)
        assertEquals(mapOf(BlendMode.NORMAL to 2), stats.modeUsage)

        // 第二层半透：(200,100,50) 与 (50,150,250) 各半 → (125,125,150)。
        assertEquals(listOf(125, 125, 150), result.rgb)
        assertEquals(125, stats.darkestChannel)
        assertEquals(150, stats.brightestChannel)
        assertNotNull(stats.averageLuminance)
        assertEquals(400.0 / 3.0 / 255.0, stats.averageLuminance!!, EPS)
    }

    /** 空链统计全零：亮度 0、极值 0，不抛除零。 */
    @Test
    fun `空链统计全零`() {
        val result = Stack().stack(listOf(10, 20, 30), emptyList())
        val stats = BlendStats.summarize(result)
        assertEquals(0, stats.layerCount)
        assertEquals(0, stats.appliedCount)
        assertEquals(0, stats.skippedEmpty)
        assertEquals(0, stats.darkestChannel)
        assertEquals(0, stats.brightestChannel)
        assertNull(stats.averageLuminance)
    }
}
