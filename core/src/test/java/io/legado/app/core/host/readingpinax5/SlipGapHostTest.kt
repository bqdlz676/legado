package io.legado.app.core.host.readingpinax5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingpinax5 木牍条数与栏距状态机纯 JVM 单测。
 *
 * 判据回源 W616 §C：slips [0,32]、gap [0,8]；tight = slips>=26（latch 不回落）；
 * spaced = gap>=6（可回落）；even = slips>=16 且 gap<=2（组合条件，非 latch）；
 * score = 0.6*(slips/32.0) + 0.4*(gap/8.0)。
 * Double 断言带 delta 1e-6，permille 精确相等。
 */
class SlipGapHostTest {

    // 空态：score 0.0，permille 0，统计全零。
    @Test
    fun `readingpinax5 empty state score zero and permille zero`() {
        val host = SlipGapHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键集合与顺序：slips, gap, tight, spaced, even, scorePermille。
    @Test
    fun `readingpinax5 snapshot keys match model field order`() {
        val host = SlipGapHost()
        assertEquals(
            listOf("slips", "gap", "tight", "spaced", "even", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Cut 正常路径：10/3 接受，无钳制，success 1。
    @Test
    fun `readingpinax5 cut normal accepted without clamp`() {
        val host = SlipGapHost()
        host.dispatch(SlipGapEvent.Cut(10, 3))
        assertEquals(10, host.state().slips)
        assertEquals(3, host.state().gap)
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["clampedCount"])
    }

    // Insert 正常路径：牍条数增量。
    @Test
    fun `readingpinax5 insert normal increases slips`() {
        val host = SlipGapHost()
        host.dispatch(SlipGapEvent.Cut(10, 3))
        host.dispatch(SlipGapEvent.Insert(5))
        assertEquals(15, host.state().slips)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // Widen 正常路径：栏距增量。
    @Test
    fun `readingpinax5 widen normal increases gap`() {
        val host = SlipGapHost()
        host.dispatch(SlipGapEvent.Cut(10, 3))
        host.dispatch(SlipGapEvent.Widen(2))
        assertEquals(5, host.state().gap)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Cut 负 slips 或负 gap，两条均被挡回，状态不动。
    @Test
    fun `readingpinax5 reject cut negative slips and gap`() {
        val host = SlipGapHost()
        host.dispatch(SlipGapEvent.Cut(-1, 0))
        host.dispatch(SlipGapEvent.Cut(0, -1))
        assertEquals(0, host.state().slips)
        assertEquals(0, host.state().gap)
        assertEquals(2, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 钳制上界：slips 0 + 40 钳到 32，clamped 1。
    @Test
    fun `readingpinax5 clamp upper slips on insert`() {
        val host = SlipGapHost()
        host.dispatch(SlipGapEvent.Cut(0, 0))
        host.dispatch(SlipGapEvent.Insert(40))
        assertEquals(32, host.state().slips)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制下界：负 delta 合法，gap 8 - 10 钳到 0。
    @Test
    fun `readingpinax5 clamp lower gap on widen negative delta`() {
        val host = SlipGapHost()
        host.dispatch(SlipGapEvent.Cut(0, 8))
        host.dispatch(SlipGapEvent.Widen(-10))
        assertEquals(0, host.state().gap)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：Insert(0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `readingpinax5 idempotent insert zero delta`() {
        val host = SlipGapHost()
        host.dispatch(SlipGapEvent.Insert(0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // latch 置真：Cut(26,6) 置 tight，翻沿那一事件计 tightCount。
    @Test
    fun `readingpinax5 tight latch raised true`() {
        val host = SlipGapHost()
        host.dispatch(SlipGapEvent.Cut(26, 6))
        assertTrue(host.state().tight)
        assertTrue(host.state().spaced)
        assertEquals(1, host.statsSnapshot()["tightCount"])
    }

    // 单体 flag 置真：gap 拉到 6 置 spaced。
    @Test
    fun `readingpinax5 spaced raised true`() {
        val host = SlipGapHost()
        host.dispatch(SlipGapEvent.Cut(0, 0))
        host.dispatch(SlipGapEvent.Widen(6))
        assertTrue(host.state().spaced)
        assertEquals(1, host.statsSnapshot()["spacedCount"])
    }

    // 组合正面：16/2，slips>=16 且 gap<=2，even=true。
    @Test
    fun `readingpinax5 even true when slips enough gap narrow`() {
        val host = SlipGapHost()
        host.dispatch(SlipGapEvent.Cut(16, 2))
        assertTrue(host.state().even)
        assertFalse(host.state().tight)
        assertFalse(host.state().spaced)
        assertEquals(1, host.statsSnapshot()["evenCount"])
    }

    // 组合反面：26/6，gap 6>2，even=false。
    @Test
    fun `readingpinax5 even false when gap wide`() {
        val host = SlipGapHost()
        host.dispatch(SlipGapEvent.Cut(26, 6))
        assertFalse(host.state().even)
        assertEquals(0, host.statsSnapshot()["evenCount"])
    }

    // latch 专项 + 连续多事件：Cut(26,6) → Cut(16,2)；tight 不回落，spaced 回落，even=true，score 0.4 / 4000。
    @Test
    fun `readingpinax5 latch holds and spaced falls back multi event`() {
        val host = SlipGapHost()
        host.dispatch(SlipGapEvent.Cut(26, 6))
        assertTrue(host.state().tight)
        assertTrue(host.state().spaced)
        assertFalse(host.state().even)
        assertEquals(0.7875, host.score(), 1e-6)
        assertEquals(7875, host.snapshot()["scorePermille"])
        host.dispatch(SlipGapEvent.Cut(16, 2))
        assertTrue(host.state().tight)
        assertFalse(host.state().spaced)
        assertTrue(host.state().even)
        assertEquals(0.4, host.score(), 1e-6)
        assertEquals(4000, host.snapshot()["scorePermille"])
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `readingpinax5 invariant event total equals breakdown`() {
        val host = SlipGapHost()
        host.dispatch(SlipGapEvent.Cut(10, 3))
        host.dispatch(SlipGapEvent.Insert(5))
        host.dispatch(SlipGapEvent.Widen(-2))
        host.dispatch(SlipGapEvent.Insert(0))
        host.dispatch(SlipGapEvent.Cut(-1, 0))
        host.dispatch(SlipGapEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：回到全零全 false，latch 与三个 flag 一并清零。
    @Test
    fun `readingpinax5 reset restores empty and clears all flags`() {
        val host = SlipGapHost()
        host.dispatch(SlipGapEvent.Cut(26, 6))
        host.dispatch(SlipGapEvent.Reset)
        assertEquals(SlipGapModel(0, 0, false, false, false), host.state())
        assertEquals(0, host.snapshot()["tight"])
        assertEquals(0, host.snapshot()["spaced"])
        assertEquals(0, host.snapshot()["even"])
    }

    // 空态 Reset 算幂等。
    @Test
    fun `readingpinax5 reset on empty is idempotent`() {
        val host = SlipGapHost()
        host.dispatch(SlipGapEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：Cut(16,2) → Insert(10)，slips 26、gap 2，tight latch 抬真，even 保持。
    @Test
    fun `readingpinax5 multi event final score and snapshot`() {
        val host = SlipGapHost()
        host.dispatch(SlipGapEvent.Cut(16, 2))
        host.dispatch(SlipGapEvent.Insert(10))
        assertEquals(26, host.state().slips)
        assertEquals(2, host.state().gap)
        assertTrue(host.state().tight)
        assertTrue(host.state().even)
        assertEquals(1, host.statsSnapshot()["tightCount"])
    }

    // 主路径：Cut 设定 + Insert 增量两条合规事件各计一次成功，successCount=2。
    @Test
    fun `readingpinax5 success count accumulates on accepted events`() {
        val host = SlipGapHost()
        host.dispatch(SlipGapEvent.Cut(10, 3))
        host.dispatch(SlipGapEvent.Insert(5))
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // 边界：Cut 下限 0/0 落基线，score 0、permille 0，tight / spaced / even 均不置真。
    @Test
    fun `readingpinax5 cut zero zero stays at baseline`() {
        val host = SlipGapHost()
        host.dispatch(SlipGapEvent.Cut(0, 0))
        assertEquals(0, host.state().slips)
        assertEquals(0, host.state().gap)
        assertFalse(host.state().tight)
        assertFalse(host.state().spaced)
        assertFalse(host.state().even)
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
    }
}
