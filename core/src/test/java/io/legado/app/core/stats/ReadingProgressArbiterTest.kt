package io.legado.app.core.stats

import io.legado.app.core.stats.ReadingProgressArbiter.ArbiterOutcome
import io.legado.app.core.stats.ReadingProgressArbiter.ChapterCount
import io.legado.app.core.stats.ReadingProgressArbiter.ProgressCaliber
import io.legado.app.core.stats.ReadingProgressArbiter.ReaderPosition
import io.legado.app.core.stats.ReadingProgressArbiter.Volume
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 进度口径与字数统计纯函数单测：锁定三口径百分比、章内 / 卷内进度、已读 / 总 / 剩余单位数、
 * 口径换算、剔除集合、收尾 100% / 开头 0% 边界、数据不足与不可受理各态、舍入方向。纯 JVM，单测只写不跑。
 */
class ReadingProgressArbiterTest {

    private companion object {
        const val DELTA = 1e-9
    }

    /** 标准三章夹具：含标点 100/200/100，剔除后 80/160/80，页数 4/6/2；合计 W=400，S=320，P=12。 */
    private fun standardCounts(): List<ChapterCount?> = listOf(
        ChapterCount(100, 80, 4),
        ChapterCount(200, 160, 6),
        ChapterCount(100, 80, 2),
    )

    private fun pos(ci: Int, off: Long, vi: Int? = null, end: Boolean = false) =
        ReaderPosition(vi, ci, off, end)

    private fun ready(outcome: ArbiterOutcome): ArbiterOutcome.Ready = outcome as ArbiterOutcome.Ready

    private fun arbiter(
        counts: List<ChapterCount?>,
        ci: Int,
        off: Long,
        caliber: ProgressCaliber,
        structure: List<Volume>? = null,
        vi: Int? = null,
        end: Boolean = false,
    ) = ReadingProgressArbiter.arbitrate(counts, pos(ci, off, vi, end), caliber, structure)

    @Test
    fun `空书落不可受理`() {
        val outcome = ReadingProgressArbiter.arbitrate(
            emptyList<ChapterCount?>(), pos(0, 0), ProgressCaliber.WITH_PUNCT,
        )
        assertEquals(true, outcome is ArbiterOutcome.Unacceptable)
    }

    @Test
    fun `首章开头全书与章内均为 0 且非收尾`() {
        val r = ready(arbiter(standardCounts(), 0, 0, ProgressCaliber.WITH_PUNCT))
        assertEquals(0.0, r.bookPercent, DELTA)
        assertEquals(0.0, r.chapterPercent, DELTA)
        assertEquals(false, r.terminal)
        assertEquals(0L, r.readUnits)
        assertEquals(400L, r.totalUnits)
        assertEquals(400L, r.remainingUnits)
    }

    @Test
    fun `末章末尾收尾给 100 已读等于总量剩余为 0`() {
        val r = ready(arbiter(standardCounts(), 2, 100, ProgressCaliber.WITH_PUNCT))
        assertEquals(true, r.terminal)
        assertEquals(100.0, r.bookPercent, DELTA)
        assertEquals(100.0, r.chapterPercent, DELTA)
        assertEquals(400L, r.readUnits)
        assertEquals(0L, r.remainingUnits)
    }

    @Test
    fun `含标点口径中间位置全书五成章内五成`() {
        val r = ready(arbiter(standardCounts(), 1, 100, ProgressCaliber.WITH_PUNCT))
        assertEquals(50.0, r.bookPercent, DELTA)
        assertEquals(50.0, r.chapterPercent, DELTA)
        assertEquals(200L, r.readUnits)
        assertEquals(200L, r.remainingUnits)
    }

    @Test
    fun `不含标点口径按剔除后字数加权`() {
        val r = ready(arbiter(standardCounts(), 1, 80, ProgressCaliber.STRIPPED))
        assertEquals(50.0, r.bookPercent, DELTA)
        assertEquals(50.0, r.chapterPercent, DELTA)
        assertEquals(160L, r.readUnits)
        assertEquals(320L, r.totalUnits)
        assertEquals(160L, r.remainingUnits)
    }

    @Test
    fun `注音括注整体剔除不计入剔除后字数`() {
        val stats = ReadingProgressArbiter.countBody("郑(zhèng)伯", stripAnnotations = true)
        assertEquals(9L, stats.withPunct)
        assertEquals(2L, stats.stripped)
    }

    @Test
    fun `关闭括注剔除时括注内容计入剔除后字数`() {
        val stats = ReadingProgressArbiter.countBody("郑(zhèng)伯", stripAnnotations = false)
        assertEquals(9L, stats.withPunct)
        assertEquals(7L, stats.stripped)
    }

