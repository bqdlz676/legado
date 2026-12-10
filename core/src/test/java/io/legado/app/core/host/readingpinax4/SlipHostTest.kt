package io.legado.app.core.host.readingpinax4

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingpinax4 木牍条数与栏距状态机纯 JVM 单测。
 *
 * 判据回源 W613 §C：slips [0,36]、gap [0,10]；tight = slips>=30（latch 不回落）；
 * spaced = gap>=7（可回落）；score = 0.55*(slips/36.0) + 0.45*(gap/10.0)。
 * 断言按字段全等比对；Double 断言带 delta 1e-6，permille 精确相等。
 */
class SlipHostTest {

    // 空态：score 0.0，permille 0，统计全零。
    @Test
    fun `readingpinax4 empty state score zero and permille zero`() {
        val host = SlipHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键集合与顺序：slips, gap, tight, spaced, scorePermille。
    @Test
    fun `readingpinax4 snapshot keys match model field order`() {
        val host = SlipHost()
        assertEquals(
            listOf("slips", "gap", "tight", "spaced", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Cut 正常路径：18/5 接受，无钳制，success 1，score 0.5 / 5000。
    @Test
    fun `readingpinax4 cut normal accepted without clamp`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Cut(18, 5))
        assertEquals(18, host.state().slips)
        assertEquals(5, host.state().gap)
        assertEquals(0.5, host.score(), 1e-6)
        assertEquals(5000, host.snapshot()["scorePermille"])
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["clampedCount"])
    }

    // Insert 正常路径：牍条数增量。
    @Test
    fun `readingpinax4 insert normal increases slips`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Cut(18, 5))
        host.dispatch(SlipEvent.Insert(6))
        assertEquals(24, host.state().slips)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // Widen 正常路径：栏距增量，7 起 spaced 置真。
    @Test
    fun `readingpinax4 widen normal increases gap`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Cut(18, 5))
        host.dispatch(SlipEvent.Widen(2))
        assertEquals(7, host.state().gap)
        assertTrue(host.state().spaced)
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Cut 负 slips 或负 gap，两条均被挡回，状态不动。
    @Test
    fun `readingpinax4 reject cut negative slips and gap`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Cut(-1, 5))
        host.dispatch(SlipEvent.Cut(18, -1))
        assertEquals(0, host.state().slips)
        assertEquals(0, host.state().gap)
        assertEquals(2, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 钳制上界：slips 30 + 20 钳到 36，tight 保持置真，clamped 1。
    @Test
    fun `readingpinax4 clamp upper slips on insert`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Cut(30, 7))
        host.dispatch(SlipEvent.Insert(20))
        assertEquals(36, host.state().slips)
        assertTrue(host.state().tight)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制下界：负 delta 合法，slips 12 - 50 钳到 0。
    @Test
    fun `readingpinax4 clamp lower slips on insert negative delta`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Cut(12, 4))
        host.dispatch(SlipEvent.Insert(-50))
        assertEquals(0, host.state().slips)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
        assertFalse(host.state().tight)
    }

    // 钳制上界：gap 5 + 10 钳到 10，spaced 置真。
    @Test
    fun `readingpinax4 clamp upper gap on widen`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Cut(18, 5))
        host.dispatch(SlipEvent.Widen(10))
        assertEquals(10, host.state().gap)
        assertTrue(host.state().spaced)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 钳制下界：负 delta 合法，gap 5 - 10 钳到 0。
    @Test
    fun `readingpinax4 clamp lower gap on widen negative delta`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Cut(18, 5))
        host.dispatch(SlipEvent.Widen(-10))
        assertEquals(0, host.state().gap)
        assertFalse(host.state().spaced)
        assertEquals(1, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：Insert(0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `readingpinax4 idempotent insert zero delta`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Insert(0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 幂等：Cut 与当前规格完全相等。
    @Test
    fun `readingpinax4 idempotent cut equal current`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Cut(18, 5))
        host.dispatch(SlipEvent.Cut(18, 5))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // latch 专项：tight 置真后降条数不回落，且只在置真那事件计 tightCount 一次。
    @Test
    fun `readingpinax4 latch tight never falls back and counted once`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Cut(30, 7))
        assertTrue(host.state().tight)
        assertTrue(host.state().spaced)
        assertEquals(1, host.statsSnapshot()["tightCount"])
        host.dispatch(SlipEvent.Cut(12, 4))
        assertTrue(host.state().tight)
        assertFalse(host.state().spaced)
        assertEquals(1, host.statsSnapshot()["tightCount"])
    }

    // spaced 回落：栏距降到 7 以下后 spaced 归 false（非 latch）。
    @Test
    fun `readingpinax4 spaced flag fallback`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Cut(18, 9))
        assertTrue(host.state().spaced)
        host.dispatch(SlipEvent.Cut(18, 3))
        assertFalse(host.state().spaced)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `readingpinax4 invariant event total equals breakdown`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Cut(18, 5))
        host.dispatch(SlipEvent.Insert(6))
        host.dispatch(SlipEvent.Widen(-8))
        host.dispatch(SlipEvent.Insert(0))
        host.dispatch(SlipEvent.Cut(-1, 0))
        host.dispatch(SlipEvent.Reset)
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：回到全零全 false，latch tight 一并解除。
    @Test
    fun `readingpinax4 reset restores empty clears latch`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Cut(30, 7))
        host.dispatch(SlipEvent.Reset)
        assertEquals(SlipModel(0, 0, false, false), host.state())
        assertEquals(0, host.snapshot()["tight"])
        assertEquals(0, host.snapshot()["spaced"])
    }

    // 空态 Reset 算幂等。
    @Test
    fun `readingpinax4 reset on empty is idempotent`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：Cut(30,7) → Cut(12,4) → Insert(-50)，slips 0、gap 4，score 0.18 / 1800。
    @Test
    fun `readingpinax4 multi event final score and snapshot`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Cut(30, 7))
        host.dispatch(SlipEvent.Cut(12, 4))
        host.dispatch(SlipEvent.Insert(-50))
        assertEquals(0, host.state().slips)
        assertEquals(4, host.state().gap)
        assertTrue(host.state().tight)
        assertFalse(host.state().spaced)
        assertEquals(0.18, host.score(), 1e-6)
        assertEquals(1800, host.snapshot()["scorePermille"])
    }

    // 主路径：Cut 设定 + Insert 增量两条合规事件各计一次成功，successCount=2。
    @Test
    fun `readingpinax4 success count accumulates on accepted events`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Cut(18, 5))
        host.dispatch(SlipEvent.Insert(6))
        assertEquals(2, host.statsSnapshot()["successCount"])
    }

    // 边界：Cut 下限 0/0 落基线，score 0、permille 0，tight / spaced 均不置真。
    @Test
    fun `readingpinax4 cut zero zero stays at baseline`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Cut(0, 0))
        assertEquals(0, host.state().slips)
        assertEquals(0, host.state().gap)
        assertFalse(host.state().tight)
        assertFalse(host.state().spaced)
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
    }

    @Test
    fun `readingpinax4 spaced persists across second gap submit and counts once`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Cut(18, 9))
        assertTrue(host.state().spaced)
        host.dispatch(SlipEvent.Cut(18, 8))
        assertTrue(host.state().spaced)
        assertEquals(1, host.statsSnapshot()["spacedCount"])
    }

    @Test
    fun `readingpinax4 spaced re-entry after fallback counts a second transition`() {
        val host = SlipHost()
        host.dispatch(SlipEvent.Cut(18, 9))
        host.dispatch(SlipEvent.Cut(18, 3))
        assertFalse(host.state().spaced)
        host.dispatch(SlipEvent.Cut(18, 9))
        assertTrue(host.state().spaced)
        assertEquals(2, host.statsSnapshot()["spacedCount"])
    }
}
