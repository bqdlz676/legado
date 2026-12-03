package io.legado.app.core.compute

import io.legado.app.core.compute.ReadingProgressMemo.LayoutFingerprint
import io.legado.app.core.compute.ReadingProgressMemo.MergeOutcome.Merged
import io.legado.app.core.compute.ReadingProgressMemo.PageOrientation
import io.legado.app.core.compute.ReadingProgressMemo.ProgressRecord
import io.legado.app.core.compute.ReadingProgressMemo.RecallOutcome.Rebased
import io.legado.app.core.compute.ReadingProgressMemo.RecallOutcome.Recalled
import io.legado.app.core.compute.ReadingProgressMemo.RecallOutcome
import io.legado.app.core.compute.ReadingProgressMemo.RecentOutcome.Recent
import io.legado.app.core.compute.ReadingProgressMemo.RecallOutcome.InsufficientData
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ReadingProgressMemo] 阅读进度与翻折记忆纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：原版式精确回忆、字号 / 横竖 / 行距 / 分页档变化重定位、
 * 多端合并取最新且旧端保留、章锚失配降级百分比、越界夹取、章锚空 / 指纹非法 / NaN /
 * 时间戳重复 / 超上限拒绝、最近三条去重、同输入确定性、重定位后百分比单调。每条用例
 * 标注「改坏哪条生产规则会让它红」。
 */
class ReadingProgressMemoTest {

    /** 夹具快捷构造版式指纹；未给档位即竖排标准档。 */
    private fun layout(
        fontSize: Float = 18f,
        orientation: PageOrientation = PageOrientation.Vertical,
        lineSpacing: Float = 1.2f,
        paginationTier: Int = 0,
    ): LayoutFingerprint = LayoutFingerprint(
        fontSize = fontSize,
        orientation = orientation,
        lineSpacing = lineSpacing,
        paginationTier = paginationTier,
    )

    /** 夹具快捷构造进度记录；时间戳与端标识由调用方给出。 */
    private fun record(
        bookId: String = "b1",
        anchor: String = "a-0",
        percent: Float = 0.5f,
        layout: LayoutFingerprint = layout(),
        timestamp: Long = 1L,
        origin: String? = "phone",
    ): ProgressRecord = ProgressRecord(
        bookId = bookId,
        chapterAnchor = anchor,
        chapterPercent = percent,
        layout = layout,
        timestamp = timestamp,
        origin = origin,
    )

    /** 夹具快捷构造当前目录可用锚集合。 */
    private fun anchors(vararg ids: String): Set<String> = ids.toSet()

    @Test
    fun `原版式指纹全等时精确回忆进度`() {
        // 红点：版式比对被改成只比字号，或回忆走错降级 / 重定位分支，类型与版式断言会红。
        val current = layout()
        val history = listOf(record(percent = 0.5f, layout = current, timestamp = 10L))
        val result = ReadingProgressMemo.recall(history, "b1", current, anchors("a-0"))
        assertTrue(result is Recalled)
        val recalled = result as Recalled
        assertEquals(0.5f, recalled.progress.chapterPercent, 0f)
        assertEquals(current, recalled.layout)
        assertEquals("a-0", recalled.progress.chapterAnchor)
    }

    @Test
    fun `字号变化后按同章锚重定位`() {
        // 红点：字号差异被漏判成同版式（应进 Recalled），或重定位丢旧 / 新版式，字段断言会红。
        val old = layout(fontSize = 18f)
        val current = layout(fontSize = 20f)
        val history = listOf(record(layout = old, timestamp = 10L))
        val result = ReadingProgressMemo.recall(history, "b1", current, anchors("a-0"))
        assertTrue(result is Rebased)
        val rebased = result as Rebased
        assertEquals(18f, rebased.oldLayout.fontSize, 0f)
        assertEquals(20f, rebased.newLayout.fontSize, 0f)
        assertTrue(rebased.reason.contains("字号"))
        assertEquals(0.5f, rebased.progress.chapterPercent, 0f)
    }

    @Test
    fun `横竖切换后按同章锚重定位`() {
        // 红点：朝向档未纳入指纹比对，横切被当成原版式回忆，类型断言会红。
        val old = layout(orientation = PageOrientation.Vertical)
        val current = layout(orientation = PageOrientation.Horizontal)
        val history = listOf(record(layout = old, timestamp = 10L))
        val result = ReadingProgressMemo.recall(history, "b1", current, anchors("a-0"))
        assertTrue(result is Rebased)
        val rebased = result as Rebased
        assertEquals(PageOrientation.Vertical, rebased.oldLayout.orientation)
        assertEquals(PageOrientation.Horizontal, rebased.newLayout.orientation)
        assertTrue(rebased.reason.contains("朝向"))
    }

