package io.legado.app.core.host.mumeblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 梅纹空态兜底纯 JVM 单测：主路径（样本齐备 Ready）/ 边界（空表 Empty、间距负 Failed）/
 * 统计累加与复位三类齐，断言均为具体值。
 */
class MumeblankHostTest {

    private fun host() = MumeblankHost()

    private fun inspect(
        h: MumeblankHost,
        samples: List<BlankSample>,
        nowMs: Long = 0L,
    ) {
        h.dispatch(BlankEvent.Inspect(samples = samples, nowMs = nowMs))
    }

    /** 主路径：四瓣、间距 50、明度饱和度各有差异且坐标有限 → Ready，平均间距回 50。 */
    @Test
    fun `ready when samples form a valid pattern`() {
        val h = host()
        inspect(
            h,
            listOf(
                BlankSample(x = 1.0, y = 1.0, spacingMm = 50, lightness = 30, saturation = 20),
                BlankSample(x = 2.0, y = 1.0, spacingMm = 50, lightness = 40, saturation = 30),
                BlankSample(x = 3.0, y = 1.0, spacingMm = 50, lightness = 50, saturation = 40),
                BlankSample(x = 4.0, y = 1.0, spacingMm = 50, lightness = 60, saturation = 50),
            ),
        )
        assertEquals(BlankKind.NONE, h.state.kind)
        assertTrue(h.state.resolved)
        assertEquals(BlankStage.Ready, h.stage)
        assertEquals(BlankMark.NONE, h.lastMark)
        assertEquals(4, h.state.sampleCount)
        assertEquals(50, h.state.avgSpacing)
        assertEquals(1, h.stats.readyCount)
    }

    /** 边界：空样本表 → Empty 兜底，sampleCount 0、平均间距 0，空表计数 +1。 */
    @Test
    fun `empty sample list falls into empty state`() {
        val h = host()
        inspect(h, emptyList())
        assertEquals(BlankKind.EMPTY, h.state.kind)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.EMPTY, h.lastMark)
        assertEquals(0, h.state.sampleCount)
        assertEquals(0, h.state.avgSpacing)
        assertEquals(1, h.stats.emptyCount)
    }

    /** 边界：瓣间距为负落 Failed，错误码 7（CODE_SPACING），非法计数 +1。 */
    @Test
    fun `negative spacing fails with spacing code`() {
        val h = host()
        inspect(
            h,
            listOf(BlankSample(x = 1.0, y = 1.0, spacingMm = -1, lightness = 30, saturation = 20)),
        )
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(MumeblankHost.CODE_SPACING, h.state.errorCode)
        assertEquals(1, h.stats.invalidCount)
    }

    /** 统计累加与复位：两次事件 eventTotal=2；复位回 Empty 哨兵，累计统计不清零。 */
    @Test
    fun `reset returns to empty sentinel while stats retained`() {
        val h = host()
        inspect(
            h,
            listOf(
                BlankSample(x = 1.0, y = 1.0, spacingMm = 50, lightness = 30, saturation = 20),
                BlankSample(x = 2.0, y = 1.0, spacingMm = 50, lightness = 40, saturation = 30),
            ),
        )
        h.dispatch(BlankEvent.Reset)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(BlankMark.NONE, h.lastMark)
        assertEquals(0, h.state.sampleCount)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }
}
