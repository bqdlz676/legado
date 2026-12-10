package io.legado.app.core.host.warmblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 预热空态纯 JVM 单测：逐条对照判据，断言均为具体值——改坏行为即变红。 */
class WarmblankHostTest {

    private fun inspect(total: Int, front: Int = 2, back: Int = 2, pendingSize: Int = 3): WarmblankHost {
        val h = WarmblankHost()
        h.dispatch(WarmblankEvent.Inspect(total, front, back, pendingSize, 4000L))
        return h
    }

    @Test
    fun `healthy book reports no blank state`() {
        val h = inspect(20, pendingSize = 3)
        assertEquals(WarmblankKind.NONE, h.state.kind)
        assertEquals("", h.state.copyKey)
        assertEquals("", h.state.suggestion)
        assertEquals(WarmblankStage.Ready, h.stage)
        assertEquals(WarmblankMark.PLAIN, h.lastMark)
    }

    @Test
    fun `zero chapters hits no chapters blank`() {
        val h = inspect(0)
        assertEquals(WarmblankKind.NO_CHAPTERS, h.state.kind)
        assertEquals(WARMBLANK_KEY_NO_CHAPTERS, h.state.copyKey)
        assertEquals(WARMBLANK_SUGGEST_NO_CHAPTERS, h.state.suggestion)
        assertEquals(WarmblankStage.Empty, h.stage)
        assertEquals(1, h.stats.noChapterCount)
    }

    @Test
    fun `negative total enters failed`() {
        val h = WarmblankHost()
        h.dispatch(WarmblankEvent.Inspect(-2, 2, 2, 3, 4000L))
        assertEquals(WarmblankStage.Failed, h.stage)
        assertEquals(WarmblankMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `negative front hits illegal window blank`() {
        val h = inspect(20, front = -1, back = 2)
        assertEquals(WarmblankKind.ILLEGAL_WINDOW, h.state.kind)
        assertEquals(WARMBLANK_KEY_ILLEGAL_WINDOW, h.state.copyKey)
        assertEquals(WARMBLANK_SUGGEST_ILLEGAL_WINDOW, h.state.suggestion)
        assertEquals(WarmblankStage.Empty, h.stage)
        assertEquals(1, h.stats.illegalWindowCount)
    }

    @Test
    fun `negative back hits illegal window blank`() {
        val h = inspect(20, front = 2, back = -3)
        assertEquals(WarmblankKind.ILLEGAL_WINDOW, h.state.kind)
        assertEquals(WARMBLANK_KEY_ILLEGAL_WINDOW, h.state.copyKey)
        assertEquals(WarmblankStage.Empty, h.stage)
    }

    @Test
    fun `zero pending size hits queue empty blank`() {
        val h = inspect(20, pendingSize = 0)
        assertEquals(WarmblankKind.QUEUE_EMPTY, h.state.kind)
        assertEquals(WARMBLANK_KEY_QUEUE_EMPTY, h.state.copyKey)
        assertEquals(WARMBLANK_SUGGEST_QUEUE_EMPTY, h.state.suggestion)
        assertEquals(WarmblankStage.Empty, h.stage)
        assertEquals(1, h.stats.queueEmptyCount)
    }

    @Test
    fun `negative pending size degrades with queue empty fallback`() {
        val h = inspect(20, pendingSize = -1)
        assertEquals(WarmblankStage.Degraded, h.stage)
        assertEquals(WarmblankKind.QUEUE_EMPTY, h.state.kind)
        assertEquals(1, h.stats.degradedCount)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `priority no chapters beats illegal window`() {
        val h = inspect(0, front = -1, back = -2, pendingSize = 0)
        assertEquals(WarmblankKind.NO_CHAPTERS, h.state.kind)
        assertEquals(WARMBLANK_KEY_NO_CHAPTERS, h.state.copyKey)
    }

    @Test
    fun `priority illegal window beats queue empty`() {
        val h = inspect(20, front = -1, pendingSize = 0)
        assertEquals(WarmblankKind.ILLEGAL_WINDOW, h.state.kind)
        assertEquals(WARMBLANK_KEY_ILLEGAL_WINDOW, h.state.copyKey)
    }

    @Test
    fun `reset returns to none empty`() {
        val h = inspect(0)
        h.dispatch(WarmblankEvent.Reset)
        assertEquals(WarmblankStage.Empty, h.stage)
        assertEquals(WarmblankKind.NONE, h.state.kind)
        assertEquals("", h.state.copyKey)
    }

    @Test
    fun `fresh host starts none`() {
        val h = WarmblankHost()
        assertEquals(WarmblankStage.Empty, h.stage)
        assertEquals(WarmblankKind.NONE, h.state.kind)
        assertEquals(0, h.state.pendingSize)
    }

    @Test
    fun `no chapters suggestion carries exact copy`() {
        val h = inspect(0)
        assertEquals("目录尚未加载完成，请稍后重试或重新导入书籍", h.state.suggestion)
    }

    @Test
    fun `queue empty suggestion carries exact copy`() {
        val h = inspect(20, pendingSize = 0)
        assertEquals("当前章节附近已预热完毕，可继续翻页后再触发预热", h.state.suggestion)
    }

    @Test
    fun `illegal window suggestion carries exact copy`() {
        val h = inspect(20, front = -1)
        assertEquals("窗口大小需为非负整数，请在设置中调整预热范围", h.state.suggestion)
    }

    @Test
    fun `injected nowMs is recorded without system clock`() {
        val h = WarmblankHost()
        h.dispatch(WarmblankEvent.Inspect(20, 2, 2, 3, 6060L))
        assertEquals(6060L, h.lastNowMs)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = inspect(20, pendingSize = 2)
        val snap = h.stats.snapshot()
        assertEquals(6, snap.size)
        assertEquals(1, snap["eventTotal"])
        assertEquals(0, snap["rejectedCount"])
        assertFalse(h.state.reason.isNotEmpty())
    }

    @Test
    fun `inspected inputs are retained in state`() {
        val h = inspect(30, front = 1, back = 4, pendingSize = 5)
        assertEquals(30, h.state.total)
        assertEquals(1, h.state.front)
        assertEquals(4, h.state.back)
        assertEquals(5, h.state.pendingSize)
    }
}
