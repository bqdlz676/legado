package io.legado.app.core.note

import io.legado.app.core.note.HighlightIntervalResolver.ColoredSegment
import io.legado.app.core.note.HighlightIntervalResolver.HighlightInput
import io.legado.app.core.note.HighlightIntervalResolver.HighlightMark
import io.legado.app.core.note.HighlightIntervalResolver.TraceRelation
import io.legado.app.core.note.HighlightIntervalResolver.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HighlightIntervalResolver] 高亮区间裁决单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：半开 [start, end)；朱砂 > 暖金 > 铜 > 墨 > 留白；
 * 相邻不合并；包含取外层、内层留痕；空表 / 非法 / 越界 / 未知类型 / 超量各有封闭
 * 分支；输出升序、不重叠、确定性。每条用例标注「改坏哪条生产规则会让它红」。
 */
class HighlightIntervalResolverTest {

    /** 夹具快捷构造区间；未给章长默认 100，越界用例单独覆盖。 */
    private fun seg(start: Int, end: Int, mark: String): HighlightInput =
        HighlightInput(start = start, end = end, mark = mark)

    /** 夹具快捷裁决；vararg 顺序即原始下标，留痕回源用。 */
    private fun resolve(
        vararg inputs: HighlightInput,
        chapterLength: Int = 100,
    ): Verdict = HighlightIntervalResolver.resolve(inputs.toList(), chapterLength)

    @Test
    fun `重叠同色区间相邻处保持两段且档位不变`() {
        // 红点：同色被错误拼成一段、或重叠格档位取错，段数 / 边界 / 档位断言会红。
        val resolved = resolve(seg(0, 10, "朱砂"), seg(5, 15, "朱砂")) as Verdict.Resolved
        assertEquals(2, resolved.segments.size)
        assertEquals(HighlightMark.ZHU_SHA, resolved.segments[0].mark)
        assertEquals(HighlightMark.ZHU_SHA, resolved.segments[1].mark)
        assertEquals(10, resolved.segments[0].end)
        assertEquals(10, resolved.segments[1].start)
    }

    @Test
    fun `重叠异色重叠段取高优先级朱砂`() {
        // 红点：优先级反序（墨压住朱砂）、或重叠段被切成碎片，档位与区间断言会红。
        val resolved = resolve(seg(0, 10, "墨"), seg(5, 15, "朱砂")) as Verdict.Resolved
        assertEquals(2, resolved.segments.size)
        assertEquals(HighlightMark.MO, resolved.segments[0].mark)
        assertEquals(0, resolved.segments[0].start)
        assertEquals(5, resolved.segments[0].end)
        assertEquals(HighlightMark.ZHU_SHA, resolved.segments[1].mark)
        assertEquals(5, resolved.segments[1].start)
        assertEquals(15, resolved.segments[1].end)
    }

    @Test
    fun `end 等于下一 start 相邻不合并保持两段`() {
        // 红点：相邻两段被合并成一段，段数与边界断言会红。
        val resolved = resolve(seg(0, 5, "朱砂"), seg(5, 10, "暖金")) as Verdict.Resolved
        assertEquals(2, resolved.segments.size)
        assertEquals(5, resolved.segments[0].end)
        assertEquals(5, resolved.segments[1].start)
        assertEquals(HighlightMark.ZHU_SHA, resolved.segments[0].mark)
        assertEquals(HighlightMark.WEN_JIN, resolved.segments[1].mark)
    }

    @Test
    fun `相邻同色也不合并仍保持两段`() {
        // 红点：仅按档位合并相邻格、忽略来源区间，段数会被压成 1。
        val resolved = resolve(seg(0, 5, "墨"), seg(5, 10, "墨")) as Verdict.Resolved
        assertEquals(2, resolved.segments.size)
        assertEquals(5, resolved.segments[0].end)
        assertEquals(5, resolved.segments[1].start)
    }