    @Test
    fun `行距与分页档变化后重定位`() {
        // 红点：行距 / 分页档任一档漏比，差异原因缺项，reason 断言会红。
        val old = layout(lineSpacing = 1.2f, paginationTier = 0)
        val current = layout(lineSpacing = 1.6f, paginationTier = 2)
        val history = listOf(record(layout = old, timestamp = 10L))
        val result = ReadingProgressMemo.recall(history, "b1", current, anchors("a-0"))
        assertTrue(result is Rebased)
        val rebased = result as Rebased
        assertTrue(rebased.reason.contains("行距"))
        assertTrue(rebased.reason.contains("分页档"))
    }

    @Test
    fun `多端合并取时间戳最新为生效进度`() {
        // 红点：合并取了最早一条，或新旧排序反了，生效记录锚点 / 时间戳断言会红。
        val existing = listOf(record(anchor = "a-0", percent = 0.3f, timestamp = 5L, origin = "phone"))
        val incoming = listOf(record(anchor = "a-1", percent = 0.6f, timestamp = 9L, origin = "pad"))
        val result = ReadingProgressMemo.merge(existing, incoming)
        assertTrue(result is Merged)
        val merged = result as Merged
        val active = merged.active.getValue("b1")
        assertEquals(9L, active.timestamp)
        assertEquals("a-1", active.chapterAnchor)
        assertEquals("pad", active.origin)
    }

    @Test
    fun `多端合并保留旧端位置不丢弃`() {
        // 红点：旧端记录被新端覆盖清掉，retained 长度 / 端标识断言会红。
        val existing = listOf(record(anchor = "a-0", percent = 0.3f, timestamp = 5L, origin = "phone"))
        val incoming = listOf(record(anchor = "a-1", percent = 0.6f, timestamp = 9L, origin = "pad"))
        val result = ReadingProgressMemo.merge(existing, incoming)
        assertTrue(result is Merged)
        val merged = result as Merged
        assertEquals(1, merged.retained.size)
        val old = merged.retained.single()
        assertEquals("phone", old.origin)
        assertEquals(5L, old.timestamp)
        assertEquals("a-0", old.chapterAnchor)
    }

    @Test
    fun `章锚失配时降级到百分比并标记近似`() {
        // 红点：失配锚被强行当命中（应进 Recalled / Rebased），或降级丢百分比，类型与原因断言会红。
        val history = listOf(record(anchor = "a-9", percent = 0.42f, timestamp = 10L))
        val result = ReadingProgressMemo.recall(history, "b1", layout(), anchors("a-0", "a-1"))
        assertTrue(result is RecallOutcome.Degraded)
        val degraded = result as RecallOutcome.Degraded
        assertEquals(0.42f, degraded.progress.chapterPercent, 0f)
        assertTrue(degraded.reason.contains("失配"))
        assertTrue(degraded.reason.contains("百分比"))
    }

    @Test
    fun `百分比上越界夹取到章末`() {
        // 红点：越界值未夹取（保留 1.7），或上界改成别的值，百分比断言会红。
        val history = listOf(record(percent = 1.7f, timestamp = 10L))
        val result = ReadingProgressMemo.recall(history, "b1", layout(), anchors("a-0"))
        assertTrue(result is Recalled)
        assertEquals(1f, (result as Recalled).progress.chapterPercent, 0f)
    }

    @Test
    fun `百分比下越界夹取到章首`() {
        // 红点：负值未夹取（保留 -0.4），下界断言会红。
        val history = listOf(record(percent = -0.4f, timestamp = 10L))
        val result = ReadingProgressMemo.recall(history, "b1", layout(), anchors("a-0"))
        assertTrue(result is Recalled)
        assertEquals(0f, (result as Recalled).progress.chapterPercent, 0f)
    }

