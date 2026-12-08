package io.legado.app.core.host.readingchartarium4

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingchartarium4 图表厅状态机纯 JVM 单测。
 *
 * 判据回源 W615 §C：sheets [0,42]、margin [0,14]、seal [0,6]；
 * packed = sheets>=34（latch 不回落）；wideMargin = margin>=10、sealed = seal>=4（均可回落）；
 * score = 0.5*(sheets/42.0) + 0.3*(margin/14.0) + 0.2*(seal/6.0)，不受 latch 影响。
 * 断言按字段全等比对，改坏即红。
 */
class SheetSealHostTest {

    // 空态：score 0.0，permille 0，事件总数 0，键序与 Model 字段一致。
    @Test
    fun `seal4 empty state score zero and keys`() {
        val host = SheetSealHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("sheets", "margin", "seal", "packed", "wideMargin", "sealed", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Stock 正常路径：20/6/2 接受，无钳制，success 1，三 flag 皆假。
    @Test
    fun `seal4 stock normal accepted without clamp`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Stock(20, 6, 2))
        assertEquals(20, host.state().sheets)
        assertEquals(6, host.state().margin)
        assertEquals(2, host.state().seal)
        assertFalse(host.state().packed)
        assertFalse(host.state().wideMargin)
        assertFalse(host.state().sealed)
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["clampedCount"])
    }

    // Add 正常路径：sheets 加增量。
    @Test
    fun `seal4 add normal increases sheets`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Stock(10, 4, 1))
        host.dispatch(SheetSealEvent.Add(8))
        assertEquals(18, host.state().sheets)
    }

    // Inset 正常路径：margin 加增量。
    @Test
    fun `seal4 inset normal increases margin`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Stock(10, 4, 1))
        host.dispatch(SheetSealEvent.Inset(4))
        assertEquals(8, host.state().margin)
    }

    // Press 正常路径：seal 加增量。
    @Test
    fun `seal4 press normal increases seal`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Stock(10, 4, 1))
        host.dispatch(SheetSealEvent.Press(1))
        assertEquals(2, host.state().seal)
    }

    // 拒绝：Stock 负 sheets，状态与计数不动。
    @Test
    fun `seal4 reject negative sheets`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Stock(-1, 5, 3))
        assertEquals(0, host.state().sheets)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Stock 负 seal。
    @Test
    fun `seal4 reject negative seal`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Stock(4, 5, -1))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.state().seal)
    }

    // 钳制上界：sheets 钳 42、margin 钳 14、seal 钳 6，三个事件各计 clamped。
    @Test
    fun `seal4 clamp upper bounds`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Add(100))
        host.dispatch(SheetSealEvent.Inset(100))
        host.dispatch(SheetSealEvent.Press(100))
        assertEquals(42, host.state().sheets)
        assertEquals(14, host.state().margin)
        assertEquals(6, host.state().seal)
        assertEquals(3, host.statsSnapshot()["clampedCount"])
    }

    // 钳制下界：负增量把三个字段都钳回 0。
    @Test
    fun `seal4 clamp lower bounds`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Stock(34, 10, 4))
        host.dispatch(SheetSealEvent.Add(-100))
        host.dispatch(SheetSealEvent.Inset(-100))
        host.dispatch(SheetSealEvent.Press(-100))
        assertEquals(0, host.state().sheets)
        assertEquals(0, host.state().margin)
        assertEquals(0, host.state().seal)
        assertEquals(3, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：空态 Add(0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `seal4 idempotent zero delta add`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Add(0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // latch 置真：sheets>=34 且 margin>=10、seal>=4，packedCount 只计这一事件。
    @Test
    fun `seal4 latch packed set true`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Stock(34, 10, 4))
        assertTrue(host.state().packed)
        assertTrue(host.state().wideMargin)
        assertTrue(host.state().sealed)
        assertEquals(1, host.statsSnapshot()["packedCount"])
        assertEquals(0.752381, host.score(), 1e-6)
        assertEquals(7524, host.snapshot()["scorePermille"])
    }

    // wideMargin 置真：margin 达到 10 守卫回读为 true，wideMarginCount +1。
    @Test
    fun `seal4 wide margin flag set true`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Stock(20, 10, 2))
        assertTrue(host.state().wideMargin)
        assertEquals(1, host.statsSnapshot()["wideMarginCount"])
    }

    // sealed 置真：seal 达到 4 守卫回读为 true，sealedCount +1。
    @Test
    fun `seal4 sealed flag set true`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Stock(20, 6, 4))
        assertTrue(host.state().sealed)
        assertEquals(1, host.statsSnapshot()["sealedCount"])
    }

    // latch 不回落：高册页叠满后降到 8/4/1，packed 仍为 true；wideMargin/sealed 回落。
    @Test
    fun `seal4 packed latch holds while others fall back`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Stock(34, 10, 4))
        host.dispatch(SheetSealEvent.Stock(8, 4, 1))
        assertTrue(host.state().packed)
        assertFalse(host.state().wideMargin)
        assertFalse(host.state().sealed)
        assertEquals(1, host.statsSnapshot()["packedCount"])
        assertEquals(0.214286, host.score(), 1e-6)
        assertEquals(2143, host.snapshot()["scorePermille"])
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `seal4 invariant event total equals breakdown`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Stock(20, 6, 2))
        host.dispatch(SheetSealEvent.Add(0))
        host.dispatch(SheetSealEvent.Stock(-1, 5, 3))
        host.dispatch(SheetSealEvent.Inset(4))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原并清 latch：置真再 Reset，回到全零全 false。
    @Test
    fun `seal4 reset restores empty and clears latch`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Stock(34, 10, 4))
        host.dispatch(SheetSealEvent.Reset)
        assertEquals(
            SheetSealModel(0, 0, 0, false, false, false),
            host.state(),
        )
        assertFalse(host.state().packed)
        assertFalse(host.state().wideMargin)
        assertFalse(host.state().sealed)
    }

    // 空态 Reset 算幂等。
    @Test
    fun `seal4 reset on empty is idempotent`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：10/4/1 → Add14 → Inset6 → Press3 = 24/10/4。
    @Test
    fun `seal4 multi event final score and snapshot`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Stock(10, 4, 1))
        host.dispatch(SheetSealEvent.Add(14))
        host.dispatch(SheetSealEvent.Inset(6))
        host.dispatch(SheetSealEvent.Press(3))
        assertEquals(24, host.state().sheets)
        assertEquals(10, host.state().margin)
        assertEquals(4, host.state().seal)
        assertFalse(host.state().packed)
        assertTrue(host.state().wideMargin)
        assertTrue(host.state().sealed)
        assertEquals(0.633333, host.score(), 1e-6)
        assertEquals(6333, host.snapshot()["scorePermille"])
    }

    // 事件总数随每条事件累加。
    @Test
    fun `seal4 event total accumulates across events`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Stock(10, 4, 1))
        host.dispatch(SheetSealEvent.Add(14))
        host.dispatch(SheetSealEvent.Inset(6))
        host.dispatch(SheetSealEvent.Press(3))
        assertEquals(4, host.statsSnapshot()["eventTotal"])
    }

    // 封印增量回落：seal 从 4 压到 1，sealed 归 false（封印不 latch）。
    @Test
    fun `seal4 press delta falls below seal flag`() {
        val host = SheetSealHost()
        host.dispatch(SheetSealEvent.Stock(20, 6, 4))
        host.dispatch(SheetSealEvent.Press(-3))
        assertEquals(1, host.state().seal)
        assertFalse(host.state().sealed)
    }
}