    @Test
    fun `完全包含取外层内层整体留痕不切碎片`() {
        // 红点：内层把外层挖穿成碎片、或内层胜出外段，段数 / 留痕关系断言会红。
        val resolved = resolve(seg(0, 20, "朱砂"), seg(5, 10, "墨")) as Verdict.Resolved
        assertEquals(1, resolved.segments.size)
        assertEquals(0, resolved.segments[0].start)
        assertEquals(20, resolved.segments[0].end)
        assertEquals(HighlightMark.ZHU_SHA, resolved.segments[0].mark)
        assertEquals(1, resolved.traces.size)
        val trace = resolved.traces[0]
        assertEquals(1, trace.sourceIndex)
        assertEquals(5, trace.start)
        assertEquals(10, trace.end)
        assertEquals(HighlightMark.MO, trace.loserMark)
        assertEquals(HighlightMark.ZHU_SHA, trace.winnerMark)
        assertEquals(TraceRelation.CONTAINED_INNER, trace.relation)
    }

    @Test
    fun `空区间列表返回无区间态`() {
        // 红点：空表被解成空 Resolved 或抛异常，类型断言会红。
        assertTrue(resolve() is Verdict.Empty)
    }

    @Test
    fun `start 为负返回区间非法并带原始下标`() {
        // 红点：负起点被静默当成 0 兜底，类型与下标断言会红。
        val bad = resolve(seg(-1, 5, "墨")) as Verdict.InvalidInterval
        assertEquals(0, bad.badIndex)
        assertEquals(-1, bad.start)
        assertEquals(5, bad.end)
    }

    @Test
    fun `end 小于 start 返回区间非法`() {
        // 红点：倒序区间被交换后照常裁决，类型断言会红。
        val bad = resolve(seg(5, 3, "墨")) as Verdict.InvalidInterval
        assertEquals(0, bad.badIndex)
        assertEquals(5, bad.start)
        assertEquals(3, bad.end)
    }

    @Test
    fun `end 等于 start 退化为非法区间`() {
        // 红点：零长区间被当作合法空段吞掉，类型断言会红。
        assertTrue(resolve(seg(4, 4, "铜")) is Verdict.InvalidInterval)
    }

    @Test
    fun `end 超出章长返回越界态不静默裁剪`() {
        // 红点：越界区间被裁到章长以内继续裁决，类型断言会红。
        val out = resolve(seg(0, 101, "墨"), chapterLength = 100) as Verdict.OutOfBounds
        assertEquals(0, out.badIndex)
        assertEquals(101, out.end)
        assertEquals(100, out.chapterLength)
    }

    @Test
    fun `start 落在章长之外返回越界态`() {
        // 红点：起点等于章长被当作合法开区间，类型断言会红。
        assertTrue(resolve(seg(100, 101, "墨"), chapterLength = 100) is Verdict.OutOfBounds)
    }

    @Test
    fun `未知标记名返回未知类型态并带下标`() {
        // 红点：未知名被兜底成最低档留白，类型与下标断言会红。
        val unknown = resolve(seg(0, 5, "墨"), seg(5, 10, "玄色")) as Verdict.UnknownMarkType
        assertEquals(1, unknown.badIndex)
        assertEquals("玄色", unknown.mark)
    }

    @Test
    fun `未知类型不被当作最低优先级吞掉`() {
        // 红点：含未知名的批次照常 Resolved，反类型断言会红。
        val verdict = resolve(seg(0, 5, "留白"), seg(2, 7, "石青"))
        assertTrue(verdict is Verdict.UnknownMarkType)
        assertFalse(verdict is Verdict.Resolved)
    }

    @Test
    fun `区间数超上限返回超量拒绝`() {
        // 红点：超量批次被截断前缀继续裁决，类型 / 计数断言会红。
        val inputs = List(HighlightIntervalResolver.MAX_INTERVALS + 1) { seg(it, it + 1, "墨") }
        val over = HighlightIntervalResolver.resolve(
            inputs,
            chapterLength = HighlightIntervalResolver.MAX_INTERVALS + 2,
        ) as Verdict.OverQuota
        assertEquals(HighlightIntervalResolver.MAX_INTERVALS + 1, over.count)
        assertEquals(HighlightIntervalResolver.MAX_INTERVALS, over.limit)
    }

