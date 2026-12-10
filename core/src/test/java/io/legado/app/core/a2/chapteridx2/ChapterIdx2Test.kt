package io.legado.app.core.a2.chapteridx2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * chapteridx2 三件（ChapterIndex2 / Model / ChapterIdxStats2）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：缺失标题补位「第 N 章」标 ASSUMED；偏移越界钳回端点标
 * CLAMPED；顺序反转条目留痕标 INVALID；二分取偏移 <= query 的最后一条；同名消歧带
 * 序号与总数；统计快照三态分桶对账。
 */
class ChapterIdx2Test {

    private fun threeChapterTable(): ChapterTable2 =
        ChapterIndex2.build(
            listOf(
                RawChapter2("第一章 开端", 0),
                RawChapter2("第二章 启程", 12),
                RawChapter2("第三章 归途", 30),
            ),
            textLength = 60,
        )

    /** 正例：三条正常章节入表，标题与偏移原样保留，标记 PLAIN。 */
    @Test
    fun buildPlainEntries() {
        val table = threeChapterTable()
        assertEquals(3, table.entries.size)
        assertEquals("第一章 开端", table.entries[0].title)
        assertEquals(0, table.entries[0].offset)
        assertEquals(12, table.entries[1].offset)
        assertEquals(30, table.entries[2].offset)
        assertTrue(table.entries.all { it.mark == Mark2.PLAIN })
    }

    /** 正例：偏移 0 落首章。 */
    @Test
    fun locateFirstChapter() {
        val hit = ChapterIndex2.locate(threeChapterTable(), 0)
        requireNotNull(hit)
        assertEquals(0, hit.entry.index)
        assertEquals(Mark2.PLAIN, hit.mark)
    }

    /** 正例：偏移 15 落在第二章区间 [12,30)。 */
    @Test
    fun locateMiddleChapter() {
        val hit = ChapterIndex2.locate(threeChapterTable(), 15)
        requireNotNull(hit)
        assertEquals(1, hit.entry.index)
        assertEquals("第二章 启程", hit.entry.title)
    }

    /** 边界：偏移等于第二章章首，归第二章（半开区间端点含首）。 */
    @Test
    fun locateAtChapterBoundary() {
        val hit = ChapterIndex2.locate(threeChapterTable(), 12)
        requireNotNull(hit)
        assertEquals(1, hit.entry.index)
    }

    /** 正例：两条同名「楔子」，按序号取到第二条。 */
    @Test
    fun resolveOrdinalDuplicate() {
        val table = ChapterIndex2.build(
            listOf(
                RawChapter2("楔子", 0),
                RawChapter2("楔子", 10),
                RawChapter2("尾声", 20),
            ),
            textLength = 40,
        )
        val second = ChapterIndex2.resolveOrdinal(table, "楔子", 1)
        requireNotNull(second)
        assertEquals(1, second.index)
        assertEquals(10, second.offset)
    }

    /** 正例：重复标题分组仅收录同名组，组大小为 2。 */
    @Test
    fun duplicateGroupsDetected() {
        val table = ChapterIndex2.build(
            listOf(
                RawChapter2("楔子", 0),
                RawChapter2("楔子", 10),
                RawChapter2("尾声", 20),
            ),
            textLength = 40,
        )
        val groups = ChapterIndex2.duplicateGroups(table)
        assertEquals(1, groups.size)
        assertEquals(2, groups.getValue("楔子").size)
    }

    /** 正例：独标题命中回执总数恒为 1、序号恒为 0。 */
    @Test
    fun uniqueTitleTotalOne() {
        val hit = ChapterIndex2.locate(threeChapterTable(), 30)
        requireNotNull(hit)
        assertEquals(1, hit.total)
        assertEquals(0, hit.ordinal)
    }

    /** 边界：null 与空白标题补位「第 N 章」，标 ASSUMED。 */
    @Test
    fun missingTitleFilledAssumed() {
        val table = ChapterIndex2.build(
            listOf(RawChapter2(null, 0), RawChapter2("  ", 8)),
            textLength = 20,
        )
        assertEquals("第1章", table.entries[0].title)
        assertEquals("第2章", table.entries[1].title)
        assertTrue(table.entries.all { it.mark == Mark2.ASSUMED })
    }

    /** 边界：负偏移钳回 0，标 CLAMPED。 */
    @Test
    fun offsetNegativeClamped() {
        val table = ChapterIndex2.build(listOf(RawChapter2("甲", -5)), textLength = 20)
        assertEquals(0, table.entries[0].offset)
        assertEquals(Mark2.CLAMPED, table.entries[0].mark)
    }

    /** 边界：偏移超出全文长度钳回 textLength，标 CLAMPED。 */
    @Test
    fun offsetBeyondTextLengthClamped() {
        val table = ChapterIndex2.build(listOf(RawChapter2("甲", 100)), textLength = 60)
        assertEquals(60, table.entries[0].offset)
        assertEquals(Mark2.CLAMPED, table.entries[0].mark)
    }

    /** 非法收口：query 早于首章偏移，返 null。 */
    @Test
    fun locateBeforeFirstReturnsNull() {
        assertNull(ChapterIndex2.locate(threeChapterTable(), 5))
    }

    /** 非法收口：空目录表定位返 null。 */
    @Test
    fun locateEmptyTableReturnsNull() {
        val empty = ChapterIndex2.build(emptyList(), textLength = 0)
        assertNull(ChapterIndex2.locate(empty, 0))
    }

    /** 边界：偏移相等的两条，定位取右侧（后入表）那条。 */
    @Test
    fun adjacentEqualOffsetsPickRightmost() {
        val table = ChapterIndex2.build(
            listOf(RawChapter2("甲", 0), RawChapter2("乙", 0)),
            textLength = 10,
        )
        val hit = ChapterIndex2.locate(table, 0)
        requireNotNull(hit)
        assertEquals(1, hit.entry.index)
        assertEquals("乙", hit.entry.title)
    }

    /** 非法收口：偏移早于上一条，条目保留留痕并标 INVALID。 */
    @Test
    fun offsetOrderViolationInvalid() {
        val table = ChapterIndex2.build(
            listOf(RawChapter2("甲", 10), RawChapter2("乙", 3)),
            textLength = 20,
        )
        assertEquals(Mark2.PLAIN, table.entries[0].mark)
        assertEquals(Mark2.INVALID, table.entries[1].mark)
    }

    /** 非法收口：同名序号越界返 null；统计快照三态分桶对账。 */
    @Test
    fun resolveOrdinalOutOfRangeAndSnapshot() {
        val table = ChapterIndex2.build(
            listOf(
                RawChapter2(null, 0),
                RawChapter2("乙", 5),
                RawChapter2("丙", 2),
            ),
            textLength = 20,
        )
        assertNull(ChapterIndex2.resolveOrdinal(table, "不存在", 0))
        assertNull(ChapterIndex2.resolveOrdinal(table, "乙", 4))

        val recorder = ChapterIdxStats2Recorder()
        recorder.recordBuild(table)
        recorder.recordLocate(ChapterIndex2.locate(table, 5))
        recorder.recordResolve(null)
        val snap = recorder.snapshot()
        assertEquals(1, snap.buildCount)
        assertEquals(1, snap.locateCount)
        assertEquals(1, snap.resolveCount)
        assertEquals(1, snap.assumedCount)
        assertEquals(1, snap.invalidCount)
        assertEquals(0, snap.clampedCount)
        assertEquals(ChapterIdxStats2.Empty.duplicateGroupCount, 0)
    }
}
