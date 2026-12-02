package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 高亮统计与导出摘要聚合器单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：单条、同色档多条、多色档、按标签聚合、标签跨色档、总数守恒、空集、字符数 0、
 * 负字符数拒绝、非法色档键拒绝（带键名）、空白书 id 拒绝、字典序稳定、幂等、单标签单条、
 * 大列表抽样守恒、一条多标签计数、空白标签剔除、事件归约、五档白名单全量合法、拒绝原因枚举。
 */
class HighlightStatsAggregatorTest {

    // ---------- 主路径 ----------

    @Test
    fun `single entry summarizes one tier one tag with total count and chars`() {
        val summary = summarized(
            HighlightStatsAggregator.summarize(
                listOf(entry(charCount = 5, tags = setOf("重点")))
            )
        )

        assertEquals(1, summary.totalCount)
        assertEquals(5, summary.totalChars)
        assertEquals(1, summary.tierBreakdown.size)
        assertEquals(1, summary.tagBreakdown.size)
        assertEquals(1, summary.tierBreakdown[0].count)
        assertEquals(5, summary.tierBreakdown[0].charCount)
    }

    @Test
    fun `multiple entries same tier aggregate count and chars`() {
        val summary = summarized(
            HighlightStatsAggregator.summarize(
                listOf(
                    entry(tierKey = HighlightMark.KEY_POINT.name, charCount = 3),
                    entry(tierKey = HighlightMark.KEY_POINT.name, charCount = 4),
                )
            )
        )

        assertEquals(2, summary.totalCount)
        assertEquals(7, summary.totalChars)
        assertEquals(1, summary.tierBreakdown.size)
        val tier = summary.tierBreakdown[0]
        assertEquals(HighlightMark.KEY_POINT.name, tier.tierKey)
        assertEquals(2, tier.count)
        assertEquals(7, tier.charCount)
    }

    @Test
    fun `multiple tiers split into tier breakdown`() {
        val summary = summarized(
            HighlightStatsAggregator.summarize(
                listOf(
                    entry(tierKey = HighlightMark.KEY_POINT.name, charCount = 3),
                    entry(tierKey = HighlightMark.GOLD_MARK.name, charCount = 6),
                )
            )
        )

        assertEquals(2, summary.tierBreakdown.size)
        val byTier = summary.tierBreakdown.associateBy { it.tierKey }
        assertEquals(1, byTier.getValue(HighlightMark.KEY_POINT.name).count)
        assertEquals(3, byTier.getValue(HighlightMark.KEY_POINT.name).charCount)
        assertEquals(1, byTier.getValue(HighlightMark.GOLD_MARK.name).count)
        assertEquals(6, byTier.getValue(HighlightMark.GOLD_MARK.name).charCount)
    }

    @Test
    fun `tag breakdown aggregates by tag across entries`() {
        val summary = summarized(
            HighlightStatsAggregator.summarize(
                listOf(
                    entry(tags = setOf("摘录"), charCount = 2),
                    entry(tags = setOf("摘录"), charCount = 5),
                )
            )
        )

        assertEquals(1, summary.tagBreakdown.size)
        val tag = summary.tagBreakdown[0]
        assertEquals("摘录", tag.tag)
        assertEquals(2, tag.count)
        assertEquals(7, tag.charCount)
    }

    @Test
    fun `same tag across tiers counted together in tag breakdown`() {
        val summary = summarized(
            HighlightStatsAggregator.summarize(
                listOf(
                    entry(tierKey = HighlightMark.KEY_POINT.name, tags = setOf("人物"), charCount = 4),
                    entry(tierKey = HighlightMark.GOLD_MARK.name, tags = setOf("人物"), charCount = 6),
                )
            )
        )

        assertEquals(2, summary.tierBreakdown.size)
        assertEquals(1, summary.tagBreakdown.size)
        assertEquals(2, summary.tagBreakdown[0].count)
        assertEquals(10, summary.tagBreakdown[0].charCount)
    }