    @Test
    fun `章锚为空拒绝回忆不兜底`() {
        // 红点：空锚被静默当首章命中，类型断言会红。
        val history = listOf(record(anchor = "   ", timestamp = 10L))
        val result = ReadingProgressMemo.recall(history, "b1", layout(), anchors("a-0"))
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("章锚"))
    }

    @Test
    fun `当前版式指纹非法时拒绝回忆`() {
        // 红点：非法字号被当成可用指纹进回忆，类型断言会红。
        val history = listOf(record(timestamp = 10L))
        val badLayout = layout(fontSize = 0f)
        val result = ReadingProgressMemo.recall(history, "b1", badLayout, anchors("a-0"))
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("版式指纹"))
    }

    @Test
    fun `同书最近三条去重留痕`() {
        // 红点：全等重复件未去重（条数 >3），或取了最早三条，条数 / 重复计数断言会红。
        val duplicate = record(anchor = "a-0", percent = 0.2f, timestamp = 1L)
        val history = listOf(
            record(anchor = "a-0", percent = 0.2f, timestamp = 1L),
            duplicate,
            record(anchor = "a-1", percent = 0.4f, timestamp = 2L),
            record(anchor = "a-1", percent = 0.6f, timestamp = 3L),
            record(anchor = "a-2", percent = 0.8f, timestamp = 4L),
        )
        val result = ReadingProgressMemo.recent(history, "b1")
        assertTrue(result is Recent)
        val recent = result as Recent
        assertEquals(3, recent.records.size)
        assertEquals(1, recent.duplicates)
        assertEquals(4L, recent.records.first().timestamp)
    }

    @Test
    fun `时间戳重复时合并拒绝不并入`() {
        // 红点：同时间戳被当成可排序新旧，冲突记录被吞进 Merged，类型断言会红。
        val existing = listOf(record(timestamp = 7L, origin = "phone"))
        val incoming = listOf(record(anchor = "a-1", timestamp = 7L, origin = "pad"))
        val result = ReadingProgressMemo.merge(existing, incoming)
        assertTrue(result is ReadingProgressMemo.MergeOutcome.InsufficientData)
        assertTrue((result as ReadingProgressMemo.MergeOutcome.InsufficientData).reason.contains("时间戳"))
    }

    @Test
    fun `同输入两次回忆结果一致确定性`() {
        // 红点：内核引入了顺序相关 / 随机状态，两次调用不等，相等断言会红。
        val current = layout()
        val history = listOf(record(percent = 0.5f, layout = current, timestamp = 10L))
        val first = ReadingProgressMemo.recall(history, "b1", current, anchors("a-0"))
        val second = ReadingProgressMemo.recall(history, "b1", current, anchors("a-0"))
        assertEquals(first, second)
    }

    @Test
    fun `重定位后百分比沿阅读方向单调不减`() {
        // 红点：重定位把百分比往回拉（旧 0.2 → 新 0.6 区间内落点倒退），单调断言会红。
        val earlier = record(anchor = "a-0", percent = 0.2f, timestamp = 1L)
        val later = record(anchor = "a-1", percent = 0.6f, timestamp = 2L)
        val current = layout(fontSize = 20f)
        val result = ReadingProgressMemo.recall(listOf(earlier, later), "b1", current, anchors("a-0", "a-1"))
        assertTrue(result is Rebased)
        val rebased = result as Rebased
        assertTrue(rebased.progress.chapterPercent >= earlier.chapterPercent)
        assertEquals(0.6f, rebased.progress.chapterPercent, 0f)
    }

    @Test
    fun `同书记录超合并上限整批拒绝`() {
        // 红点：超限被静默截断并入，类型断言会红。
        val over = (0..ReadingProgressMemo.MAX_RECORDS_PER_BOOK).map { index ->
            record(anchor = "a-$index", timestamp = index.toLong())
        }
        val result = ReadingProgressMemo.merge(emptyList(), over)
        assertTrue(result is ReadingProgressMemo.MergeOutcome.InsufficientData)
        assertTrue((result as ReadingProgressMemo.MergeOutcome.InsufficientData).reason.contains("上限"))
    }

    @Test
    fun `空历史回忆拒绝不猜章首`() {
        // 红点：空历史被兜底成章首位置，类型断言会红。
        val result = ReadingProgressMemo.recall(emptyList(), "b1", layout(), anchors("a-0"))
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("为空"))
    }

    @Test
    fun `百分比为 NaN 拒绝入库`() {
        // 红点：NaN 被夹取或静默置 0，类型断言会红。
        val history = listOf(record(percent = Float.NaN, timestamp = 10L))
        val result = ReadingProgressMemo.recall(history, "b1", layout(), anchors("a-0"))
        assertTrue(result is InsufficientData)
        assertTrue((result as InsufficientData).reason.contains("NaN"))
    }

    @Test
    fun `无效记录版式指纹缺失时合并拒绝`() {
        // 红点：行距负数被当成合法指纹并入，类型断言会红。
        val bad = record(layout = layout(lineSpacing = -0.5f), timestamp = 1L)
        val result = ReadingProgressMemo.merge(emptyList(), listOf(bad))
        assertTrue(result is ReadingProgressMemo.MergeOutcome.InsufficientData)
        assertFalse((result as ReadingProgressMemo.MergeOutcome.InsufficientData).reason.isEmpty())
    }
}
