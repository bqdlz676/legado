package io.legado.app.core.host.skeletonspec

import io.legado.app.core.host.skeletonspec.SpecEvent
import io.legado.app.core.host.skeletonspec.SpecHostState
import io.legado.app.core.host.skeletonspec.SpecMark
import io.legado.app.core.host.skeletonspec.SpecPageKind
import io.legado.app.core.host.skeletonspec.SpecState
import io.legado.app.core.host.skeletonspec.SkeletonspecHost
import io.legado.app.core.host.skeletonspec.SkeletonspecStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * skeletonspec 骨架规格纯 JVM 单测。
 *
 * 覆盖：三类型块列表与圆角、原始码识别、未知码 Failed、窄屏裁剪落 Degraded、
 * 非法宽度与空闲态裁剪拦截、复位、类型计数、统计对账。坐标与圆角断言到具体值。
 */
class SkeletonspecHostTest {

    private fun host(): SkeletonspecHost = SkeletonspecHost()

    private fun snap(result: io.legado.app.core.host.skeletonspec.SpecResult): SpecState =
        when (result.state) {
            is SpecHostState.Ready -> result.state.snapshot
            is SpecHostState.Degraded -> result.state.snapshot
            is SpecHostState.Empty -> result.state.snapshot
            is SpecHostState.Failed -> result.state.snapshot
        }

    // 正例①：详情页装配 6 块，统一圆角 12，首块为封面占位。
    @Test
    fun `detail maps six blocks and corner radius`() {
        val h = host()
        val result = h.accept(SpecEvent.Configure(SpecPageKind.Detail, 2000L))
        val state = snap(result)
        assertTrue(result.state is SpecHostState.Ready)
        assertEquals("detail", state.kindCode)
        assertEquals(6, state.blockCount)
        assertEquals(12, state.cornerRadius)
        val first = state.blocks.first()
        assertEquals(0, first.x)
        assertEquals(0, first.y)
        assertEquals(120, first.w)
        assertEquals(160, first.h)
        assertEquals(12, first.radius)
        assertEquals(2000L, state.nowMs)
    }

    // 正例②：书架页装配 9 块（三列两行封面 + 三个标题），圆角 10。
    @Test
    fun `shelf maps nine blocks`() {
        val h = host()
        val result = h.accept(SpecEvent.Configure(SpecPageKind.Shelf, 2000L))
        val state = snap(result)
        assertEquals(9, state.blockCount)
        assertEquals(10, state.cornerRadius)
        assertEquals(216, state.blocks[2].x)
        assertEquals(128, state.blocks[2].h)
    }

    // 正例③：搜索页装配搜索框 + 四行结果占位。
    @Test
    fun `search maps query row and four results`() {
        val h = host()
        val result = h.accept(SpecEvent.Configure(SpecPageKind.Search, 2000L))
        val state = snap(result)
        assertEquals(5, state.blockCount)
        val query = state.blocks.first()
        assertEquals(0, query.x)
        assertEquals(0, query.y)
        assertEquals(200, query.w)
        assertEquals(32, query.h)
        assertEquals(16, query.radius)
    }

    // 正例④：原始登记码可映射到对应类型。
    @Test
    fun `raw known code maps kind`() {
        val h = host()
        val result = h.accept(SpecEvent.ConfigureRaw("shelf", 2000L))
        assertEquals("shelf", snap(result).kindCode)
        assertTrue(result.state is SpecHostState.Ready)
    }

    // 非法⑤：未登记类型码进入 Failed，计 rejected，原因码原样保留。
    @Test
    fun `unknown raw code fails`() {
        val h = host()
        val result = h.accept(SpecEvent.ConfigureRaw("reader", 2000L))
        assertTrue(result.state is SpecHostState.Failed)
        assertEquals("reader", (result.state as SpecHostState.Failed).reasonCode)
        assertEquals(SpecMark.INVALID, result.mark)
        assertEquals(1L, h.stats().rejected)
    }

    // 边界⑥：窄屏 130 宽裁掉溢出块，仅封面保留，落 Degraded 并记 dropped。
    @Test
    fun `narrow keeps in bounds and degrades`() {
        val h = host()
        h.accept(SpecEvent.Configure(SpecPageKind.Detail, 2000L))
        val result = h.accept(SpecEvent.Narrow(130, 2100L))
        assertTrue(result.state is SpecHostState.Degraded)
        val degraded = result.state as SpecHostState.Degraded
        assertEquals(5, degraded.dropped)
        assertEquals(1, snap(result).blockCount)
        assertEquals(1L, h.stats().narrowed)
    }

