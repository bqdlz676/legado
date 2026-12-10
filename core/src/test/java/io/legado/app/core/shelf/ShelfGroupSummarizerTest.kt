package io.legado.app.core.shelf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架分组计数与摘要聚合器单测（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 对账口径（逐字回源 `core/src/main/java/io/legado/app/core/shelf/ShelfGroupSummarizer.kt`）：
 * - 入口 [ShelfGroupSummarizer.summarize]：空表落 EmptyShelf；逐条校验后按组聚合；
 * - reducer [ShelfGroupSummarizer.reduce]：提交条目迁移 / 复位回空书架；
 * - 未读口径：时间戳缺失或进度 < 100；显式已读或进度 = 100 按已读；进度 = 0 未读；
 * - 空白组键回落未分组桶并计数回报；组内重复 id 拒绝并带 id；输出按组键字典序稳定排序。
 *
 * 每条用例标注「改哪一条生产规则会让它红」；生产件只读，本文件不改动同包既有件。
 */
class ShelfGroupSummarizerTest {

    private fun entry(
        id: String,
        group: String = "A",
        lastReadAt: Long? = 1000L,
        progress: Int? = 50,
        read: Boolean = false,
    ) = ShelfGroupSummaryEntry(
        bookId = id,
        groupKey = group,
        read = read,
        lastReadAt = lastReadAt,
        progressPercent = progress,
    )

    private fun summarized(state: ShelfGroupSummaryState): ShelfGroupSummaryState.Summarized =
        state as ShelfGroupSummaryState.Summarized

    private fun rejected(state: ShelfGroupSummaryState): ShelfGroupSummaryState.Rejected =
        state as ShelfGroupSummaryState.Rejected

    private fun summaryOf(
        state: ShelfGroupSummaryState.Summarized,
        groupKey: String,
    ): ShelfGroupSummary = state.summaries.first { it.groupKey == groupKey }

    @Test
    fun `阈值常量-进度区间与未分组键落定值`() {
        // 红点：常量表被改值（区间放宽 / 读完阈值漂移 / 未分组改名），本用例红。
        assertEquals(0, ShelfGroupSummaryLimits.PROGRESS_PERCENT_MIN)
        assertEquals(100, ShelfGroupSummaryLimits.PROGRESS_PERCENT_MAX)
        assertEquals(100, ShelfGroupSummaryLimits.FINISHED_PROGRESS_PERCENT)
        assertEquals("未分组", ShelfGroupSummaryLimits.UNGROUPED_KEY)
    }

    @Test
    fun `单组单书-书目数未读数与最近时间落摘要`() {
        // 红点：聚合器漏计书目数 / 未读数，或最近时间不取条目时间戳，本用例红。
        val state = summarized(ShelfGroupSummarizer.summarize(listOf(entry("b1", "A", 1000L, 50))))
        assertEquals(1, state.summaries.size)
        val summary = state.summaries.first()
        assertEquals("A", summary.groupKey)
        assertEquals(1, summary.bookCount)
        assertEquals(1, summary.unreadCount)
        assertEquals(1000L, summary.lastReadAt)
        assertEquals(0, summary.absorbedBlankKeyCount)
        assertEquals(0, state.remappedBlankKeyCount)
    }

    @Test
    fun `单组多书-书目数按条目总数计数`() {
        // 红点：书目数漏计 / 把已读条目排除出 bookCount，本用例红。
        val entries = listOf(
            entry("b1", "A", 1000L, 50),
            entry("b2", "A", 1200L, 80),
            entry("b3", "A", 1400L, 100),
        )
        val state = summarized(ShelfGroupSummarizer.summarize(entries))
        val summary = state.summaries.first()
        assertEquals(3, summary.bookCount)
        assertEquals(2, summary.unreadCount)
    }

    @Test
    fun `未读判定-缺时间戳视为未读`() {
        // 红点：缺时间戳被误判已读，本用例红。
        val state = summarized(ShelfGroupSummarizer.summarize(listOf(entry("b1", "A", null, 50))))
        assertEquals(1, state.summaries.first().unreadCount)
    }

    @Test
    fun `未读判定-进度小于100视为未读`() {
        // 红点：进度 80% 被误判已读，本用例红。
        val state = summarized(ShelfGroupSummarizer.summarize(listOf(entry("b1", "A", 1000L, 80))))
        assertEquals(1, state.summaries.first().unreadCount)
    }

    @Test
    fun `未读判定-进度等于100视为已读`() {
        // 红点：进度 100% 仍计入未读，本用例红。
        val state = summarized(ShelfGroupSummarizer.summarize(listOf(entry("b1", "A", 1000L, 100))))
        assertEquals(0, state.summaries.first().unreadCount)
    }

