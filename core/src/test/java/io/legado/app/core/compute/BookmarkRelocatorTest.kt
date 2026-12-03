package io.legado.app.core.compute

import io.legado.app.core.compute.BookmarkRelocator.BookmarkRecord
import io.legado.app.core.compute.BookmarkRelocator.ChapterTarget
import io.legado.app.core.compute.BookmarkRelocator.RelocationOutcome.InsufficientData
import io.legado.app.core.compute.BookmarkRelocator.RelocationOutcome.NoBookmarks
import io.legado.app.core.compute.BookmarkRelocator.RelocationOutcome.PartiallyRelocated
import io.legado.app.core.compute.BookmarkRelocator.RelocationOutcome.Relocated
import io.legado.app.core.compute.BookmarkRelocator.RelocateMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BookmarkRelocator] 多书签批量重定位单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：锚文本优先 → 旧百分比次之 → 章节标题第三级回退；锚命中
 * 为精确落点，百分比 / 标题回退一律带近似标记；失效书签原值不丢；空书签、章节数 0、
 * 越界、重复去重、批量截断各有封闭分支。每条用例标注「改坏哪条生产规则会让它红」。
 */
class BookmarkRelocatorTest {

    /** 夹具快捷构造：两章等长正文，供百分比折算与标题匹配共用。 */
    private fun chapters(): List<ChapterTarget> = listOf(
        ChapterTarget(title = "第一章 山行", body = "山行见远路溪水绕村流松风入耳来暮色满山头"),
        ChapterTarget(title = "第二章 客舟", body = "客舟泊晚渡渔火照寒流孤篷听雨宿明日过沧州"),
    )

    /** 夹具快捷构造书签；未给线索即空，便于逐级回退用例拼装。 */
    private fun bookmark(
        chapterIndex: Int = 0,
        pageIndex: Int = 0,
        offset: Int = 0,
        anchor: String? = null,
        title: String? = null,
        percent: Float? = null,
    ): BookmarkRecord = BookmarkRecord(
        chapterIndex = chapterIndex,
        pageIndex = pageIndex,
        offset = offset,
        anchorText = anchor,
        titleHint = title,
        percent = percent,
    )

    @Test
    fun `锚文本在原章命中为精确落点`() {
        // 红点：锚命中被标近似、落到别章、或偏移取错子串下标，mode / approximate / offset 断言会红。
        val outcome = BookmarkRelocator.relocate(
            bookmarks = listOf(bookmark(anchor = "松风入耳来")),
            chapters = chapters(),
        )
        val relocated = outcome as Relocated
        val entry = relocated.results.single()
        assertEquals(RelocateMode.AnchorMatch, entry.mode)
        assertFalse(entry.approximate)
        assertEquals(0, entry.chapterIndex)
        assertEquals(chapters()[0].body.indexOf("松风入耳来"), entry.offset)
    }

    @Test
    fun `锚文本缺失时退回旧百分比折算`() {
        // 红点：锚为空仍走锚级、或百分比落点判到错误章节，mode 与 chapterIndex 断言会红。
        val outcome = BookmarkRelocator.relocate(
            bookmarks = listOf(bookmark(anchor = null, percent = 0.75f)),
            chapters = chapters(),
        )
        val entry = (outcome as Relocated).results.single()
        assertEquals(RelocateMode.PercentFallback, entry.mode)
        assertEquals(1, entry.chapterIndex)
    }

    @Test
    fun `锚文本与百分比都缺失时按章节标题回退`() {
        // 红点：标题回退被漏判、或落到错误同名章，mode 与 chapterIndex 断言会红。
        val outcome = BookmarkRelocator.relocate(
            bookmarks = listOf(bookmark(anchor = null, percent = null, title = "第二章 客舟")),
            chapters = chapters(),
        )
        val entry = (outcome as Relocated).results.single()
        assertEquals(RelocateMode.TitleFallback, entry.mode)
        assertEquals(1, entry.chapterIndex)
        assertEquals(0, entry.offset)
    }

