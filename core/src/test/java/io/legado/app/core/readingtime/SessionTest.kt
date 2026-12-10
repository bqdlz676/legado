package io.legado.app.core.readingtime.session

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 会话切分纯函数单测（只用 org.junit，禁 kotlin.test）。
 *
 * 覆盖：空输入空会话表、同书短间隔合并、超阈值断会话、换书断会话、单页噪声剔除留痕、
 * 两类阈值越界钳制留痕、负时刻剔除、乱序归并、多页会话保留。时间全部入参化，不读系统钟。
 */
class SessionTestLegacy {

    private fun page(id: String, book: String, at: Long) = SessionPage(id, book, at)

    /** 取切分成功分支；非 Split 直接失败，避免后续断言空指针。 */
    private fun asSplit(result: SessionSplitter.SessionSplitResult): SessionSplitter.SessionSplitResult.Split =
        when (result) {
            is SessionSplitter.SessionSplitResult.Split -> result
            else -> error("期望 Split 分支，实际：${result::class.simpleName}")
        }

    @Test
    fun `空输入返回空会话表`() {
        val result = SessionSplitter.split(emptyList())
        assertTrue(result is SessionSplitter.SessionSplitResult.NoPages)
    }

    @Test
    fun `同书短间隔并入同一会话`() {
        val result = asSplit(
            SessionSplitter.split(listOf(page("p1", "b", 10_000), page("p2", "b", 20_000)))
        )
        assertEquals(1, result.slices.size)
        assertEquals(2, result.slices[0].pageCount)
        assertEquals(10_000, result.slices[0].startMs)
        assertEquals(20_000, result.slices[0].endMs)
        assertEquals(10_000, result.slices[0].activeMs)
    }

    @Test
    fun `间隔超阈值断为两会话`() {
        val result = asSplit(
            SessionSplitter.split(
                listOf(page("p1", "b", 0), page("p2", "b", 10 * 60_000)),
                gapThresholdMs = 5 * 60_000,
            )
        )
        assertEquals(2, result.slices.size)
        assertEquals(0, result.slices[0].sessionSeq)
        assertEquals(1, result.slices[1].sessionSeq)
    }

    @Test
    fun `换书必断会话`() {
        val result = asSplit(
            SessionSplitter.split(listOf(page("p1", "b1", 0), page("p2", "b2", 10_000)))
        )
        assertEquals(2, result.slices.size)
        assertEquals("b1", result.slices[0].bookId)
        assertEquals("b2", result.slices[1].bookId)
    }

    @Test
    fun `单页点击噪声剔除并留痕`() {
        val result = asSplit(SessionSplitter.split(listOf(page("p1", "b", 0))))
        assertTrue(result.slices.isEmpty())
        assertEquals(1, result.traces.size)
        assertEquals(SessionSplitter.REASON_NOISE_SINGLE_PAGE, result.traces[0].reason)
    }

    @Test
    fun `间隔阈值越界钳制并留痕`() {
        // 输入 1 秒低于下限 30 秒；钳到下限后 10 秒间隔不超阈值，两页仍并为同会话。
        val result = asSplit(
            SessionSplitter.split(
                listOf(page("p1", "b", 0), page("p2", "b", 10_000)),
                gapThresholdMs = 1_000L,
            )
        )
        assertTrue(result.traces.any { it.reason == SessionSplitter.REASON_GAP_CLAMPED })
        assertEquals(1, result.slices.size)
    }

    @Test
    fun `噪声阈值越界钳制并留痕`() {
        val result = asSplit(
            SessionSplitter.split(listOf(page("p1", "b", 0)), noiseFloorMs = 120_000L)
        )
        assertTrue(result.traces.any { it.reason == SessionSplitter.REASON_NOISE_FLOOR_CLAMPED })
    }

    @Test
    fun `负时刻曝光剔除留痕`() {
        val result = SessionSplitter.split(listOf(page("p1", "b", -5)))
        assertTrue(result is SessionSplitter.SessionSplitResult.NoPages)
    }

    @Test
    fun `混有负时刻时干净页照常切分`() {
        val result = asSplit(
            SessionSplitter.split(listOf(page("bad", "b", -1), page("p1", "b", 0), page("p2", "b", 10_000)))
        )
        assertEquals(1, result.slices.size)
        assertTrue(result.traces.any { it.reason == SessionSplitter.REASON_NEGATIVE_TIMESTAMP })
    }

    @Test
    fun `乱序输入按时刻归并`() {
        val result = asSplit(
            SessionSplitter.split(listOf(page("p2", "b", 20_000), page("p1", "b", 10_000)))
        )
        assertEquals(listOf("p1", "p2"), result.slices[0].pageIds)
    }

    @Test
    fun `多页长跨度会话保留不判噪声`() {
        val result = asSplit(
            SessionSplitter.split(listOf(page("p1", "b", 0), page("p2", "b", 90_000)))
        )
        assertEquals(1, result.slices.size)
        assertEquals(90_000, result.slices[0].activeMs)
    }
}
