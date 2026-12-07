package io.legado.app.core.tocindex.jump

import io.legado.app.core.tocindex.jump.JumpResult.EmptyCatalog
import io.legado.app.core.tocindex.jump.JumpResult.Located
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [JumpLocator] 章节跳转定位单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：锚点精确命中、越界夹紧、章节号精确命中、最近邻、端点夹紧、
 * 并列先现、空目录、回退距离。每条用例标注「改坏哪条生产规则会让它红」。
 */
class JumpLocatorTest {

    /** 夹具快捷构造定位条目；anchor 与章节号独立给定。 */
    private fun entry(anchor: Int, no: Int, title: String): JumpEntry =
        JumpEntry(anchorIndex = anchor, chapterNo = no, title = title)

    /** 夹具标准目录：号 10 / 20 / 30，锚点 0 / 1 / 2。 */
    private fun sample(): List<JumpEntry> =
        listOf(entry(0, 10, "第一章"), entry(1, 20, "第二章"), entry(2, 30, "第三章"))

    /** 夹具断言结果为 [Located] 并取出命中目标；落空态时直接由类型断言红。 */
    private fun located(result: JumpResult): Located = result as Located

    @Test
    fun `锚点精确命中记 DIRECT`() {
        // 红点：命中条目错位或来源被记成回退，目标字段与计数断言会红。
        val result = located(JumpLocator.locateByAnchor(1, sample(), 1000L))

        assertEquals(JumpSource.DIRECT, result.target.source)
        assertEquals(1, result.target.anchorIndex)
        assertEquals(20, result.target.chapterNo)
        assertEquals(0, result.target.fallbackDistance)
        assertEquals(1, result.report.directHits)
    }

    @Test
    fun `负下标夹紧首条记端点回退`() {
        // 红点：负下标抛异常或落错端点，来源、端点与偏移断言会红。
        val result = located(JumpLocator.locateByAnchor(-2, sample(), 1000L))

        assertEquals(JumpSource.FALLBACK_CLAMP, result.target.source)
        assertEquals(0, result.target.anchorIndex)
        assertEquals(2, result.target.fallbackDistance)
        assertEquals(1, result.report.fallbackClampCount)
    }

    @Test
    fun `超尾下标夹紧末条`() {
        // 红点：超尾下标落回首条或越界放行，末条锚点与偏移断言会红。
        val result = located(JumpLocator.locateByAnchor(5, sample(), 1000L))

        assertEquals(JumpSource.FALLBACK_CLAMP, result.target.source)
        assertEquals(2, result.target.anchorIndex)
        assertEquals(3, result.target.fallbackDistance)
    }

    @Test
    fun `章节号精确命中记 DIRECT`() {
        // 红点：章节号命中错位或被记成最近邻，号、锚点与计数断言会红。
        val result = located(JumpLocator.locateByChapterNo(20, sample(), 1000L))

        assertEquals(JumpSource.DIRECT, result.target.source)
        assertEquals(20, result.target.chapterNo)
        assertEquals(1, result.target.anchorIndex)
        assertEquals(1, result.report.directHits)
    }

    @Test
    fun `章节号小于最小最近邻回落首条`() {
        // 红点：越界号落错端点或距离算错，来源、号差断言会红。
        val result = located(JumpLocator.locateByChapterNo(5, sample(), 1000L))

        assertEquals(JumpSource.FALLBACK_NEAREST, result.target.source)
        assertEquals(10, result.target.chapterNo)
        assertEquals(5, result.target.fallbackDistance)
        assertEquals(1, result.report.fallbackNearestCount)
    }

    @Test
    fun `章节号大于最大最近邻回落末条`() {
        // 红点：超大号落回首条，末条章节号与距离断言会红。
        val result = located(JumpLocator.locateByChapterNo(35, sample(), 1000L))

        assertEquals(30, result.target.chapterNo)
        assertEquals(5, result.target.fallbackDistance)
    }

    @Test
    fun `夹紧策略章节号越界落端点`() {
        // 红点：夹紧策略下越界号仍走最近邻，来源与端点断言会红。
        val policy = JumpPolicy(
            anchorFallback = FallbackMode.CLAMP_EDGE,
            chapterNoFallback = FallbackMode.CLAMP_EDGE,
        )
        val low = located(JumpLocator.locateByChapterNo(5, sample(), 1000L, policy))
        val high = located(JumpLocator.locateByChapterNo(35, sample(), 1000L, policy))

        assertEquals(JumpSource.FALLBACK_CLAMP, low.target.source)
        assertEquals(10, low.target.chapterNo)
        assertEquals(JumpSource.FALLBACK_CLAMP, high.target.source)
        assertEquals(30, high.target.chapterNo)
    }

    @Test
    fun `并列最近邻取先现条目`() {
        // 红点：并列差值取了后现者，章节号断言会红。
        val result = located(JumpLocator.locateByChapterNo(15, sample(), 1000L))

        assertEquals(10, result.target.chapterNo)
        assertEquals(5, result.target.fallbackDistance)
    }

    @Test
    fun `空目录两种入口均落空目录态`() {
        // 红点：空表被猜成默认章或落成功落点，类型断言会红。
        val byAnchor = JumpLocator.locateByAnchor(0, emptyList(), 1000L)
        val byNo = JumpLocator.locateByChapterNo(1, emptyList(), 1000L)

        assertTrue(byAnchor is EmptyCatalog)
        assertTrue(byNo is EmptyCatalog)
    }

    @Test
    fun `回退距离记号差绝对值`() {
        // 红点：距离带符号或漏算，号差断言会红。
        val result = located(JumpLocator.locateByChapterNo(25, sample(), 1000L))

        assertEquals(20, result.target.chapterNo)
        assertEquals(5, result.target.fallbackDistance)
    }
}
