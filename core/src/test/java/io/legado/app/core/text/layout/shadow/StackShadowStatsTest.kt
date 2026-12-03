package io.legado.app.core.text.layout.shadow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 双影拼装与统计单测（纯 JVM，只用 org.junit 与同包类型）。
 *
 * 覆盖派单 ⑥⑦⑧⑩⑪：密度缺省钳制、透明度随层级单调且封顶、环境影方向随光向角分解、
 * 累积不透明度 over 公式且钳 1、统计与输入逐项对账；附空列表兜底与批次汇总边界用例。
 */
class StackShadowStatsTest {

    @Test
    fun `⑥densityScale 非正钳到 1 并标 clamped`() {
        val elevation = Elevation.of(level = 2)

        val negative = StackShadow.stack(level = 2, elevation = elevation, densityScale = -0.5, keyLightDeg = 90.0)
        assertTrue(negative.densityClamped)

        val zero = StackShadow.stack(level = 2, elevation = elevation, densityScale = 0.0, keyLightDeg = 90.0)
        assertTrue(zero.densityClamped)

        val normal = StackShadow.stack(level = 2, elevation = elevation, densityScale = 1.5, keyLightDeg = 90.0)
        assertFalse(normal.densityClamped)
    }

    @Test
    fun `⑦透明度随层级单调递增且不超上限`() {
        val caps = List(Elevation.MAX_LEVEL + 1) { level ->
            val elevation = Elevation.of(level = level)
            val stack = StackShadow.stack(level = level, elevation = elevation, densityScale = 1.0, keyLightDeg = 90.0)
            stack.contact.alpha
        }

        for (level in 0..Elevation.MAX_LEVEL) {
            assertTrue("第 $level 层透明度应在上限内", caps[level] <= StackShadow.DEFAULT_ALPHA_CAP + 1e-12)
            if (level > 0) {
                assertTrue("第 $level 层不应低于上一层", caps[level] >= caps[level - 1] - 1e-12)
            }
        }
        assertEquals(0.0, caps[0], 1e-12)
        assertEquals(StackShadow.DEFAULT_ALPHA_CAP, caps[Elevation.MAX_LEVEL], 1e-12)

        val top = Elevation.of(level = Elevation.MAX_LEVEL)
        val topStack = StackShadow.stack(level = Elevation.MAX_LEVEL, elevation = top, densityScale = 1.0, keyLightDeg = 90.0)
        assertTrue(topStack.ambient.alpha <= topStack.contact.alpha + 1e-12)
    }

    @Test
    fun `⑧环境影方向随 keyLightDeg 分解`() {
        val elevation = Elevation.of(level = 3, baseOffsetPx = 4, offsetPerLevel = 2, blurPerLevel = 4)

        val fromRight = StackShadow.stack(level = 3, elevation = elevation, densityScale = 1.0, keyLightDeg = 0.0)
        assertTrue(fromRight.ambient.dx < 0.0)
        assertEquals(0.0, fromRight.ambient.dy, 1e-9)

        val fromTop = StackShadow.stack(level = 3, elevation = elevation, densityScale = 1.0, keyLightDeg = 90.0)
        assertEquals(0.0, fromTop.ambient.dx, 1e-9)
        assertTrue(fromTop.ambient.dy < 0.0)

        val fromLeft = StackShadow.stack(level = 3, elevation = elevation, densityScale = 1.0, keyLightDeg = 180.0)
        assertTrue(fromLeft.ambient.dx > 0.0)
        assertEquals(0.0, fromLeft.ambient.dy, 1e-9)

        // 三个方向的环境影偏移互不相同，方向角确实参与了分解。
        assertFalse(fromRight.ambient.dx == fromTop.ambient.dx && fromRight.ambient.dy == fromTop.ambient.dy)
    }

    @Test
    fun `⑩累积不透明度按 over 公式且钳 1`() {
        assertEquals(0.75, ShadowStats.combineAlpha(listOf(0.5, 0.5)), 1e-12)
        assertEquals(0.992, ShadowStats.combineAlpha(listOf(0.8, 0.8, 0.8)), 1e-12)
        assertEquals(0.0, ShadowStats.combineAlpha(emptyList()), 1e-12)

        // 越界 alpha 兜端点：两个 2.0 钳成 1.0，叠合为 1。
        assertEquals(1.0, ShadowStats.combineAlpha(listOf(2.0, 2.0)), 1e-12)
        assertTrue(ShadowStats.combineAlpha(listOf(0.9, 0.9, 0.9, 0.9, 0.9)) <= 1.0)
    }

    @Test
    fun `⑪统计与输入逐项一致`() {
        val elevation = Elevation.of(level = 3, baseOffsetPx = 2, offsetPerLevel = 1, blurPerLevel = 2)
        val stack = StackShadow.stack(level = 3, elevation = elevation, densityScale = 1.0, keyLightDeg = 90.0)
        val stats = ShadowStats.from(elevation, stack)

        assertEquals(2, stats.layerCount)
        assertEquals(0, stats.flatCount)
        assertEquals(0, stats.clampedCount)
        assertEquals(11, stats.maxBlurPx)
        assertEquals(8, stats.maxOffsetPx)

        val expectedAlpha = ShadowStats.combineAlpha(stack.layers.map { it.alpha })
        assertEquals(expectedAlpha, stats.accumulatedAlpha, 1e-12)
        assertTrue(stats.accumulatedAlpha in 0.0..1.0)

        // 批次汇总：层数 / 次数累加，极值取大，合透明度按 over 再叠。
        val summary = ShadowStats.summarize(listOf(stats, stats))
        assertEquals(4, summary.layerCount)
        assertEquals(11, summary.maxBlurPx)
        assertEquals(8, summary.maxOffsetPx)
        assertEquals(ShadowStats.combineAlpha(listOf(stats.accumulatedAlpha, stats.accumulatedAlpha)), summary.accumulatedAlpha, 1e-12)
    }
}
