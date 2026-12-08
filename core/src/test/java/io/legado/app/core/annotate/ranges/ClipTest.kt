package io.legado.app.core.annotate.ranges

import io.legado.app.core.annotate.ranges.clip.ClipSegment
import io.legado.app.core.annotate.ranges.clip.RangeClipper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [RangeClipper] 高亮叠压裁切单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：跨章不相交、同章求差集、居中裁两片、整盖留痕、左右残片、
 * 多遮罩裂片、注 id 保留、新段零长忽略、逆序归一、同输入确定性。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class ClipTest {

    /** 夹具快捷构造段。 */
    private fun seg(
        chapter: Int = 0,
        start: Int,
        end: Int,
        noteId: String = "",
    ): ClipSegment = ClipSegment(chapter, start, end, noteId)

    /** 夹具快捷发起裁切。 */
    private fun clip(old: List<ClipSegment>, fresh: List<ClipSegment>) =
        RangeClipper.clip(old, fresh)

    @Test
    fun `无新段叠压时旧段全部存活`() {
        // 红点：空遮罩走进减法分支误删旧段，或 covered 误计。
        val result = clip(listOf(seg(start = 0, end = 4), seg(start = 6, end = 10)), emptyList())
        assertEquals(2, result.survivors.size)
        assertEquals(0, result.covered.size)
    }

    @Test
    fun `跨章新段不压旧段`() {
        // 红点：跨章段被当成同章遮罩求差，旧段被误裁。
        val result = clip(listOf(seg(chapter = 0, start = 0, end = 8)), listOf(seg(chapter = 1, start = 2, end = 6)))
        assertEquals(1, result.survivors.size)
        assertEquals(8, result.survivors.first().end)
    }

    @Test
    fun `新段居中把旧段裁成两片且保留注 id`() {
        // 红点：只留一片、边界取错，或残片 noteId 丢失。
        val result = clip(
            listOf(seg(start = 0, end = 10, noteId = "a")),
            listOf(seg(start = 4, end = 6)),
        )
        assertEquals(2, result.survivors.size)
        assertEquals(0, result.survivors[0].start)
        assertEquals(4, result.survivors[0].end)
        assertEquals("a", result.survivors[1].noteId)
    }

    @Test
    fun `整段被覆盖进留痕不静默丢`() {
        // 红点：全盖段未进 covered，或 traces 为空导致身份不可追溯。
        val result = clip(listOf(seg(start = 2, end = 6, noteId = "x")), listOf(seg(start = 0, end = 8)))
        assertEquals(0, result.survivors.size)
        assertEquals(1, result.covered.size)
        assertEquals(1, result.report.traces.size)
    }

    @Test
    fun `左侧部分重叠只余右片`() {
        // 红点：遮罩左伸时残片起点算错，或把左侧已盖区又吐回。
        val result = clip(listOf(seg(start = 2, end = 8)), listOf(seg(start = 0, end = 4)))
        assertEquals(1, result.survivors.size)
        assertEquals(4, result.survivors.first().start)
    }

    @Test
    fun `右侧部分重叠只余左片`() {
        // 红点：遮罩右伸时残片终点算错。
        val result = clip(listOf(seg(start = 2, end = 8)), listOf(seg(start = 6, end = 10)))
        assertEquals(1, result.survivors.size)
        assertEquals(6, result.survivors.first().end)
    }

    @Test
    fun `两条新段把旧段裁成三片`() {
        // 红点：多遮罩相减时残片粘连或漏片。
        val result = clip(
            listOf(seg(start = 0, end = 10)),
            listOf(seg(start = 2, end = 3), seg(start = 5, end = 6)),
        )
        assertEquals(3, result.survivors.size)
        assertEquals(2, result.survivors[0].end)
        assertEquals(6, result.survivors[2].start)
    }

    @Test
    fun `裂成多片的旧段计入 splitCount`() {
        // 红点：split 口径漏计，上层无法区分「整片存活」与「裂片存活」。
        val result = clip(
            listOf(seg(start = 0, end = 10, noteId = "a")),
            listOf(seg(start = 4, end = 6)),
        )
        assertEquals(1, result.report.splitCount)
    }

    @Test
    fun `新段零长被忽略且旧段全留`() {
        // 红点：零长遮罩把旧段裁出零长片，或 freshZeroIgnored 未计数。
        val result = clip(listOf(seg(start = 0, end = 10)), listOf(seg(start = 4, end = 4)))
        assertEquals(1, result.survivors.size)
        assertEquals(1, result.report.freshZeroIgnored)
    }

    @Test
    fun `旧段零长不参与裁切`() {
        // 红点：旧零长段被当成全盖留痕，污染 covered 清单。
        val result = clip(listOf(seg(start = 3, end = 3)), listOf(seg(start = 0, end = 8)))
        assertEquals(0, result.survivors.size)
        assertEquals(0, result.covered.size)
    }

    @Test
    fun `逆序新段归一后生效裁切`() {
        // 红点：start>end 遮罩未交换，差集口径为空导致旧段漏裁。
        val result = clip(listOf(seg(start = 0, end = 10)), listOf(seg(start = 6, end = 4)))
        assertEquals(2, result.survivors.size)
        assertEquals(4, result.survivors[0].end)
    }

    @Test
    fun `全盖留痕条目携带原注 id`() {
        // 红点：留痕快照丢 id，上层无法回显被盖批注身份。
        val result = clip(listOf(seg(start = 2, end = 6, noteId = "keep-id")), listOf(seg(start = 0, end = 8)))
        assertEquals("keep-id", result.report.traces.first().noteId)
    }

    @Test
    fun `同输入两次调用结果逐字一致`() {
        // 红点：并集 / 排序含不确定遍历，两次输出不等。
        val old = listOf(seg(start = 1, end = 9), seg(start = 0, end = 3))
        val fresh = listOf(seg(start = 4, end = 5), seg(start = 2, end = 2))
        val first = clip(old, fresh)
        val second = clip(old, fresh)
        assertEquals(first.survivors, second.survivors)
        assertEquals(first.covered, second.covered)
    }
}
