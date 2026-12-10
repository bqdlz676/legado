package io.legado.app.core.host.spineflat

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * spineflat 平铺书脊排布纯 JVM 单测。
 *
 * 判据回源 W759：每本 x 与宽度逐字比对，奇偶列朝向交替，行数向上取整，
 * 间隙与列数越界钳制，本数为零落空态，列数屏宽非法落失败态，复位清空、统计留存。
 */
class SpineflatHostTest {

    private fun arrange(
        count: Int = 6,
        columns: Int = 3,
        width: Int = 360,
        gap: Int = 8,
    ): SpineflatHost {
        val host = SpineflatHost()
        host.accept(SpineflatEvent.Arrange(count, columns, width, gap, 1_700_000_000_000L))
        return host
    }

    // 正例 · 六本三列：首本 x=0、宽 120、朝右；间隙计入步长。
    @Test
    fun `first slot origin and spine width`() {
        val host = arrange()
        val first = host.state().slots[0]
        assertEquals(0, first.x)
        assertEquals(120, first.width)
        assertTrue(first.faceRight)
    }

    // 正例 · 次本 x=128（宽 120 + 间隙 8），朝左。
    @Test
    fun `second slot x and facing left`() {
        val host = arrange()
        val second = host.state().slots[1]
        assertEquals(128, second.x)
        assertFalse(second.faceRight)
    }

    // 正例 · 第三本回到朝右，列号 2。
    @Test
    fun `third slot faces right again`() {
        val host = arrange()
        val third = host.state().slots[2]
        assertEquals(256, third.x)
        assertEquals(2, third.col)
        assertTrue(third.faceRight)
    }

    // 边界 · 七本三列：行数向上取整为 3。
    @Test
    fun `rows round up across columns`() {
        val host = arrange(count = 7, columns = 3)
        assertEquals(3, host.state().rows)
    }

    // 边界 · 六本三列恰为整两行。
    @Test
    fun `exact multiple fills two rows`() {
        val host = arrange(count = 6, columns = 3)
        assertEquals(2, host.state().rows)
    }

    // 边界 · 单本独占首列首行。
    @Test
    fun `single book occupies first slot`() {
        val host = arrange(count = 1, columns = 3, width = 360)
        val state = host.state()
        assertEquals(1, state.slots.size)
        assertEquals(0, state.slots[0].row)
        assertEquals(0, state.slots[0].col)
        assertEquals(1, state.rows)
    }

    // 钳制 · 负间隙钳到 0，计 clamped，状态降为 Degraded。
    @Test
    fun `negative gap clamped to zero`() {
        val host = arrange(gap = -4)
        assertEquals(0, host.state().slots[1].x)
        assertEquals(1, host.stats().clamped)
        assertEquals(SpineflatStage.Degraded, host.stage())
    }

    // 钳制 · 间隙超上界钳到 32。
    @Test
    fun `oversized gap clamped to max`() {
        val host = arrange(gap = 99)
        assertEquals(152, host.state().slots[1].x)
        assertEquals(SpineflatStage.Degraded, host.stage())
    }

    // 钳制 · 列数过多压窄书脊：列数回收到屏宽可容，宽不下探最小宽。
    @Test
    fun `too many columns recovered to fit spine`() {
        val host = arrange(count = 5, columns = 100, width = 360)
        assertTrue(host.state().columns >= 1)
        assertTrue(host.state().slots[0].width >= 8)
        assertEquals(1, host.stats().clamped)
        assertEquals(SpineflatStage.Degraded, host.stage())
    }

    // 非法 · 本数为零：落空态，驳回，不产生槽位。
    @Test
    fun `zero books lands empty rejected`() {
        val host = SpineflatHost()
        val result = host.accept(SpineflatEvent.Arrange(0, 3, 360, 8, 1_700_000_000_000L))
        assertEquals(SpineflatMark.REJECTED, result.mark)
        assertEquals(SpineflatStage.Empty, host.stage())
        assertTrue(host.state().slots.isEmpty())
    }

    // 非法 · 列数为零：落失败态，记 invalid。
    @Test
    fun `zero columns lands failed invalid`() {
        val host = SpineflatHost()
        val result = host.accept(SpineflatEvent.Arrange(6, 0, 360, 8, 1_700_000_000_000L))
        assertEquals(SpineflatMark.INVALID, result.mark)
        assertEquals(SpineflatStage.Failed, host.stage())
        assertEquals(1, host.stats().invalid)
    }

    // 非法 · 屏宽不足：落失败态。
    @Test
    fun `narrow screen lands failed invalid`() {
        val host = SpineflatHost()
        val result = host.accept(SpineflatEvent.Arrange(6, 3, 12, 8, 1_700_000_000_000L))
        assertEquals(SpineflatMark.INVALID, result.mark)
        assertEquals(SpineflatStage.Failed, host.stage())
    }

    // 正例 · Reset 清空排布为空态；累计事件统计不清零。
    @Test
    fun `reset clears layout while stats retained`() {
        val host = arrange()
        host.accept(SpineflatEvent.Reset)
        assertEquals(SpineflatStage.Empty, host.stage())
        assertTrue(host.stats().events >= 2)
    }

    // 对账 · 统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline distinct`() {
        val host = arrange()
        val stats = host.stats()
        assertFalse(SpineflatStats.Empty === stats)
        assertTrue(stats.snapshot().containsKey("slotsPlaced"))
        assertFalse(stats.snapshot().containsKey("x"))
        assertEquals(0, SpineflatStats.Empty.snapshot()["arranged"])
    }
}
