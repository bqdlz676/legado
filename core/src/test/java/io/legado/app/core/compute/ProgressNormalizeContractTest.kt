package io.legado.app.core.compute

import io.legado.app.core.compute.ProgressNormalizeContract.ClampBoundary
import io.legado.app.core.compute.ProgressNormalizeContract.ProgressResolveResult
import io.legado.app.core.compute.ProgressNormalizeContract.ProgressResolveResult.InsufficientData
import io.legado.app.core.compute.ProgressNormalizeContract.ReadingProfile
import io.legado.app.core.compute.ProgressNormalizeContract.ProgressResolveResult.Resolved
import io.legado.app.core.compute.ProgressNormalizeContract.ProgressResolveResult.Unresolvable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ProgressNormalizeContract] 阅读进度归一与续读定位单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：章节 / 页 0 起始、百分比闭区间 [0,1]、越界落 [Clamped]
 * 保留原值与边界、拓扑缺失落 [InsufficientData]、章节数变化重定位必须标 [Resolved.approximate]。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class ProgressNormalizeContractTest {

    /** 测试夹具：3 章，页数 [4, 6, 5]，全书 15 页；章号 / 页号均 0 起始。 */
    private val profile = ReadingProfile(chapterCount = 3, pagesPerChapter = listOf(4, 6, 5))

    private fun resolvedOf(result: ProgressResolveResult): Resolved =
        result as Resolved

    @Test
    fun `章节页序号换算为全书百分比`() {
        // 红点：全局页序累加漏章长，第 1 章首页应在第 4 页（4/15），百分比断言会红。
        val result = ProgressNormalizeContract.resolveChapterPage(
            chapterIndex = 1,
            pageIndex = 0,
            offset = 0,
            profile = profile,
        )
        val resolved = resolvedOf(result)
        assertEquals(1, resolved.chapterIndex)
        assertEquals(0, resolved.pageIndex)
        assertEquals(4f / 15f, resolved.percent, 0.0001f)
    }

    @Test
    fun `百分比换算回章节页序号`() {
        // 红点：百分比→全局页用四舍五入而非向下取整，0.5 落点页码断言会红（floor(7.5)=7）。
        val result = ProgressNormalizeContract.resolvePercent(percent = 0.5f, profile = profile)
        val resolved = resolvedOf(result)
        assertEquals(1, resolved.chapterIndex)
        assertEquals(3, resolved.pageIndex)
        assertEquals(0.5f, resolved.percent, 0.0001f)
    }

    @Test
    fun `章节页与百分比互转往返一致`() {
        // 红点：页级百分比口径漏算末章页长，回算后章 / 页任一处断言会红。
        val first = resolvedOf(
            ProgressNormalizeContract.resolveChapterPage(2, 4, 0, profile),
        )
        val roundTrip = resolvedOf(
            ProgressNormalizeContract.resolvePercent(first.percent, profile),
        )
        assertEquals(2, roundTrip.chapterIndex)
        assertEquals(4, roundTrip.pageIndex)
        assertEquals(first.percent, roundTrip.percent, 0.0001f)
    }

    @Test
    fun `负数章节序号夹到首章首页并保留原值`() {
        // 红点：负值被静默当 0 入账而不记 Clamped，分支类型断言或 boundary 断言会红。
        val result = ProgressNormalizeContract.resolveChapterPage(-1, 2, 0, profile)
        assertTrue(result is ProgressResolveResult.Clamped)
        val clamped = result as ProgressResolveResult.Clamped
        assertEquals(-1, clamped.rawChapter)
        assertEquals(ClampBoundary.ChapterBelow, clamped.boundary)
        assertEquals(0, clamped.target.chapterIndex)
        assertEquals(0, clamped.target.pageIndex)
    }

    @Test
    fun `越界大章节序号夹到末章末页`() {
        // 红点：上界越界未夹紧到末章，target 章 / 页断言会红。
        val result = ProgressNormalizeContract.resolveChapterPage(99, 0, 0, profile)
        assertTrue(result is ProgressResolveResult.Clamped)
        val clamped = result as ProgressResolveResult.Clamped
        assertEquals(99, clamped.rawChapter)
        assertEquals(ClampBoundary.ChapterAbove, clamped.boundary)
        assertEquals(2, clamped.target.chapterIndex)
        assertEquals(4, clamped.target.pageIndex)
    }

    @Test
    fun `旧版仅存百分比按全书拓扑换算到页级位置`() {
        // 红点：旧版百分比入口被当成精确章页口径拒绝，分支类型断言会红。
        val result = ProgressNormalizeContract.resolvePercent(percent = 0.25f, profile = profile)
        val resolved = resolvedOf(result)
        // floor(0.25 * 15) = 3 → 第 0 章第 3 页。
        assertEquals(0, resolved.chapterIndex)
        assertEquals(3, resolved.pageIndex)
        assertTrue(resolved.note.contains("百分比"))
    }

    @Test
    fun `章节数变化后旧进度按百分比近似重定位并标注近似`() {
        // 红点：重定位结果未标 approximate，或伪装成精确口径，approximate 断言会红。
        val result = ProgressNormalizeContract.relocateStale(
            oldChapterIndex = 7,
            oldPageIndex = 3,
            oldChapterCount = 10,
            oldPercent = null,
            profile = profile,
        )
        val resolved = resolvedOf(result)
        assertTrue(resolved.approximate)
        assertTrue(resolved.note.contains("近似"))
        // 旧占比 7/10 = 0.7 → floor(0.7 * 15) = 10 → 新拓扑第 2 章第 0 页。
        assertEquals(2, resolved.chapterIndex)
        assertEquals(0, resolved.pageIndex)
    }

    @Test
    fun `章节数为零返回数据不足不猜默认位置`() {
        // 红点：空拓扑被兜底成首章首页，分支类型断言会红。
        val emptyProfile = ReadingProfile(chapterCount = 0, pagesPerChapter = emptyList())
        val result = ProgressNormalizeContract.resolveChapterPage(0, 0, 0, emptyProfile)
        assertTrue(result is InsufficientData)
    }

    @Test
    fun `页码超过本章页数夹到本章末页`() {
        // 红点：页越界被折到下一章，或静默置 0，boundary / target 断言会红。
        val result = ProgressNormalizeContract.resolveChapterPage(0, 99, 0, profile)
        assertTrue(result is ProgressResolveResult.Clamped)
        val clamped = result as ProgressResolveResult.Clamped
        assertEquals(ClampBoundary.PageAbove, clamped.boundary)
        assertEquals(0, clamped.target.chapterIndex)
        assertEquals(3, clamped.target.pageIndex)
    }

    @Test
    fun `百分比满值一落到末章末页`() {
        // 红点：上界百分比穿出末尾或夹到倒数第二页，章 / 页断言会红。
        val result = ProgressNormalizeContract.resolvePercent(1f, profile)
        val resolved = resolvedOf(result)
        assertEquals(2, resolved.chapterIndex)
        assertEquals(4, resolved.pageIndex)
        assertEquals(1f, resolved.percent, 0.0001f)
    }

    @Test
    fun `百分比零值落在首章首页`() {
        // 红点：下界百分比被当成越界拒入，或偏到第 1 页，章 / 页断言会红。
        val result = ProgressNormalizeContract.resolvePercent(0f, profile)
        val resolved = resolvedOf(result)
        assertEquals(0, resolved.chapterIndex)
        assertEquals(0, resolved.pageIndex)
        assertEquals(0f, resolved.percent, 0.0001f)
    }

    @Test
    fun `NaN 百分比返回无法解析不传播给定位层`() {
        // 红点：NaN 被 coerceIn 静默当 0 入账，分支类型断言会红。
        val result = ProgressNormalizeContract.resolvePercent(Float.NaN, profile)
        assertTrue(result is Unresolvable)
    }

    @Test
    fun `旧拓扑章节数为零返回无法解析`() {
        // 红点：旧拓扑缺失被按占比 0/0 除零或兜底开篇，分支类型断言会红。
        val result = ProgressNormalizeContract.relocateStale(
            oldChapterIndex = 0,
            oldPageIndex = 0,
            oldChapterCount = 0,
            oldPercent = null,
            profile = profile,
        )
        assertTrue(result is Unresolvable)
    }
}
