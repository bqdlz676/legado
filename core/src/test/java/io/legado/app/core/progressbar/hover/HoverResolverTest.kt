package io.legado.app.core.progressbar.hover

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HoverResolver] 悬停反查单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：空参照兜底、二分直接命中、首尾越界回退、章间空隙就近回退、
 * 回退开关关闭判未命中、贴边命中、未排序参照仍可反查、同输入确定性。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class HoverResolverTest {

    /** 夹具快捷构造章节参照。 */
    private fun ref(index: Int, start: Float, end: Float, title: String): ChapterRef =
        ChapterRef(index, start, end, title)

    /** 夹具快捷发起反查；策略可覆写，时刻入参固定为 1000L。 */
    private fun resolve(
        refs: List<ChapterRef>,
        position: Float,
        policy: HoverPolicy = HoverPolicy.defaultPolicy(),
    ) = HoverResolver.resolve(refs, position, nowMs = 1000L, policy = policy)

    private val threeRefs = listOf(
        ref(0, 0f, 0.3f, "第一章"),
        ref(1, 0.3f, 0.7f, "第二章"),
        ref(2, 0.7f, 1f, "第三章"),
    )

    @Test
    fun `空参照出空身份且标记回退`() {
        // 红点：空表走进二分分支抛异常，或空身份字段残留脏值。
        val outcome = resolve(emptyList(), 0.5f)
        assertEquals(-1, outcome.result.chapterIndex)
        assertEquals("", outcome.result.title)
        assertEquals(true, outcome.result.fallback)
    }

    @Test
    fun `首章区间内二分命中`() {
        // 红点：首章内落点未命中，或命中归属标到别章。
        val outcome = resolve(threeRefs, 0.15f)
        assertEquals(true, outcome.result.matched)
        assertEquals(0, outcome.result.chapterIndex)
        assertEquals("第一章", outcome.result.title)
    }

    @Test
    fun `末章区间内二分命中`() {
        // 红点：末章内落点二分下标算偏，命中失败。
        val outcome = resolve(threeRefs, 0.85f)
        assertEquals(true, outcome.result.matched)
        assertEquals(2, outcome.result.chapterIndex)
    }

    @Test
    fun `中间章区间内二分命中`() {
        // 红点：中间章落点被边界参照截胡，命中章序不对。
        val outcome = resolve(threeRefs, 0.5f)
        assertEquals(true, outcome.result.matched)
        assertEquals(1, outcome.result.chapterIndex)
        assertEquals("第二章", outcome.result.title)
    }

    @Test
    fun `落点早于首章回退首章并记越界`() {
        // 红点：越界落点未回退首章，或 outOfRangeCount 未计数。
        val outcome = resolve(threeRefs, -0.2f)
        assertEquals(true, outcome.result.fallback)
        assertEquals(0, outcome.result.chapterIndex)
        assertEquals(1, outcome.report.outOfRangeCount)
    }

    @Test
    fun `落点晚于末章回退末章并记越界`() {
        // 红点：越界落点未回退末章，或越界计数漏记。
        val outcome = resolve(threeRefs, 1.3f)
        assertEquals(true, outcome.result.fallback)
        assertEquals(2, outcome.result.chapterIndex)
        assertEquals(1, outcome.report.outOfRangeCount)
    }

    @Test
    fun `章间空隙等距回退左章`() {
        // 红点：等距空隙取错方向，或回退计数未记。
        val refs = listOf(ref(0, 0f, 0.4f, "甲"), ref(1, 0.6f, 1f, "乙"))
        val outcome = resolve(refs, 0.5f)
        assertEquals(false, outcome.result.matched)
        assertEquals(0, outcome.result.chapterIndex)
        assertEquals(1, outcome.report.fallbackCount)
    }

    @Test
    fun `章间空隙就近回退右章`() {
        // 红点：右章更近却回退左章，距离比较方向写反。
        val refs = listOf(ref(0, 0f, 0.4f, "甲"), ref(1, 0.6f, 1f, "乙"))
        val outcome = resolve(refs, 0.55f)
        assertEquals(1, outcome.result.chapterIndex)
        assertEquals("乙", outcome.result.title)
    }

    @Test
    fun `空隙回退开关关闭判未命中`() {
        // 红点：fallbackToNearest=false 仍给回退身份，开关未生效。
        val policy = HoverPolicy(tolerance = 1e-6f, fallbackToNearest = false)
        val refs = listOf(ref(0, 0f, 0.4f, "甲"), ref(1, 0.6f, 1f, "乙"))
        val outcome = resolve(refs, 0.5f, policy)
        assertEquals(-1, outcome.result.chapterIndex)
        assertEquals(false, outcome.result.matched)
        assertEquals(false, outcome.result.fallback)
    }

    @Test
    fun `章节边界贴边按命中处理`() {
        // 红点：恰好在章起点的落点因容差抖动落进空隙，命中失败。
        val outcome = resolve(threeRefs, 0.3f)
        assertEquals(true, outcome.result.matched)
        assertEquals(1, outcome.result.chapterIndex)
    }

    @Test
    fun `未排序参照清单仍能二分命中`() {
        // 红点：反查假定入参有序，乱序输入时下标错乱命中失败。
        val shuffled = listOf(threeRefs[2], threeRefs[0], threeRefs[1])
        val outcome = resolve(shuffled, 0.5f)
        assertEquals(true, outcome.result.matched)
        assertEquals(1, outcome.result.chapterIndex)
    }

    @Test
    fun `同输入两次调用结果逐字一致`() {
        // 红点：反查含顺序不确定遍历，两次结果不等。
        val first = resolve(threeRefs, 0.42f)
        val second = resolve(threeRefs, 0.42f)
        assertEquals(first.result, second.result)
        assertEquals(first.report.traces, second.report.traces)
    }
}
