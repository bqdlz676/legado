package io.legado.app.core.host.skeltonswap

import io.legado.app.core.host.skeltonswap.SwapEvent
import io.legado.app.core.host.skeltonswap.SwapHostState
import io.legado.app.core.host.skeltonswap.SwapMark
import io.legado.app.core.host.skeltonswap.SwapState
import io.legado.app.core.host.skeltonswap.SkeltonswapHost
import io.legado.app.core.host.skeltonswap.SkeltonswapStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * skeltonswap 骨架到真内容过渡纯 JVM 单测。
 *
 * 覆盖：占比与淡入进度、阈值判定、原始文本解析与不可解析 Failed、越界钳制 Degraded、
 * 阈值调整与非法拦截、复位、失败后恢复、统计对账。布尔与整数断言到具体值。
 */
class SkeltonswapHostTest {

    private fun host(): SkeltonswapHost = SkeltonswapHost()

    private fun snap(result: io.legado.app.core.host.skeltonswap.SwapResult): SwapState =
        when (result.state) {
            is SwapHostState.Ready -> result.state.snapshot
            is SwapHostState.Degraded -> result.state.snapshot
            is SwapHostState.Empty -> result.state.snapshot
            is SwapHostState.Failed -> result.state.snapshot
        }

    // 正例①：半程进度未达阈值，不切换。
    @Test
    fun `half progress stays on skeleton`() {
        val h = host()
        val result = h.accept(SwapEvent.Progress(500, 2000L))
        val state = snap(result)
        assertTrue(result.state is SwapHostState.Ready)
        assertEquals(500, state.loadedRatio)
        assertEquals(500, state.fadeProgress)
        assertFalse(state.shouldSwap)
        assertEquals(800, state.threshold)
    }

    // 正例②：达到默认阈值 800，应切换并记一次 swap。
    @Test
    fun `threshold reached swaps`() {
        val h = host()
        h.accept(SwapEvent.Progress(500, 1000L))
        val result = h.accept(SwapEvent.Progress(800, 2000L))
        assertTrue(snap(result).shouldSwap)
        assertEquals(1L, h.stats().swaps)
    }

    // 正例③：原始文本可解析为整数占比。
    @Test
    fun `raw text parses ratio`() {
        val h = host()
        val result = h.accept(SwapEvent.ProgressRaw("300", 2000L))
        assertEquals(300, snap(result).loadedRatio)
        assertTrue(result.state is SwapHostState.Ready)
    }

    // 非法④：原始文本不可解析进入 Failed，计 rejected。
    @Test
    fun `unparseable raw text fails`() {
        val h = host()
        val result = h.accept(SwapEvent.ProgressRaw("abc", 2000L))
        assertTrue(result.state is SwapHostState.Failed)
        assertEquals("unparseableRatio", (result.state as SwapHostState.Failed).reasonCode)
        assertEquals(SwapMark.INVALID, result.mark)
        assertEquals(1L, h.stats().rejected)
    }

    // 边界⑤：占比 1200 越界，钳到 1000，落 Degraded，原始值留痕。
    @Test
    fun `over range clamps and degrades`() {
        val h = host()
        val result = h.accept(SwapEvent.Progress(1200, 2000L))
        assertTrue(result.state is SwapHostState.Degraded)
        val degraded = result.state as SwapHostState.Degraded
        assertEquals(1200, degraded.rawRatio)
        assertEquals(1000, snap(result).loadedRatio)
        assertEquals(1L, h.stats().degraded)
    }

    // 边界⑥：占比 -50 越界，钳到 0，落 Degraded。
    @Test
    fun `under range clamps and degrades`() {
        val h = host()
        val result = h.accept(SwapEvent.Progress(-50, 2000L))
        assertTrue(result.state is SwapHostState.Degraded)
        assertEquals(0, snap(result).loadedRatio)
    }