    @Test
    fun `进度为0-视为未读`() {
        // 红点：进度 0 被误判已读（与「进度 0 = 尚未开读」口径冲突），本用例红。
        val state = summarized(ShelfGroupSummarizer.summarize(listOf(entry("b1", "A", 1000L, 0))))
        assertEquals(1, state.summaries.first().unreadCount)
    }

    @Test
    fun `最近阅读时间-取组内非空时间戳最大值`() {
        // 红点：最近时间取最小值 / 首条 / 末条而非最大值，本用例红。
        val entries = listOf(
            entry("b1", "A", 500L, 50),
            entry("b2", "A", 1200L, 50),
            entry("b3", "A", 800L, 50),
        )
        val state = summarized(ShelfGroupSummarizer.summarize(entries))
        assertEquals(1200L, state.summaries.first().lastReadAt)
    }

    @Test
    fun `多组-各自独立聚合书目数与未读数`() {
        // 红点：跨组串计未读 / 书目数，或组键互相覆盖，本用例红。
        val entries = listOf(
            entry("a1", "Alpha", 1000L, 50),
            entry("a2", "Alpha", 1200L, 100),
            entry("b1", "Beta", 1400L, 100),
        )
        val state = summarized(ShelfGroupSummarizer.summarize(entries))
        assertEquals(2, state.summaries.size)
        val alpha = summaryOf(state, "Alpha")
        val beta = summaryOf(state, "Beta")
        assertEquals(2, alpha.bookCount)
        assertEquals(1, alpha.unreadCount)
        assertEquals(1200L, alpha.lastReadAt)
        assertEquals(1, beta.bookCount)
        assertEquals(0, beta.unreadCount)
        assertEquals(1400L, beta.lastReadAt)
    }

    @Test
    fun `空白组键-回落未分组桶且全表回报计数`() {
        // 红点：空白键被静默丢弃 / 落到空串键 / 不回报回落数，本用例红。
        val entries = listOf(
            entry("b1", "   "),
            entry("b2", ""),
            entry("b3", "Alpha"),
        )
        val state = summarized(ShelfGroupSummarizer.summarize(entries))
        val ungrouped = summaryOf(state, ShelfGroupSummaryLimits.UNGROUPED_KEY)
        assertEquals(2, ungrouped.bookCount)
        assertEquals(2, ungrouped.absorbedBlankKeyCount)
        assertEquals(2, state.remappedBlankKeyCount)
        // 依主件 KDoc：absorbedBlankKeyCount 只计本组内原始组键为空白的条目；Alpha 桶无空白键，记 0。
        assertEquals(0, summaryOf(state, "Alpha").absorbedBlankKeyCount)
    }

    @Test
    fun `进度越界-大于100拒绝并带原因码与涉案id`() {
        // 红点：120% 进度被截断 / 放行聚合，本用例红。
        val bad = entry("bad", "A", 1000L, 120)
        val state = rejected(ShelfGroupSummarizer.summarize(listOf(bad)))
        assertEquals(ShelfSummaryRejectReason.PROGRESS_OUT_OF_RANGE, state.reason)
        assertEquals("bad", state.offendingBookId)
        assertEquals("A", state.offendingGroupKey)
        assertTrue(state.detail.contains("120"))
    }

    @Test
    fun `进度越界-小于0拒绝并带涉案id`() {
        // 红点：负进度被放行或截断为 0，本用例红。
        val bad = entry("bad", "A", 1000L, -5)
        val state = rejected(ShelfGroupSummarizer.summarize(listOf(bad)))
        assertEquals(ShelfSummaryRejectReason.PROGRESS_OUT_OF_RANGE, state.reason)
        assertEquals("bad", state.offendingBookId)
    }

    @Test
    fun `负时间戳-拒绝并带涉案id与组键`() {
        // 红点：负时间戳被当作 null / 0 放行聚合，本用例红。
        val bad = entry("bad", "Alpha", -1L, 50)
        val state = rejected(ShelfGroupSummarizer.summarize(listOf(bad)))
        assertEquals(ShelfSummaryRejectReason.NEGATIVE_TIMESTAMP, state.reason)
        assertEquals("bad", state.offendingBookId)
        assertEquals("Alpha", state.offendingGroupKey)
    }

    @Test
    fun `组内重复id-拒绝且带重复书目id`() {
        // 红点：同组重复 id 被静默去重 / 合并计数，本用例红。
        val entries = listOf(
            entry("dup", "A", 1000L, 50),
            entry("dup", "A", 1200L, 80),
        )
        val state = rejected(ShelfGroupSummarizer.summarize(entries))
        assertEquals(ShelfSummaryRejectReason.DUPLICATE_BOOK_ID, state.reason)
        assertEquals("dup", state.offendingBookId)
    }

    @Test
    fun `空书架-返回空书架态不造空白摘要`() {
        // 红点：空表落 Summarized 空列表 / null，本用例红。
        val state = ShelfGroupSummarizer.summarize(emptyList())
        assertTrue(state is ShelfGroupSummaryState.EmptyShelf)
    }

