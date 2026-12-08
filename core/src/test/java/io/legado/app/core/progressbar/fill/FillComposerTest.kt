package io.legado.app.core.progressbar.fill

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FillComposer] 分段填充单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：空书回空态、空章不计总长、落点钳制、贴边归并、
 * 已读 / 未读分段、钳制开关关闭判脏、同输入确定性。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class FillComposerTest {

    /** 夹具快捷构造章节长度。 */
    private fun ch(index: Int, length: Int): ChapterLen = ChapterLen(index, length)

    /** 夹具快捷发起组合；策略可覆写，时刻入参固定为 1000L。 */
    private fun compose(
        chapters: List<ChapterLen>,
        chapter: Int = 0,
        offset: Int = 0,
        policy: FillPolicy = FillPolicy.defaultPolicy(),
    ) = FillComposer.compose(chapters, chapter, offset, nowMs = 1000L, policy = policy)

    @Test
    fun `空书回空态且落点比例归零`() {
        // 红点：空表走进分段分支产出幽灵段，或 emptyBookFallback 未置位。
        val outcome = compose(emptyList())
        assertEquals(0, outcome.segments.size)
        assertEquals(true, outcome.report.emptyBookFallback)
        assertEquals(0f, outcome.readFraction, 1e-6f)
    }

    @Test
    fun `全部章节零长度回空态`() {
        // 红点：总长 <=0 仍做比例除法，或空态标记缺失。
        val outcome = compose(listOf(ch(0, 0), ch(1, -3)))
        assertEquals(0, outcome.segments.size)
        assertEquals(0, outcome.report.segmentCount)
        assertEquals(true, outcome.report.emptyBookFallback)
    }

    @Test
    fun `落点贴首出整条未读`() {
        // 红点：贴 0 仍拆两段，产出不可见的幽灵已读短段。
        val outcome = compose(listOf(ch(0, 100)), chapter = 0, offset = 0)
        assertEquals(1, outcome.segments.size)
        assertEquals(FillKind.Unread, outcome.segments.first().kind)
        assertEquals(0f, outcome.readFraction, 1e-6f)
    }

    @Test
    fun `读到贴尾出整条已读`() {
        // 红点：贴 1 仍拆两段，或已读段终点未到 1。
        val outcome = compose(listOf(ch(0, 100)), chapter = 0, offset = 100)
        assertEquals(1, outcome.segments.size)
        assertEquals(FillKind.Read, outcome.segments.first().kind)
        assertEquals(1f, outcome.readFraction, 1e-6f)
    }

    @Test
    fun `中间落点拆已读未读两段`() {
        // 红点：分段顺序颠倒，或已读 / 未读归属标反。
        val outcome = compose(listOf(ch(0, 100), ch(1, 100)), chapter = 0, offset = 50)
        assertEquals(2, outcome.segments.size)
        assertEquals(FillKind.Read, outcome.segments[0].kind)
        assertEquals(FillKind.Unread, outcome.segments[1].kind)
        assertEquals(0.25f, outcome.readFraction, 1e-6f)
    }

    @Test
    fun `章序为负钳制到首章并计数`() {
        // 红点：负章序未钳制走进长度取下标分支，或 clampedOverflow 未计数。
        val outcome = compose(listOf(ch(0, 100), ch(1, 100)), chapter = -1, offset = 10)
        assertEquals(1, outcome.report.clampedOverflow)
        assertTrue(outcome.segments.isNotEmpty())
    }

    @Test
    fun `章序超末章钳制到末章并计数`() {
        // 红点：越界章序未钳制，或钳制计数漏记。
        val outcome = compose(listOf(ch(0, 100), ch(1, 100)), chapter = 5, offset = 10)
        assertEquals(1, outcome.report.clampedOverflow)
        assertTrue(outcome.segments.isNotEmpty())
    }

    @Test
    fun `章内负偏移钳制到零`() {
        // 红点：负偏移未钳制，比例算出负值。
        val outcome = compose(listOf(ch(0, 100)), chapter = 0, offset = -8)
        assertEquals(1, outcome.report.clampedOverflow)
        assertEquals(0f, outcome.readFraction, 1e-6f)
    }

    @Test
    fun `偏移超本章钳制到章长`() {
        // 红点：超章偏移未钳制，落点比例超出本章边界。
        val outcome = compose(listOf(ch(0, 100)), chapter = 0, offset = 150)
        assertEquals(1, outcome.report.clampedOverflow)
        assertEquals(1f, outcome.readFraction, 1e-6f)
    }

    @Test
    fun `空章不计入总长但合法书仍出段`() {
        // 红点：空章长度被当成正数撑大分母，或空章留痕缺失。
        val outcome = compose(listOf(ch(0, 0), ch(1, 100)), chapter = 1, offset = 50)
        assertEquals(1, outcome.report.chapterCount)
        assertTrue(outcome.segments.isNotEmpty())
        assertTrue(outcome.report.traces.any { it.reason.contains("空章") })
    }

    @Test
    fun `钳制开关关闭时章序越界判脏回空态`() {
        // 红点：clampToBounds=false 仍静默钳制，脏落点没有走判脏分支。
        val policy = FillPolicy(clampToBounds = false, tolerance = 1e-6f)
        val outcome = compose(listOf(ch(0, 100)), chapter = -2, offset = 0, policy = policy)
        assertEquals(0, outcome.segments.size)
        assertEquals(true, outcome.report.emptyBookFallback)
    }

    @Test
    fun `跨卷溢出偏移越界钳制到章长`() {
        // 红点：超章偏移未钳制，落点比例穿出本章边界。
        val outcome = compose(listOf(ch(0, 100)), chapter = 0, offset = 300)
        assertEquals(1f, outcome.readFraction, 1e-6f)
        assertTrue(outcome.report.traces.any { it.reason.contains("偏移越界") })
    }

    @Test
    fun `同输入两次调用结果逐字一致`() {
        // 红点：组合含顺序不确定遍历，两次分段清单不等。
        val chapters = listOf(ch(0, 120), ch(1, 80), ch(2, 100))
        val first = compose(chapters, chapter = 1, offset = 20)
        val second = compose(chapters, chapter = 1, offset = 20)
        assertEquals(first.segments, second.segments)
        assertEquals(first.report.traces, second.report.traces)
    }
}