    // 正例⑦：调整阈值为 500，六成进度即应切换。
    @Test
    fun `custom threshold applies`() {
        val h = host()
        h.accept(SwapEvent.SetThreshold(500))
        val result = h.accept(SwapEvent.Progress(600, 2000L))
        assertTrue(snap(result).shouldSwap)
        assertEquals(500, snap(result).threshold)
    }

    // 非法⑧：阈值 1200 越界被拦截，原阈值保持 800。
    @Test
    fun `threshold out of range rejected`() {
        val h = host()
        val result = h.accept(SwapEvent.SetThreshold(1200))
        assertEquals(SwapMark.INVALID, result.mark)
        assertEquals("thresholdOutOfRange", result.reasonCode)
        assertEquals(800, snap(result).threshold)
        assertEquals(1L, h.stats().rejected)
    }

    // 边界⑨：尚未收到进度时为空闲态。
    @Test
    fun `initial state empty`() {
        val h = host()
        assertTrue(h.state() is SwapHostState.Empty)
        assertFalse(snap(h.accept(SwapEvent.Progress(0, 0L))).shouldSwap)
    }

    // 边界⑩：Reset 回到空闲态，累计统计不清零。
    @Test
    fun `reset keeps stats`() {
        val h = host()
        h.accept(SwapEvent.Progress(900, 1000L))
        h.accept(SwapEvent.Reset)
        assertTrue(h.state() is SwapHostState.Empty)
        assertTrue(h.stats().events >= 2)
        assertEquals(1L, h.stats().swaps)
    }

    // 正例⑪：失败后收到合法进度恢复 Ready。
    @Test
    fun `recover after failed`() {
        val h = host()
        h.accept(SwapEvent.ProgressRaw("nope", 1000L))
        val result = h.accept(SwapEvent.Progress(400, 2000L))
        assertTrue(result.state is SwapHostState.Ready)
        assertEquals(400, snap(result).loadedRatio)
    }

    // 边界⑫：恰为阈值 800 切换；799 不切换。
    @Test
    fun `boundary ratio compared inclusively`() {
        val h = host()
        assertTrue(snap(h.accept(SwapEvent.Progress(800, 1L))).shouldSwap)
        assertFalse(snap(h.accept(SwapEvent.Progress(799, 2L))).shouldSwap)
    }

    // 对账⑬：统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline`() {
        val h = host()
        h.accept(SwapEvent.Progress(900, 2000L))
        val stats: SkeltonswapStats = h.stats()
        assertEquals(
            setOf("events", "rejected", "swaps", "degraded"),
            stats.snapshot().keys,
        )
        assertFalse(SkeltonswapStats.Empty === stats)
        assertEquals(0, SkeltonswapStats.Empty.snapshot()["swaps"])
    }

    // 正例⑭：未达阈值时不计 swap。
    @Test
    fun `below threshold no swap recorded`() {
        val h = host()
        h.accept(SwapEvent.Progress(100, 1L))
        h.accept(SwapEvent.Progress(400, 2L))
        assertEquals(0L, h.stats().swaps)
    }

    // 主路径：占比 0 为下限等号合法，不落 Degraded，回读 loadedRatio=0。
    @Test
    fun `ratio zero lower bound stays ready`() {
        val h = host()
        val result = h.accept(SwapEvent.Progress(0, 2000L))
        assertTrue(result.state is SwapHostState.Ready)
        assertEquals(0, snap(result).loadedRatio)
        assertEquals(0L, h.stats().degraded)
    }

    // 边界：占比 1000 为上限等号合法，不落 Degraded，回读 loadedRatio=1000。
    @Test
    fun `ratio thousand upper bound stays ready`() {
        val h = host()
        val result = h.accept(SwapEvent.Progress(1000, 2000L))
        assertTrue(result.state is SwapHostState.Ready)
        assertEquals(1000, snap(result).loadedRatio)
        assertTrue(snap(result).shouldSwap)
    }
}