    @Test
    fun `图片占位字面标记整体剔除`() {
        val stats = ReadingProgressArbiter.countBody("[图]春秋", stripAnnotations = true)
        assertEquals(5L, stats.withPunct)
        assertEquals(2L, stats.stripped)
    }

    @Test
    fun `按页口径按页数加权`() {
        val r = ready(arbiter(standardCounts(), 1, 3, ProgressCaliber.BY_PAGE))
        assertEquals(58.33, r.bookPercent, DELTA)
        assertEquals(50.0, r.chapterPercent, DELTA)
        assertEquals(7L, r.readUnits)
        assertEquals(12L, r.totalUnits)
        assertEquals(5L, r.remainingUnits)
    }

    @Test
    fun `卷内百分比按卷内字数加权并回传卷标题`() {
        val structure = listOf(Volume("上卷", listOf(0, 1)), Volume("下卷", listOf(2)))
        val r = ready(arbiter(standardCounts(), 1, 100, ProgressCaliber.WITH_PUNCT, structure))
        assertEquals(50.0, r.bookPercent, DELTA)
        assertEquals(66.67, r.volumePercent, DELTA)
        assertEquals("上卷", r.volumeTitle)
    }

    @Test
    fun `无卷结构时卷内百分比等于全书口径`() {
        val r = ready(arbiter(standardCounts(), 1, 100, ProgressCaliber.WITH_PUNCT, null))
        assertEquals(50.0, r.bookPercent, DELTA)
        assertEquals(50.0, r.volumePercent, DELTA)
        assertEquals(null, r.volumeTitle)
    }

    @Test
    fun `某章字数缺失落数据不足并回传缺失下标`() {
        val counts = listOf<ChapterCount?>(ChapterCount(100, 80, 4), null, ChapterCount(100, 80, 2))
        val outcome = arbiter(counts, 1, 50, ProgressCaliber.WITH_PUNCT)
        assertEquals(true, outcome is ArbiterOutcome.InsufficientData)
        val miss = outcome as ArbiterOutcome.InsufficientData
        assertEquals(listOf(1), miss.missingChapterIndices)
    }

    @Test
    fun `章下标越界落不可受理`() {
        val outcome = arbiter(standardCounts(), 3, 0, ProgressCaliber.WITH_PUNCT)
        assertEquals(true, outcome is ArbiterOutcome.Unacceptable)
    }

    @Test
    fun `章字数为 0 空章视为已读完且不除零`() {
        val counts = listOf<ChapterCount?>(
            ChapterCount(100, 80, 4),
            ChapterCount(0, 0, 0),
            ChapterCount(100, 80, 2),
        )
        val r = ready(arbiter(counts, 1, 0, ProgressCaliber.WITH_PUNCT))
        assertEquals(100.0, r.chapterPercent, DELTA)
        assertEquals(50.0, r.bookPercent, DELTA)
    }

    @Test
    fun `全标点章剔除后字数为 0 含标点仍计原文长度`() {
        val stats = ReadingProgressArbiter.countBody("。！？，", stripAnnotations = true)
        assertEquals(4L, stats.withPunct)
        assertEquals(0L, stats.stripped)
    }

    @Test
    fun `emoji 代理对按 UTF-16 码元计两个字符`() {
        val stats = ReadingProgressArbiter.countBody("a😀b", stripAnnotations = true)
        assertEquals(4L, stats.withPunct)
        assertEquals(4L, stats.stripped)
    }

    @Test
    fun `口径切换换算含标点侧给剔除后与按页等价比`() {
        val r = ready(arbiter(standardCounts(), 1, 100, ProgressCaliber.WITH_PUNCT))
        val stripped = r.otherCaliberPercents[ProgressCaliber.STRIPPED]
        assertNotNull("剔除后口径换算", stripped)
        assertEquals(50.0, stripped!!, DELTA)
        val byPage = r.otherCaliberPercents[ProgressCaliber.BY_PAGE]
        assertNotNull("按页口径换算", byPage)
        assertEquals(58.33, byPage!!, DELTA)
    }

    @Test
    fun `口径切到不含标点侧换算回含标点与按页`() {
        val r = ready(arbiter(standardCounts(), 1, 80, ProgressCaliber.STRIPPED))
        val withPunct = r.otherCaliberPercents[ProgressCaliber.WITH_PUNCT]
        assertNotNull("含标点口径换算", withPunct)
        assertEquals(50.0, withPunct!!, DELTA)
        val byPage = r.otherCaliberPercents[ProgressCaliber.BY_PAGE]
        assertNotNull("按页口径换算", byPage)
        assertEquals(58.33, byPage!!, DELTA)
    }