    @Test
    fun `近似落点带近似标记而锚命中不带`() {
        // 红点：近似标记口径反转（锚命中被标近似，或回退落点被标精确），approximate 断言会红。
        val outcome = BookmarkRelocator.relocate(
            bookmarks = listOf(
                bookmark(anchor = "松风入耳来"),
                bookmark(anchor = null, percent = 0.75f),
                bookmark(anchor = null, percent = null, title = "第二章 客舟"),
            ),
            chapters = chapters(),
        )
        val entries = (outcome as Relocated).results
        assertFalse(entries[0].approximate)
        assertTrue(entries[1].approximate)
        assertTrue(entries[2].approximate)
    }

    @Test
    fun `失效书签保留原值并给失效原因`() {
        // 红点：失效条目丢了原值、落点被猜成默认位置、或原因没写清缺哪级线索，raw / chapterIndex / note 断言会红。
        val raw = bookmark(chapterIndex = 2, pageIndex = 3, offset = 9, anchor = null, title = null, percent = null)
        val outcome = BookmarkRelocator.relocate(listOf(raw), chapters())
        val partial = outcome as PartiallyRelocated
        val entry = partial.results.single()
        assertEquals(RelocateMode.Unlocated, entry.mode)
        assertEquals(raw, entry.raw)
        assertNull(entry.chapterIndex)
        assertNull(entry.offset)
        assertTrue(entry.note.contains("三级回退均未命中"))
    }

    @Test
    fun `空书签列表返回 NoBookmarks 态`() {
        // 红点：空输入被当成失效批或猜默认落点，类型断言会红。
        val outcome = BookmarkRelocator.relocate(emptyList(), chapters())
        assertTrue(outcome is NoBookmarks)
    }

    @Test
    fun `锚文本为空白串时跳过锚文本级并在原因里注明`() {
        // 红点：空白串被当成有效锚去子串匹配，或失效原因不交代锚为空，note 断言会红。
        val outcome = BookmarkRelocator.relocate(
            bookmarks = listOf(bookmark(anchor = "   ", percent = null, title = null)),
            chapters = chapters(),
        )
        val entry = (outcome as PartiallyRelocated).results.single()
        assertEquals(RelocateMode.Unlocated, entry.mode)
        assertTrue(entry.note.contains("锚文本为空"))
    }

    @Test
    fun `新拓扑章节数为零返回 InsufficientData 态`() {
        // 红点：空目录被放行去逐条定位，类型断言会红。
        val outcome = BookmarkRelocator.relocate(listOf(bookmark(anchor = "x")), emptyList())
        val insufficient = outcome as InsufficientData
        assertTrue(insufficient.reason.contains("章节数为 0"))
    }

    @Test
    fun `新拓扑全空正文返回 InsufficientData 态`() {
        // 红点：全空正文被当成可折算拓扑，类型断言会红。
        val emptyChapters = listOf(ChapterTarget(title = "空章", body = ""))
        val outcome = BookmarkRelocator.relocate(listOf(bookmark(percent = 0.5f)), emptyChapters)
        assertTrue(outcome is InsufficientData)
    }

    @Test
    fun `旧章节序号为负的越界书签记为失效脏数据`() {
        // 红点：负序号被静默夹到首章、或原因不交代越界，mode 与 note 断言会红。
        val outcome = BookmarkRelocator.relocate(
            bookmarks = listOf(bookmark(chapterIndex = -1, anchor = null, title = null, percent = null)),
            chapters = chapters(),
        )
        val entry = (outcome as PartiallyRelocated).results.single()
        assertEquals(RelocateMode.Unlocated, entry.mode)
        assertTrue(entry.note.contains("越界"))
    }