    @Test
    fun `成功结果着色段两两互不相交`() {
        // 红点：裁后段仍有重叠，端点比较断言会红。
        val resolved = resolve(
            seg(0, 12, "朱砂"),
            seg(3, 8, "墨"),
            seg(8, 15, "暖金"),
            seg(20, 25, "铜"),
            seg(22, 30, "墨"),
        ) as Verdict.Resolved
        for (i in 1 until resolved.segments.size) {
            assertTrue(resolved.segments[i - 1].end <= resolved.segments[i].start)
        }
    }

    @Test
    fun `成功结果着色段按 start 升序`() {
        // 红点：输出顺序乱序，起点比较断言会红。
        val resolved = resolve(
            seg(30, 35, "墨"),
            seg(0, 10, "朱砂"),
            seg(12, 18, "暖金"),
        ) as Verdict.Resolved
        for (i in 1 until resolved.segments.size) {
            assertTrue(resolved.segments[i - 1].start <= resolved.segments[i].start)
        }
    }

    @Test
    fun `同输入两次裁决结果完全一致确定性`() {
        // 红点：同输入两次输出段 / 留痕不一致，equals 断言会红。
        val inputs = listOf(seg(0, 12, "朱砂"), seg(3, 8, "墨"), seg(8, 15, "暖金"))
        val first = HighlightIntervalResolver.resolve(inputs, 100) as Verdict.Resolved
        val second = HighlightIntervalResolver.resolve(inputs, 100) as Verdict.Resolved
        assertEquals(first.segments, second.segments)
        assertEquals(first.traces, second.traces)
    }

    @Test
    fun `同档位并列重叠取下标小者胜`() {
        // 红点：并列时按下标大者或乱序取胜，留痕下标断言会红。
        val resolved = resolve(seg(0, 10, "墨"), seg(0, 10, "墨")) as Verdict.Resolved
        assertEquals(1, resolved.segments.size)
        assertEquals(0, resolved.segments[0].start)
        assertEquals(10, resolved.segments[0].end)
        assertEquals(1, resolved.traces.size)
        assertEquals(1, resolved.traces[0].sourceIndex)
    }

    @Test
    fun `部分重叠败方留痕为部分覆盖关系`() {
        // 红点：部分覆盖被误标成整体包含，关系 / 胜方档位断言会红。
        val resolved = resolve(seg(0, 10, "墨"), seg(5, 15, "朱砂")) as Verdict.Resolved
        assertEquals(1, resolved.traces.size)
        val trace = resolved.traces[0]
        assertEquals(0, trace.sourceIndex)
        assertEquals(TraceRelation.PARTIALLY_OVERWRITTEN, trace.relation)
        assertEquals(HighlightMark.MO, trace.loserMark)
        assertEquals(HighlightMark.ZHU_SHA, trace.winnerMark)
    }

    @Test
    fun `留痕序列按原始下标升序`() {
        // 红点：留痕乱序，sourceIndex 列表断言会红。
        val resolved = resolve(
            seg(10, 20, "墨"),
            seg(30, 40, "铜"),
            seg(5, 45, "朱砂"),
        ) as Verdict.Resolved
        assertEquals(listOf(0, 1), resolved.traces.map { it.sourceIndex })
    }

    @Test
    fun `mark name reverse lookup hits known and null unknown`() {
        assertEquals(HighlightMark.TONG, HighlightMark.fromName("铜"))
        assertEquals(null, HighlightMark.fromName("石青"))
    }

    @Test
    fun `priority ordinal order cinnabar top blank bottom`() {
        assertEquals(0, HighlightMark.ZHU_SHA.ordinal)
        assertEquals(4, HighlightMark.LIU_BAI.ordinal)
    }

    @Test
    fun `包含内层之外的未覆盖空隙不产着色段`() {
        // 红点：内层 / 外层之外的空白位置被补出默认段，段数与区间断言会红。
        val resolved = resolve(seg(5, 45, "朱砂"), seg(10, 20, "墨")) as Verdict.Resolved
        assertEquals(1, resolved.segments.size)
        val segment: ColoredSegment = resolved.segments[0]
        assertEquals(5, segment.start)
        assertEquals(45, segment.end)
    }
}
