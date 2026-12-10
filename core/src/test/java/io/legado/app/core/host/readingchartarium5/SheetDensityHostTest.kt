package io.legado.app.core.host.readingchartarium5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * readingchartarium5 图表厅状态机纯 JVM 单测。
 *
 * 判据回源 W617 §C：sheets [0,40]、margin [0,12]；
 * packed = sheets>=30（latch，置真不回落）、dense = sheets*margin>=300（乘积，可回落）；
 * score = 0.5*(sheets/40.0) + 0.5*(margin/12.0)。
 * 断言按字段全等比对，改坏即红。
 */
class SheetDensityHostTest {

    // 空态：score 0.0，permille 0，事件总数 0，键序与 Model 字段一致。
    @Test
    fun `rc5 empty state score zero and keys`() {
        val host = SheetDensityHost()
        assertEquals(0.0, host.score(), 1e-6)
        assertEquals(0, host.snapshot()["scorePermille"])
        assertEquals(0, host.statsSnapshot()["eventTotal"])
        assertEquals(
            listOf("sheets", "margin", "packed", "dense", "scorePermille"),
            host.snapshot().keys.toList(),
        )
    }

    // Stock 正常路径（基准）：30/10，packed 真、dense 真（300），score 0.791667、permille 7917。
    @Test
    fun `rc5 stock normal packed dense true baseline`() {
        val host = SheetDensityHost()
        host.dispatch(SheetDensityEvent.Stock(30, 10))
        assertEquals(30, host.state().sheets)
        assertEquals(10, host.state().margin)
        assertTrue(host.state().packed)
        assertTrue(host.state().dense)
        assertEquals(1, host.statsSnapshot()["packedCount"])
        assertEquals(1, host.statsSnapshot()["denseCount"])
        assertEquals(0.791667, host.score(), 1e-6)
        assertEquals(7917, host.snapshot()["scorePermille"])
    }

    // Add 正常路径：sheets 加增量。
    @Test
    fun `rc5 add normal increases sheets`() {
        val host = SheetDensityHost()
        host.dispatch(SheetDensityEvent.Stock(20, 6))
        host.dispatch(SheetDensityEvent.Add(5))
        assertEquals(25, host.state().sheets)
        assertEquals(6, host.state().margin)
    }

    // Inset 正常路径：margin 加增量。
    @Test
    fun `rc5 inset normal increases margin`() {
        val host = SheetDensityHost()
        host.dispatch(SheetDensityEvent.Stock(20, 6))
        host.dispatch(SheetDensityEvent.Inset(3))
        assertEquals(20, host.state().sheets)
        assertEquals(9, host.state().margin)
    }