    // 边界⑦：画布 320 宽不裁块，仍为 Ready。
    @Test
    fun `full width keeps all blocks ready`() {
        val h = host()
        h.accept(SpecEvent.Configure(SpecPageKind.Search, 2000L))
        val result = h.accept(SpecEvent.Narrow(320, 2100L))
        assertTrue(result.state is SpecHostState.Ready)
        assertEquals(5, snap(result).blockCount)
        assertEquals(0L, h.stats().narrowed)
    }

    // 非法⑧：宽度为 0 被拦截，状态不动。
    @Test
    fun `zero width rejected`() {
        val h = host()
        h.accept(SpecEvent.Configure(SpecPageKind.Detail, 2000L))
        val result = h.accept(SpecEvent.Narrow(0, 2100L))
        assertEquals(SpecMark.INVALID, result.mark)
        assertEquals("widthOutOfRange", result.reasonCode)
        assertEquals(6, snap(result).blockCount)
        assertEquals(1L, h.stats().rejected)
    }

    // 非法⑨：空闲态发起裁剪被拦截，状态保持 Empty。
    @Test
    fun `narrow before configure rejected`() {
        val h = host()
        val result = h.accept(SpecEvent.Narrow(200, 2000L))
        assertEquals(SpecMark.INVALID, result.mark)
        assertEquals("notConfigured", result.reasonCode)
        assertTrue(result.state is SpecHostState.Empty)
    }

    // 边界⑩：Reset 回到空闲态，累计统计不清零。
    @Test
    fun `reset keeps stats`() {
        val h = host()
        h.accept(SpecEvent.Configure(SpecPageKind.Shelf, 2000L))
        h.accept(SpecEvent.Reset)
        assertTrue(h.state() is SpecHostState.Empty)
        assertTrue(h.stats().events >= 2)
        assertEquals(1L, h.stats().byShelf)
    }

    // 边界⑪：重新装配把裁剪记录清零，回到 Ready。
    @Test
    fun `reconfigure resets dropped`() {
        val h = host()
        h.accept(SpecEvent.Configure(SpecPageKind.Detail, 2000L))
        h.accept(SpecEvent.Narrow(100, 2100L))
        val result = h.accept(SpecEvent.Configure(SpecPageKind.Shelf, 2200L))
        assertTrue(result.state is SpecHostState.Ready)
        assertEquals(9, snap(result).blockCount)
    }

    // 正例⑫：三类型分别累计到对应计数器。
    @Test
    fun `kind counters recorded separately`() {
        val h = host()
        h.accept(SpecEvent.Configure(SpecPageKind.Detail, 1L))
        h.accept(SpecEvent.Configure(SpecPageKind.Shelf, 2L))
        h.accept(SpecEvent.Configure(SpecPageKind.Search, 3L))
        assertEquals(1L, h.stats().byDetail)
        assertEquals(1L, h.stats().byShelf)
        assertEquals(1L, h.stats().bySearch)
    }

    // 边界⑬：空白原始码视为未知类型，Failed 原因码为空串。
    @Test
    fun `blank raw code fails with empty reason`() {
        val h = host()
        val result = h.accept(SpecEvent.ConfigureRaw("   ", 2000L))
        assertTrue(result.state is SpecHostState.Failed)
        assertEquals("", (result.state as SpecHostState.Failed).reasonCode)
    }

    // 对账⑭：统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline`() {
        val h = host()
        h.accept(SpecEvent.Configure(SpecPageKind.Detail, 2000L))
        val stats: SkeletonspecStats = h.stats()
        assertEquals(
            setOf("events", "rejected", "byDetail", "byShelf", "bySearch", "narrowed"),
            stats.snapshot().keys,
        )
        assertFalse(SkeletonspecStats.Empty === stats)
        assertEquals(0, SkeletonspecStats.Empty.snapshot()["narrowed"])
    }

    // 主路径：画布宽度 1 为下限等号合法，不被宽度闸拦截，回执 OK。
    @Test
    fun `width one lower bound passes range guard`() {
        val h = host()
        h.accept(SpecEvent.Configure(SpecPageKind.Detail, 2000L))
        val result = h.accept(SpecEvent.Narrow(1, 2100L))
        assertEquals(SpecMark.OK, result.mark)
        assertEquals("", result.reasonCode)
    }

    // 边界：裁剪右边界等号（首块 x+w=200 等于画布宽 200）不裁该块，其余越界块裁掉。
    @Test
    fun `clip right edge equal keeps first block`() {
        val h = host()
        h.accept(SpecEvent.Configure(SpecPageKind.Search, 2000L))
        val result = h.accept(SpecEvent.Narrow(200, 2100L))
        assertTrue(result.state is SpecHostState.Degraded)
        assertEquals(1, snap(result).blockCount)
        assertEquals(200, snap(result).blocks.first().x + snap(result).blocks.first().w)
    }
}
