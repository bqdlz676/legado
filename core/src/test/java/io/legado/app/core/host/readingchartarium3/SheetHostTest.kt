package io.legado.app.core.host.readingchartarium3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingchartarium3 图表厅状态机纯 JVM 单测。
 *
 * 判据回源 W612 §C：sheet [0,48]、margin [0,16]；packed = sheet>=40（latch 不回落）；
 * wideMargin = margin>=12（可回落）；score = 0.65*(sheet/48.0) + 0.35*(margin/16.0)。
 * 断言按字段全等比对，改坏即红。
 */
class SheetHostTest {

    // 空态：score 0.0，permille 0，事件总数 0。
    @Test
    fun `sheet3 empty state score zero`() {
        val host = SheetHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
    }

    // 快照键集合与顺序：sheet, margin, packed, wideMargin, scorePermille。
    @Test
    fun `sheet3 snapshot keys match model field order`() {
        val host = SheetHost()
        assertEquals(
            listOf("sheet", "margin", "packed", "wideMargin", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Stock 正常路径：24/8 接受，无钳制，success 1。
    @Test
    fun `sheet3 stock normal accepted without clamp`() {
        val host = SheetHost()
        host.dispatch(SheetEvent.Stock(24, 8))
        assertEquals(24, host.state().sheet)
        assertEquals(8, host.state().margin)
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(0, host.statsSnapshot()["clampedCount"])
    }

    // Add 正常路径：sheet 加增量。
    @Test
    fun `sheet3 add normal increases sheet`() {
        val host = SheetHost()
        host.dispatch(SheetEvent.Stock(16, 6))
        host.dispatch(SheetEvent.Add(8))
        assertEquals(24, host.state().sheet)
    }

    // Inset 正常路径：margin 加增量。
    @Test
    fun `sheet3 inset normal increases margin`() {
        val host = SheetHost()
        host.dispatch(SheetEvent.Stock(16, 6))
        host.dispatch(SheetEvent.Inset(4))
        assertEquals(10, host.state().margin)
    }

    // 拒绝：Stock 负 sheet，状态与计数不动。
    @Test
    fun `sheet3 reject negative sheet`() {
        val host = SheetHost()
        host.dispatch(SheetEvent.Stock(-1, 5))
        assertEquals(0, host.state().sheet)
        assertEquals(0, host.state().margin)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Stock 负 margin。
    @Test
    fun `sheet3 reject negative margin`() {
        val host = SheetHost()
        host.dispatch(SheetEvent.Stock(5, -1))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
    }

    // 钳制上界：sheet 钳 48，margin 钳 16，两次各计 clamped。
    @Test
    fun `sheet3 clamp upper both fields`() {
        val host = SheetHost()
        host.dispatch(SheetEvent.Stock(0, 0))
        host.dispatch(SheetEvent.Add(100))
        host.dispatch(SheetEvent.Inset(100))
        assertEquals(48, host.state().sheet)
        assertEquals(16, host.state().margin)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // 钳制下界：sheet 钳 0，margin 钳 0。
    @Test
    fun `sheet3 clamp lower both fields`() {
        val host = SheetHost()
        host.dispatch(SheetEvent.Stock(30, 8))
        host.dispatch(SheetEvent.Add(-100))
        host.dispatch(SheetEvent.Inset(-100))
        assertEquals(0, host.state().sheet)
        assertEquals(0, host.state().margin)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：Add(0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `sheet3 idempotent add zero delta`() {
        val host = SheetHost()
        host.dispatch(SheetEvent.Add(0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 幂等：Stock 与当前规格完全相等。
    @Test
    fun `sheet3 idempotent stock equal current`() {
        val host = SheetHost()
        host.dispatch(SheetEvent.Stock(24, 8))
        host.dispatch(SheetEvent.Stock(24, 8))
        assertEquals(1, host.statsSnapshot()["successCount"])
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
    }

    // latch 置真：sheet>=40 且 margin>=12，packedCount 只计这一事件。
    @Test
    fun `sheet3 latch packed set true`() {
        val host = SheetHost()
        host.dispatch(SheetEvent.Stock(40, 12))
        assertTrue(host.state().packed)
        assertTrue(host.state().wideMargin)
        assertEquals(1, host.statsSnapshot()["packedCount"])
        assertEquals(0.8041667, host.score(), 1e-6)
        assertEquals(8042, host.snapshot()["scorePermille"])
    }

    // latch 不回落：高 sheet 叠满后降到低 sheet，packed 仍为 true。
    @Test
    fun `sheet3 packed latch holds after drop`() {
        val host = SheetHost()
        host.dispatch(SheetEvent.Stock(40, 12))
        host.dispatch(SheetEvent.Stock(10, 4))
        assertTrue(host.state().packed)
        assertFalse(host.state().wideMargin)
        assertEquals(0.2229167, host.score(), 1e-6)
        assertEquals(2229, host.snapshot()["scorePermille"])
    }

    // wideMargin 回落：高边距降到低边距，wideMargin 归 false（packed 未触发）。
    @Test
    fun `sheet3 wide margin falls back`() {
        val host = SheetHost()
        host.dispatch(SheetEvent.Stock(20, 16))
        host.dispatch(SheetEvent.Stock(20, 4))
        assertFalse(host.state().wideMargin)
        assertFalse(host.state().packed)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `sheet3 invariant event total equals breakdown`() {
        val host = SheetHost()
        host.dispatch(SheetEvent.Stock(24, 8))
        host.dispatch(SheetEvent.Add(0))
        host.dispatch(SheetEvent.Stock(-1, 5))
        host.dispatch(SheetEvent.Inset(4))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原并清 latch：置真再 Reset，回到全零全 false。
    @Test
    fun `sheet3 reset restores empty and clears latch`() {
        val host = SheetHost()
        host.dispatch(SheetEvent.Stock(40, 12))
        host.dispatch(SheetEvent.Reset)
        assertEquals(SheetModel(0, 0, false, false), host.state())
        assertFalse(host.state().packed)
    }

    // 空态 Reset 算幂等。
    @Test
    fun `sheet3 reset on empty is idempotent`() {
        val host = SheetHost()
        host.dispatch(SheetEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：24/8 → Add8 → Inset4 = 32/12。
    @Test
    fun `sheet3 multi event final score and snapshot`() {
        val host = SheetHost()
        host.dispatch(SheetEvent.Stock(24, 8))
        host.dispatch(SheetEvent.Add(8))
        host.dispatch(SheetEvent.Inset(4))
        assertEquals(32, host.state().sheet)
        assertEquals(12, host.state().margin)
        assertFalse(host.state().packed)
        assertTrue(host.state().wideMargin)
        assertEquals(0.6958333, host.score(), 1e-6)
        assertEquals(6958, host.snapshot()["scorePermille"])
    }

    // 事件总数随每条事件累加。
    @Test
    fun `sheet3 event total accumulates across events`() {
        val host = SheetHost()
        host.dispatch(SheetEvent.Stock(24, 8))
        host.dispatch(SheetEvent.Add(8))
        host.dispatch(SheetEvent.Inset(4))
        assertEquals(3, host.statsSnapshot()["eventTotal"])
    }

    // 中值规格折算中值分：24/8 无叠满、无宽边距。
    @Test
    fun `sheet3 mid stock computes mid score`() {
        val host = SheetHost()
        host.dispatch(SheetEvent.Stock(24, 8))
        assertEquals(0.5, host.score(), 1e-6)
        assertFalse(host.state().packed)
        assertFalse(host.state().wideMargin)
    }
}