    // 拒绝：Stock 负 sheets，状态与计数不动。
    @Test
    fun `rc5 reject negative sheets`() {
        val host = SheetDensityHost()
        host.dispatch(SheetDensityEvent.Stock(-1, 5))
        assertEquals(0, host.state().sheets)
        assertEquals(0, host.state().margin)
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(1, host.statsSnapshot()["eventTotal"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 拒绝：Stock 负 margin。
    @Test
    fun `rc5 reject negative margin`() {
        val host = SheetDensityHost()
        host.dispatch(SheetDensityEvent.Stock(5, -1))
        assertEquals(1, host.statsSnapshot()["rejectedCount"])
        assertEquals(0, host.state().margin)
    }

    // 钳制上界：sheets 钳 40、margin 钳 12，各计 clamped。
    @Test
    fun `rc5 clamp upper bounds`() {
        val host = SheetDensityHost()
        host.dispatch(SheetDensityEvent.Add(200))
        host.dispatch(SheetDensityEvent.Inset(200))
        assertEquals(40, host.state().sheets)
        assertEquals(12, host.state().margin)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // 钳制下界：负增量把两字段都钳回 0。
    @Test
    fun `rc5 clamp lower bounds`() {
        val host = SheetDensityHost()
        host.dispatch(SheetDensityEvent.Stock(40, 12))
        host.dispatch(SheetDensityEvent.Add(-200))
        host.dispatch(SheetDensityEvent.Inset(-200))
        assertEquals(0, host.state().sheets)
        assertEquals(0, host.state().margin)
        assertEquals(2, host.statsSnapshot()["clampedCount"])
    }

    // 幂等：空态 Add(0) 状态不变，idempotent +1，success 不加。
    @Test
    fun `rc5 idempotent zero delta add`() {
        val host = SheetDensityHost()
        host.dispatch(SheetDensityEvent.Add(0))
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // packed latch 置真：30/0，packed 真、dense 假（0），packedCount +1。
    @Test
    fun `rc5 packed latch set true`() {
        val host = SheetDensityHost()
        host.dispatch(SheetDensityEvent.Stock(30, 0))
        assertTrue(host.state().packed)
        assertFalse(host.state().dense)
        assertEquals(1, host.statsSnapshot()["packedCount"])
    }

    // dense 乘积正面：25*12=300>=300 真，packed 假（25<30），denseCount +1。
    @Test
    fun `rc5 dense product true`() {
        val host = SheetDensityHost()
        host.dispatch(SheetDensityEvent.Stock(25, 12))
        assertTrue(host.state().dense)
        assertFalse(host.state().packed)
        assertEquals(1, host.statsSnapshot()["denseCount"])
    }

    // dense 乘积反面：20*10=200<300 假。
    @Test
    fun `rc5 dense product false`() {
        val host = SheetDensityHost()
        host.dispatch(SheetDensityEvent.Stock(20, 10))
        assertFalse(host.state().dense)
    }

    // latch 专项：30/10 packed 真，再 Stock(20,10) packed 仍真（不回落），dense 假（200）。
    @Test
    fun `rc5 packed latch does not fall back`() {
        val host = SheetDensityHost()
        host.dispatch(SheetDensityEvent.Stock(30, 10))
        host.dispatch(SheetDensityEvent.Stock(20, 10))
        assertTrue(host.state().packed)
        assertFalse(host.state().dense)
        assertEquals(0.666667, host.score(), 1e-6)
        assertEquals(6667, host.snapshot()["scorePermille"])
    }

    // dense 回落：25/12 dense 真，再 Stock(10,2) 乘积 20<300，dense 假。
    @Test
    fun `rc5 dense falls back after drop`() {
        val host = SheetDensityHost()
        host.dispatch(SheetDensityEvent.Stock(25, 12))
        assertTrue(host.state().dense)
        host.dispatch(SheetDensityEvent.Stock(10, 2))
        assertFalse(host.state().dense)
        assertFalse(host.state().packed)
    }

    // 不变式：eventTotal == success + idempotent + rejected。
    @Test
    fun `rc5 invariant event total equals breakdown`() {
        val host = SheetDensityHost()
        host.dispatch(SheetDensityEvent.Stock(30, 10))
        host.dispatch(SheetDensityEvent.Add(0))
        host.dispatch(SheetDensityEvent.Stock(-1, 5))
        host.dispatch(SheetDensityEvent.Inset(2))
        val s = host.statsSnapshot()
        assertEquals(
            s["eventTotal"],
            s["successCount"]!! + s["idempotentCount"]!! + s["rejectedCount"]!!,
        )
    }

    // Reset 复原：置高后 Reset，latch 与乘积 flag 一并清零，回到全零全 false。
    @Test
    fun `rc5 reset restores empty and clears latch`() {
        val host = SheetDensityHost()
        host.dispatch(SheetDensityEvent.Stock(30, 10))
        host.dispatch(SheetDensityEvent.Reset)
        assertEquals(SheetDensityModel(0, 0, false, false), host.state())
        assertFalse(host.state().packed)
        assertFalse(host.state().dense)
    }

    // 空态 Reset 算幂等。
    @Test
    fun `rc5 reset on empty is idempotent`() {
        val host = SheetDensityHost()
        host.dispatch(SheetDensityEvent.Reset)
        assertEquals(1, host.statsSnapshot()["idempotentCount"])
        assertEquals(0, host.statsSnapshot()["successCount"])
    }

    // 连续多事件终态：20/8 → Add10 → Inset4 = 30/12，packed 真、dense 真，score 0.875。
    @Test
    fun `rc5 multi event final score and snapshot`() {
        val host = SheetDensityHost()
        host.dispatch(SheetDensityEvent.Stock(20, 8))
        host.dispatch(SheetDensityEvent.Add(10))
        host.dispatch(SheetDensityEvent.Inset(4))
        assertEquals(30, host.state().sheets)
        assertEquals(12, host.state().margin)
        assertTrue(host.state().packed)
        assertTrue(host.state().dense)
        assertEquals(0.875, host.score(), 1e-6)
        assertEquals(8750, host.snapshot()["scorePermille"])
    }
}