    @Test
    fun `按页口径下某章页数缺失落数据不足`() {
        val counts = listOf<ChapterCount?>(
            ChapterCount(100, 80, 4),
            ChapterCount(200, 160, null),
            ChapterCount(100, 80, 2),
        )
        val outcome = arbiter(counts, 1, 2, ProgressCaliber.BY_PAGE)
        assertEquals(true, outcome is ArbiterOutcome.InsufficientData)
        assertEquals(listOf(1), (outcome as ArbiterOutcome.InsufficientData).missingChapterIndices)
    }

    @Test
    fun `非末章读到章末全书不给 100 章内给 100`() {
        val r = ready(arbiter(standardCounts(), 1, 200, ProgressCaliber.WITH_PUNCT))
        assertEquals(false, r.terminal)
        assertEquals(75.0, r.bookPercent, DELTA)
        assertEquals(100.0, r.chapterPercent, DELTA)
    }

    @Test
    fun `卷结构空卷落不可受理`() {
        val structure = listOf(Volume("空卷", emptyList()))
        val outcome = arbiter(standardCounts(), 0, 0, ProgressCaliber.WITH_PUNCT, structure)
        assertEquals(true, outcome is ArbiterOutcome.Unacceptable)
    }

    @Test
    fun `超长一万章不崩且末章末尾收尾满格`() {
        val big = List(10_000) { ChapterCount(1, 1, 1) }
        val r = ready(arbiter(big, 9_999, 1, ProgressCaliber.WITH_PUNCT))
        assertEquals(true, r.terminal)
        assertEquals(100.0, r.bookPercent, DELTA)
        assertEquals(10_000L, r.totalUnits)
    }

    @Test
    fun `负偏移落不可受理`() {
        val outcome = arbiter(standardCounts(), 0, -1, ProgressCaliber.WITH_PUNCT)
        assertEquals(true, outcome is ArbiterOutcome.Unacceptable)
    }

    @Test
    fun `负字数落不可受理`() {
        val counts = listOf<ChapterCount?>(ChapterCount(-5, 80, 4))
        val outcome = arbiter(counts, 0, 0, ProgressCaliber.WITH_PUNCT)
        assertEquals(true, outcome is ArbiterOutcome.Unacceptable)
    }

    @Test
    fun `卷结构引用越界章下标落不可受理`() {
        val structure = listOf(Volume("上卷", listOf(0, 99)))
        val outcome = arbiter(standardCounts(), 0, 0, ProgressCaliber.WITH_PUNCT, structure)
        assertEquals(true, outcome is ArbiterOutcome.Unacceptable)
    }

    @Test
    fun `非首章偏移为零全书不为 0`() {
        val r = ready(arbiter(standardCounts(), 1, 0, ProgressCaliber.WITH_PUNCT))
        assertEquals(25.0, r.bookPercent, DELTA)
        assertEquals(0.0, r.chapterPercent, DELTA)
    }

    @Test
    fun `三章等长三分之一舍入为 33 点 33`() {
        val counts = listOf<ChapterCount?>(
            ChapterCount(3, 3, 1), ChapterCount(3, 3, 1), ChapterCount(3, 3, 1),
        )
        val r = ready(arbiter(counts, 1, 0, ProgressCaliber.WITH_PUNCT))
        assertEquals(33.33, r.bookPercent, DELTA)
    }

    @Test
    fun `三章等长三分之二舍入为 66 点 67`() {
        val counts = listOf<ChapterCount?>(
            ChapterCount(3, 3, 1), ChapterCount(3, 3, 1), ChapterCount(3, 3, 1),
        )
        val r = ready(arbiter(counts, 1, 3, ProgressCaliber.WITH_PUNCT))
        assertEquals(66.67, r.bookPercent, DELTA)
    }

    @Test
    fun `显式章末标记在末章触发收尾满格`() {
        val r = ready(arbiter(standardCounts(), 2, 0, ProgressCaliber.WITH_PUNCT, end = true))
        assertEquals(true, r.terminal)
        assertEquals(100.0, r.bookPercent, DELTA)
    }

    @Test
    fun `显式卷下标越界落不可受理`() {
        val structure = listOf(Volume("上卷", listOf(0, 1)), Volume("下卷", listOf(2)))
        val outcome = ReadingProgressArbiter.arbitrate(
            standardCounts(), pos(0, 0, vi = 5), ProgressCaliber.WITH_PUNCT, structure,
        )
        assertEquals(true, outcome is ArbiterOutcome.Unacceptable)
    }
}