    @Test
    fun `total count and chars conserved across tier breakdown`() {
        val summary = summarized(
            HighlightStatsAggregator.summarize(
                listOf(
                    entry(tierKey = HighlightMark.KEY_POINT.name, charCount = 3),
                    entry(tierKey = HighlightMark.GOLD_MARK.name, charCount = 4),
                    entry(tierKey = HighlightMark.COPPER_TAG.name, charCount = 5),
                )
            )
        )

        assertEquals(3, summary.totalCount)
        assertEquals(12, summary.totalChars)
        assertEquals(summary.totalCount, summary.tierBreakdown.sumOf { it.count })
        assertEquals(summary.totalChars, summary.tierBreakdown.sumOf { it.charCount })
    }

    // ---------- 边界：空集与零字符 ----------

    @Test
    fun `empty entry list returns empty state`() {
        val state = HighlightStatsAggregator.summarize(emptyList())

        assertTrue(state is HighlightStatsState.Empty)
    }

    @Test
    fun `zero char count accepted as summarized`() {
        val summary = summarized(
            HighlightStatsAggregator.summarize(
                listOf(entry(charCount = 0))
            )
        )

        assertEquals(1, summary.totalCount)
        assertEquals(0, summary.totalChars)
        assertEquals(0, summary.tierBreakdown[0].charCount)
    }

    // ---------- 边界：拒绝态 ----------

    @Test
    fun `negative char count rejected with reason`() {
        val state = HighlightStatsAggregator.summarize(listOf(entry(charCount = -1)))

        assertTrue(state is HighlightStatsState.Rejected)
        val rejected = state as HighlightStatsState.Rejected
        assertEquals(HighlightStatsRejectReason.NEGATIVE_CHAR_COUNT, rejected.reason)
        assertTrue(rejected.message.contains("-1"))
    }

    @Test
    fun `unknown tier key rejected and message carries the key name`() {
        val state = HighlightStatsAggregator.summarize(listOf(entry(tierKey = "UNKNOWN_TIER")))

        assertTrue(state is HighlightStatsState.Rejected)
        val rejected = state as HighlightStatsState.Rejected
        assertEquals(HighlightStatsRejectReason.INVALID_TIER_KEY, rejected.reason)
        assertTrue(rejected.message.contains("UNKNOWN_TIER"))
    }

    @Test
    fun `blank book id rejected including whitespace only`() {
        val emptyState = HighlightStatsAggregator.summarize(listOf(entry(bookId = "")))
        val blankState = HighlightStatsAggregator.summarize(listOf(entry(bookId = "   ")))

        assertTrue(emptyState is HighlightStatsState.Rejected)
        assertEquals(
            HighlightStatsRejectReason.BLANK_BOOK_ID,
            (emptyState as HighlightStatsState.Rejected).reason
        )
        assertTrue(blankState is HighlightStatsState.Rejected)
        assertEquals(
            HighlightStatsRejectReason.BLANK_BOOK_ID,
            (blankState as HighlightStatsState.Rejected).reason
        )
    }

    // ---------- 排序与幂等 ----------

    @Test
    fun `tier and tag breakdown sorted lexicographically regardless of input order`() {
        val summary = summarized(
            HighlightStatsAggregator.summarize(
                listOf(
                    entry(tierKey = HighlightMark.LIGHT_NOTE.name, tags = setOf("c")),
                    entry(tierKey = HighlightMark.KEY_POINT.name, tags = setOf("a")),
                    entry(tierKey = HighlightMark.GOLD_MARK.name, tags = setOf("b")),
                )
            )
        )

        assertEquals(
            listOf("GOLD_MARK", "KEY_POINT", "LIGHT_NOTE"),
            summary.tierBreakdown.map { it.tierKey }
        )
        assertEquals(listOf("a", "b", "c"), summary.tagBreakdown.map { it.tag })
    }

    @Test
    fun `summarize repeated on same input yields identical result`() {
        val entries = listOf(
            entry(tierKey = HighlightMark.KEY_POINT.name, tags = setOf("a"), charCount = 3),
            entry(tierKey = HighlightMark.SECONDARY.name, tags = setOf("b"), charCount = 8),
        )

        val first = HighlightStatsAggregator.summarize(entries)
        val second = HighlightStatsAggregator.summarize(entries)

        assertEquals(first, second)
    }

