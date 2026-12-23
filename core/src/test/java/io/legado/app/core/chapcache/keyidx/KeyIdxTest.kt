package io.legado.app.core.chapcache.keyidx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ChapterRange] / [RangeKey] / [RangeMergePlanner] 纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：区间合法与长度、包含 / 相交 / 相邻判定、键编码回环与非法串拒绝、
 * 相交相邻归一、相离保留、空输入与非法输入分支、归一后有序与计数留痕。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class KeyIdxTest {

    @Test
    fun `合法区间长度与包含判定`() {
        // 红点：长度算成 end-start 漏 +1，或包含边界章被漏掉。
        val range = ChapterRange(3, 7)
        assertTrue(range.valid)
        assertEquals(5, range.size)
        assertTrue(range.contains(5))
        assertTrue(range.contains(3))
        assertTrue(range.contains(7))
        assertFalse(range.contains(9))
    }

    @Test
    fun `相交与相离判定`() {
        // 红点：相交条件写反，或把相离段判成相交。
        val range = ChapterRange(3, 7)
        assertTrue(range.overlaps(ChapterRange(5, 9)))
        assertTrue(range.overlaps(ChapterRange(1, 3)))
        assertFalse(range.overlaps(ChapterRange(9, 10)))
    }

    @Test
    fun `相邻区间可拼接`() {
        // 红点：相邻口径漏 +1，两段连续章号被当成相离保留。
        val range = ChapterRange(3, 7)
        assertTrue(range.adjacent(ChapterRange(8, 10)))
        assertFalse(range.adjacent(ChapterRange(9, 10)))
    }

    @Test
    fun `键编码稳定且同区间同键`() {
        // 红点：编码混入对象身份或迭代序，同段两次编码不一致。
        assertEquals("3-7", RangeKey.encode(ChapterRange(3, 7)))
        assertTrue(RangeKey.same(ChapterRange(3, 7), ChapterRange(3, 7)))
        assertFalse(RangeKey.same(ChapterRange(3, 7), ChapterRange(3, 8)))
    }

    @Test
    fun `解析回环一致且非法串拒绝`() {
        // 红点：解析放宽到乱码形态，或负端点被当成合法区间。
        val parsed = RangeKey.parse("3-7")
        assertEquals(ChapterRange(3, 7), parsed)
        assertNull(RangeKey.parse("1-2-3"))
        assertNull(RangeKey.parse("x-7"))
        assertNull(RangeKey.parse("-1-7"))
        assertNull(RangeKey.parse("7-3"))
        assertNull(RangeKey.parse(""))
    }

    @Test
    fun `空区间与负章号标记非法`() {
        // 红点：空区间被当成合法段参与合并，或负章号逃过校验。
        assertFalse(ChapterRange(7, 3).valid)
        assertFalse(ChapterRange(-1, 5).valid)
        assertEquals(0, ChapterRange(7, 3).size)
    }

    @Test
    fun `相交两段归一为一段`() {
        // 红点：相交段不扩张右端点，合并后仍留两段。
        val verdict = RangeMergePlanner.normalize(
            listOf(ChapterRange(3, 7), ChapterRange(5, 9)),
        )
        assertTrue(verdict is RangeVerdict.Normalized)
        val normalized = verdict as RangeVerdict.Normalized
        assertEquals(1, normalized.mergedCount)
        assertEquals(ChapterRange(3, 9), normalized.merged.first())
        assertEquals(2, normalized.inputCount)
    }

    @Test
    fun `相邻两段归一为连续段`() {
        // 红点：相邻不并入，8-10 被单独保留成一段。
        val verdict = RangeMergePlanner.normalize(
            listOf(ChapterRange(3, 7), ChapterRange(8, 10)),
        )
        val normalized = verdict as RangeVerdict.Normalized
        assertEquals(1, normalized.mergedCount)
        assertEquals(ChapterRange(3, 10), normalized.merged.first())
    }

    @Test
    fun `相离两段各自保留且按起点升序`() {
        // 红点：相离段被误并，或输出顺序退回入参序。
        val verdict = RangeMergePlanner.normalize(
            listOf(ChapterRange(9, 10), ChapterRange(3, 4)),
        )
        val normalized = verdict as RangeVerdict.Normalized
        assertEquals(2, normalized.mergedCount)
        assertEquals(ChapterRange(3, 4), normalized.merged[0])
        assertEquals(ChapterRange(9, 10), normalized.merged[1])
    }

    @Test
    fun `空输入归一为空清单`() {
        // 红点：空输入另造默认区间，或落到拒绝分支。
        val verdict = RangeMergePlanner.normalize(emptyList())
        val normalized = verdict as RangeVerdict.Normalized
        assertTrue(normalized.merged.isEmpty())
        assertEquals(0, normalized.mergedCount)
    }

    @Test
    fun `非法区间走拒绝分支并留痕端点`() {
        // 红点：空区间被静默当成空段跳过，不留痕。
        val verdict = RangeMergePlanner.normalize(listOf(ChapterRange(7, 3)))
        assertTrue(verdict is RangeVerdict.Rejected)
        val rejected = verdict as RangeVerdict.Rejected
        assertEquals(7, rejected.start)
        assertEquals(3, rejected.endInclusive)
    }

    @Test
    fun `多段混合归一后段间既不相交也不相邻`() {
        // 红点：合并扫描漏判连接条件，残留可再并的相邻段。
        val verdict = RangeMergePlanner.normalize(
            listOf(
                ChapterRange(0, 1),
                ChapterRange(2, 4),
                ChapterRange(10, 11),
                ChapterRange(12, 13),
                ChapterRange(5, 5),
            ),
        )
        val normalized = verdict as RangeVerdict.Normalized
        assertEquals(2, normalized.mergedCount)
        assertEquals(ChapterRange(0, 5), normalized.merged[0])
        assertEquals(ChapterRange(10, 13), normalized.merged[1])
    }
}