    @Test
    fun `完全相同的重复书签去重并报去重数`() {
        // 红点：重复件被重复定位占名额，或去重数算错，results.size 与 duplicates 断言会红。
        val raw = bookmark(anchor = "松风入耳来", offset = 4)
        val outcome = BookmarkRelocator.relocate(listOf(raw, raw), chapters())
        val relocated = outcome as Relocated
        assertEquals(1, relocated.results.size)
        assertEquals(1, relocated.duplicates)
        assertEquals(0, relocated.truncated)
    }

    @Test
    fun `超出批量上限截断并报截断数`() {
        // 红点：超限件被静默吞掉不报数、或截断后条数算错，truncated 与 counts.total 断言会红。
        val overLimit = BookmarkRelocator.MAX_BOOKMARKS_PER_BATCH + 3
        val records = (0 until overLimit).map { i ->
            bookmark(offset = i, anchor = "松风入耳来")
        }
        val outcome = BookmarkRelocator.relocate(records, chapters())
        val relocated = outcome as Relocated
        assertEquals(3, relocated.truncated)
        assertEquals(BookmarkRelocator.MAX_BOOKMARKS_PER_BATCH, relocated.results.size)
        assertEquals(BookmarkRelocator.MAX_BOOKMARKS_PER_BATCH, relocated.counts.total)
    }

    @Test
    fun `混合批次三类计数正确`() {
        // 红点：成功 / 近似 / 失效任一计数串档，counts 断言会红。
        val records = listOf(
            bookmark(anchor = "松风入耳来"),
            bookmark(anchor = null, percent = 0.75f),
            bookmark(anchor = null, percent = null, title = "第二章 客舟"),
            bookmark(anchor = null, title = null, percent = null),
        )
        val outcome = BookmarkRelocator.relocate(records, chapters())
        val partial = outcome as PartiallyRelocated
        assertEquals(1, partial.counts.success)
        assertEquals(2, partial.counts.approximate)
        assertEquals(1, partial.counts.failed)
        assertTrue(partial.reason.contains("1 条书签三级回退均未命中"))
    }

    @Test
    fun `同批两次重定位结果完全一致（确定性）`() {
        // 红点：遍历 / 匹配顺序不稳定导致两次结果漂移，equals 断言会红。
        val records = listOf(
            bookmark(anchor = "松风入耳来"),
            bookmark(anchor = null, percent = 0.75f),
            bookmark(anchor = null, percent = null, title = "第二章 客舟"),
        )
        val first = BookmarkRelocator.relocate(records, chapters()) as Relocated
        val second = BookmarkRelocator.relocate(records, chapters()) as Relocated
        assertEquals(first.results, second.results)
        assertEquals(first.counts, second.counts)
    }

    @Test
    fun `锚文本跨章迁移命中并备注章节迁移`() {
        // 红点：旧章内找不到锚时不扫其余章、或迁移备注丢失，chapterIndex 与 note 断言会红。
        val outcome = BookmarkRelocator.relocate(
            bookmarks = listOf(bookmark(chapterIndex = 0, anchor = "孤篷听雨宿")),
            chapters = chapters(),
        )
        val entry = (outcome as Relocated).results.single()
        assertEquals(RelocateMode.AnchorMatch, entry.mode)
        assertEquals(1, entry.chapterIndex)
        assertTrue(entry.note.contains("迁入新第 1 章"))
    }

    @Test
    fun `百分比为 NaN 与越界值不可用并退回标题级`() {
        // 红点：NaN / 越界百分比被拿去折算，或标题级回退被跳过，mode 断言会红。
        val nanOutcome = BookmarkRelocator.relocate(
            bookmarks = listOf(bookmark(percent = Float.NaN, title = "第二章 客舟")),
            chapters = chapters(),
        )
        assertEquals(RelocateMode.TitleFallback, (nanOutcome as Relocated).results.single().mode)

        val overOutcome = BookmarkRelocator.relocate(
            bookmarks = listOf(bookmark(percent = 1.5f, title = "第二章 客舟")),
            chapters = chapters(),
        )
        assertEquals(RelocateMode.TitleFallback, (overOutcome as Relocated).results.single().mode)
    }
}
