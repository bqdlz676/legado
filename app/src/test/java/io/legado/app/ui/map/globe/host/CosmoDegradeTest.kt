package io.legado.app.ui.map.globe.host

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 道相性能降级阶梯单测（切片-27 冲突 20、§4.5 第 4 条；纯 JVM，无计时器无线程）。
 *
 * 覆盖：预算内帧不降级；连续 3 帧超预算逐级进档（锚点 → 物候线 → 卦条静态 → 光晕单层）；
 * 档位到底保持；单帧超支后回预算内清零连续计数，不偷跑降级。
 */
class CosmoDegradeTest {

    private companion object {
        /** 超预算帧：30ms > FRAME_BUDGET_MS 16ms。 */
        const val OVER_DT: Double = 0.030

        /** 预算内帧：10ms。 */
        const val HEALTHY_DT: Double = 0.010
    }

    @Test
    fun `预算内帧全显不降级`() {
        val degrade = CosmoDegrade()
        repeat(5) { degrade.recordFrame(HEALTHY_DT) }
        assertEquals(CosmoDegrade.Level.L0, degrade.level)
        assertFalse(degrade.level.anchorsHidden)
    }

    @Test
    fun `连续三帧超预算隐五方锚点`() {
        val degrade = CosmoDegrade()
        repeat(3) { degrade.recordFrame(OVER_DT) }
        assertEquals(CosmoDegrade.Level.L1, degrade.level)
        assertTrue(degrade.level.anchorsHidden)
        assertFalse(degrade.level.houLineHidden)
    }

    @Test
    fun `再超三帧隐物候锋线`() {
        val degrade = CosmoDegrade()
        repeat(6) { degrade.recordFrame(OVER_DT) }
        assertEquals(CosmoDegrade.Level.L2, degrade.level)
        assertTrue(degrade.level.houLineHidden)
        assertFalse(degrade.level.stripStatic)
    }

    @Test
    fun `再超三帧卦条静态高亮`() {
        val degrade = CosmoDegrade()
        repeat(9) { degrade.recordFrame(OVER_DT) }
        assertEquals(CosmoDegrade.Level.L3, degrade.level)
        assertTrue(degrade.level.stripStatic)
        assertFalse(degrade.level.singleGlow)
    }

    @Test
    fun `再超三帧光晕单层且到底保持`() {
        val degrade = CosmoDegrade()
        repeat(15) { degrade.recordFrame(OVER_DT) }
        assertEquals(CosmoDegrade.Level.L4, degrade.level)
        assertTrue(degrade.level.singleGlow)
        // 已到底：再多帧不越界。
        repeat(6) { degrade.recordFrame(OVER_DT) }
        assertEquals(CosmoDegrade.Level.L4, degrade.level)
    }

    @Test
    fun `单帧超支后回预算内清零连续计数`() {
        val degrade = CosmoDegrade()
        degrade.recordFrame(OVER_DT)
        degrade.recordFrame(HEALTHY_DT)
        repeat(2) { degrade.recordFrame(OVER_DT) }
        assertEquals(CosmoDegrade.Level.L0, degrade.level)
    }
}