    // ---------- 标签口径 ----------

    @Test
    fun `single tag single entry counts one under that tag`() {
        val summary = summarized(
            HighlightStatsAggregator.summarize(
                listOf(entry(tags = setOf("摘录"), charCount = 6))
            )
        )

        assertEquals(1, summary.tagBreakdown.size)
        assertEquals("摘录", summary.tagBreakdown[0].tag)
        assertEquals(1, summary.tagBreakdown[0].count)
        assertEquals(6, summary.tagBreakdown[0].charCount)
    }

    @Test
    fun `one entry with multiple tags counts each tag once and entry once in total`() {
        val summary = summarized(
            HighlightStatsAggregator.summarize(
                listOf(entry(tags = setOf("人物", "典故"), charCount = 7))
            )
        )

        assertEquals(1, summary.totalCount)
        assertEquals(7, summary.totalChars)
        assertEquals(2, summary.tagBreakdown.size)
        assertEquals(1, summary.tagBreakdown[0].count)
        assertEquals(1, summary.tagBreakdown[1].count)
        assertEquals(7, summary.tagBreakdown.sumOf { it.charCount })
    }

    @Test
    fun `blank tags trimmed and dropped from tag breakdown`() {
        val summary = summarized(
            HighlightStatsAggregator.summarize(
                listOf(entry(tags = setOf("  ", "摘录", "")))
            )
        )

        assertEquals(1, summary.tagBreakdown.size)
        assertEquals("摘录", summary.tagBreakdown[0].tag)
    }

    // ---------- 大列表与白名单 ----------

    @Test
    fun `large sampled list keeps total and tier conservation`() {
        val entries = buildList {
            repeat(300) { index ->
                val tier = if (index % 2 == 0) HighlightMark.KEY_POINT.name else HighlightMark.GOLD_MARK.name
                add(entry(tierKey = tier, tags = setOf("抽样"), charCount = index + 1))
            }
        }

        val summary = summarized(HighlightStatsAggregator.summarize(entries))

        assertEquals(300, summary.totalCount)
        assertEquals(entries.sumOf { it.charCount }, summary.totalChars)
        assertEquals(300, summary.tierBreakdown.sumOf { it.count })
        assertEquals(summary.totalChars, summary.tierBreakdown.sumOf { it.charCount })
        assertEquals(150, summary.tierBreakdown.first { it.tierKey == HighlightMark.KEY_POINT.name }.count)
        assertEquals(150, summary.tierBreakdown.first { it.tierKey == HighlightMark.GOLD_MARK.name }.count)
    }

    @Test
    fun `all five whitelist tier keys accepted in one batch`() {
        val entries = HighlightMark.entries.map { mark ->
            entry(tierKey = mark.name, tags = setOf(mark.displayName), charCount = 2)
        }

        val summary = summarized(HighlightStatsAggregator.summarize(entries))

        assertEquals(5, summary.tierBreakdown.size)
        assertEquals(5, summary.totalCount)
        assertEquals(10, summary.totalChars)
    }

    // ---------- 事件归约 ----------

    @Test
    fun `snapshot event summarizes and cleared event returns empty`() {
        val snapshot = HighlightStatsEvent.Snapshot(listOf(entry(charCount = 4)))
        val afterSnapshot = HighlightStatsAggregator.reduce(snapshot, HighlightStatsState.Empty)

        assertTrue(afterSnapshot is HighlightStatsState.Summarized)

        val afterCleared = HighlightStatsAggregator.reduce(HighlightStatsEvent.Cleared, afterSnapshot)
        assertTrue(afterCleared is HighlightStatsState.Empty)
    }

    // ---------- 夹具 ----------

    private fun entry(
        bookId: String = "book-1",
        tierKey: String = HighlightMark.KEY_POINT.name,
        tags: Set<String> = setOf("摘录"),
        charCount: Int = 4,
    ): HighlightStatEntry = HighlightStatEntry(bookId, tierKey, tags, charCount)

    private fun summarized(state: HighlightStatsState): HighlightStatsSummary {
        assertTrue(state is HighlightStatsState.Summarized)
        return (state as HighlightStatsState.Summarized).summary
    }
}