    @Test
    fun `全已读组-未读数为0`() {
        // 红点：已读条目仍计入未读，本用例红。
        val entries = listOf(
            entry("b1", "A", 1000L, 100),
            entry("b2", "A", 1200L, 100),
        )
        val state = summarized(ShelfGroupSummarizer.summarize(entries))
        assertEquals(2, state.summaries.first().bookCount)
        assertEquals(0, state.summaries.first().unreadCount)
    }

    @Test
    fun `字典序-摘要按组键排序与输入排列顺序无关`() {
        // 红点：输出保留输入序 / 依赖哈希序，调换输入序后结果不一致，本用例红。
        val shuffled = listOf(
            entry("c1", "C", 1000L, 50),
            entry("a1", "A", 1000L, 50),
            entry("b1", "B", 1000L, 50),
        )
        val state = summarized(ShelfGroupSummarizer.summarize(shuffled))
        assertEquals(listOf("A", "B", "C"), state.summaries.map { it.groupKey })

        val reversed = listOf(
            entry("b1", "B", 1000L, 50),
            entry("a1", "A", 1000L, 50),
            entry("c1", "C", 1000L, 50),
        )
        val stateReversed = summarized(ShelfGroupSummarizer.summarize(reversed))
        assertEquals(state.summaries, stateReversed.summaries)
    }

    @Test
    fun `幂等-同一输入两次聚合逐字段相等`() {
        // 红点：聚合持有可变状态 / 顺序抖动导致两次结果不等，本用例红。
        val entries = listOf(
            entry("b1", "A", 1000L, 50),
            entry("b2", "B", null, 80),
            entry("b3", "A", 1400L, 100),
        )
        val first = ShelfGroupSummarizer.summarize(entries)
        val second = ShelfGroupSummarizer.summarize(entries)
        assertEquals(first, second)
    }

    @Test
    fun `抽样大列表-二十组二百本计数与未读逐项一致`() {
        // 红点：批量聚合漏组 / 串未读 / 组内最近时间取错，本用例红。
        val entries = buildList {
            for (groupIndex in 0 until 20) {
                val groupKey = "G$groupIndex"
                for (bookIndex in 0 until 10) {
                    val finished = bookIndex % 2 == 0
                    add(
                        entry(
                            id = "$groupKey-$bookIndex",
                            group = groupKey,
                            lastReadAt = 1000L * bookIndex + groupIndex,
                            progress = if (finished) 100 else 50,
                        ),
                    )
                }
            }
        }
        val state = summarized(ShelfGroupSummarizer.summarize(entries))
        assertEquals(20, state.summaries.size)
        assertTrue(state.summaries.all { it.bookCount == 10 })
        assertTrue(state.summaries.all { it.unreadCount == 5 })
        assertTrue(state.summaries.all { it.lastReadAt == 9000L + it.groupKey.removePrefix("G").toLong() })
        assertEquals(0, state.remappedBlankKeyCount)
    }

    @Test
    fun `显式已读标记-视为已读不计未读`() {
        // 红点：read 标记被忽略，只看进度，本用例红。
        val state = summarized(
            ShelfGroupSummarizer.summarize(
                listOf(entry("b1", "A", null, null, read = true)),
            ),
        )
        assertEquals(0, state.summaries.first().unreadCount)
        assertNull(state.summaries.first().lastReadAt)
    }

    @Test
    fun `不同组同id-不算组内重复允许并存`() {
        // 红点：判重跨组误杀（同一 id 进两个分组被拒），本用例红。
        val entries = listOf(
            entry("same", "A", 1000L, 50),
            entry("same", "B", 1200L, 80),
        )
        val state = summarized(ShelfGroupSummarizer.summarize(entries))
        assertEquals(2, state.summaries.size)
        assertTrue(state.summaries.all { it.bookCount == 1 })
    }

    @Test
    fun `reducer-提交条目迁移已汇总复位回到空书架`() {
        // 红点：reducer 不改状态 / 复位残留旧摘要，本用例红。
        val events = listOf(
            ShelfGroupSummaryEvent.BooksSubmitted(listOf(entry("b1", "A", 1000L, 50))),
            ShelfGroupSummaryEvent.Reset,
        )
        var state: ShelfGroupSummaryState = ShelfGroupSummaryState.EmptyShelf
        for (event in events) {
            state = ShelfGroupSummarizer.reduce(state, event)
        }
        assertTrue(state is ShelfGroupSummaryState.EmptyShelf)

        val afterSubmit = ShelfGroupSummarizer.reduce(
            ShelfGroupSummaryState.EmptyShelf,
            ShelfGroupSummaryEvent.BooksSubmitted(listOf(entry("b1", "A", 1000L, 50))),
        )
        assertTrue(afterSubmit is ShelfGroupSummaryState.Summarized)
    }
}
