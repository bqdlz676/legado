package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FeedTagFilterMachine] 与 [FeedTagFilterState] 纯状态机单测。
 *
 * 覆盖：全选、单标签命中、多标签并集（不取交集）、目录内残留标签零命中空结果、大小写归一、
 * 首尾空白与内部空白归一、空标签串拒绝、标签超长拒绝、选中标签数超限拒绝、选中标签不存在拒绝、
 * 计数聚合、幂等、单源多标签任一命中、同源重复标签只计一次、两源同标签、大样本抽样、
 * 输入次序不影响确定序、命中源字典序、清空事件、选择事件等价直传。
 * 每个 sealed 分支与每条拒绝码至少一条断言；本件不跑编译，红绿只认云端 CI；断言均为可失败断言。
 */
class FeedTagFilterMachineTest {

    private fun source(id: String, vararg tags: String) =
        FeedTagSource(sourceId = id, tags = tags.toList())

    private fun filtered(result: FeedTagFilterState) = result as FeedTagFilterState.Filtered

    private fun rejected(result: FeedTagFilterState) = result as FeedTagFilterState.Rejected

    private fun countOf(counts: List<FeedTagCount>, tag: String): Int =
        counts.first { it.tag == tag }.sourceCount

    private val sources = listOf(
        source("s1", "tech", "android"),
        source("s2", "news"),
        source("s3", "tech", "politics"),
    )

    @Test
    fun `empty selection returns all selected with full source count`() {
        val result = FeedTagFilterMachine.filter(sources, emptyList())

        assertTrue(result is FeedTagFilterState.AllSelected)
        val all = result as FeedTagFilterState.AllSelected
        assertEquals(3, all.totalSourceCount)
        assertEquals(2, countOf(all.counts, "tech"))
        assertEquals(1, countOf(all.counts, "news"))
    }

    @Test
    fun `single tag matches only carriers of that tag`() {
        val result = FeedTagFilterMachine.filter(sources, listOf("tech"))

        assertEquals(listOf("s1", "s3"), filtered(result).matchedSourceIds)
    }

    @Test
    fun `multi tag union includes carriers of any selected tag`() {
        val result = FeedTagFilterMachine.filter(sources, listOf("tech", "news"))

        // 并集口径：s2 只挂 news 也入选；不取交集，s2 不因缺 tech 被剔除。
        assertEquals(listOf("s1", "s2", "s3"), filtered(result).matchedSourceIds)
    }

    @Test
    fun `known catalog tag with empty pool match returns explicit empty result`() {
        val pool = listOf(source("s1", "tech"))

        val result = FeedTagFilterMachine.filter(
            sources = pool,
            selectedTags = listOf("news"),
            catalogTags = listOf("news"),
        )

        assertTrue(result is FeedTagFilterState.EmptyResult)
        val empty = result as FeedTagFilterState.EmptyResult
        assertEquals(listOf("news"), empty.selectedTags)
        assertEquals(1, countOf(empty.counts, "tech"))
    }

    @Test
    fun `tag matching is case insensitive after normalization`() {
        val pool = listOf(source("s1", "Tech"))

        val result = FeedTagFilterMachine.filter(pool, listOf("TECH"))

        assertEquals(listOf("s1"), filtered(result).matchedSourceIds)
        assertEquals("tech", filtered(result).counts.single().tag)
    }

    @Test
    fun `leading trailing and inner whitespace are collapsed before matching`() {
        val pool = listOf(
            source("s1", "  news "),
            source("s2", "tech   android"),
        )

        val trimmed = FeedTagFilterMachine.filter(pool, listOf("news"))
        assertEquals(listOf("s1"), filtered(trimmed).matchedSourceIds)

        val collapsed = FeedTagFilterMachine.filter(pool, listOf("tech android"))
        assertEquals(listOf("s2"), filtered(collapsed).matchedSourceIds)
    }

    @Test
    fun `blank tag string is rejected instead of silently dropped`() {
        val result = FeedTagFilterMachine.filter(sources, listOf("", "   "))

        val reject = rejected(result)
        assertEquals(FeedTagFilterRejectReason.EMPTY_TAG, reject.reason)
        assertTrue(reject.reasonText.contains("空标签串"))
    }

    @Test
    fun `selected tag count above limit is rejected`() {
        val tags = (1..FeedTagFilterLimits.MAX_SELECTED_TAG_COUNT + 1).map { "t$it" }

        val result = FeedTagFilterMachine.filter(
            sources = emptyList(),
            selectedTags = tags,
            catalogTags = tags,
        )

        val reject = rejected(result)
        assertEquals(FeedTagFilterRejectReason.TAG_COUNT_EXCEEDED, reject.reason)
        assertEquals(tags.size, reject.offendingTags.size)
    }

    @Test
    fun `tag absent from catalog is rejected as unknown`() {
        val result = FeedTagFilterMachine.filter(sources, listOf("weather"))

        val reject = rejected(result)
        assertEquals(FeedTagFilterRejectReason.UNKNOWN_TAG, reject.reason)
        assertEquals(listOf("weather"), reject.offendingTags)
    }

    @Test
    fun `counts aggregate sources by normalized tag`() {
        val pool = listOf(
            source("s1", "tech"),
            source("s2", "tech", "news"),
            source("s3", "news"),
        )

        val result = FeedTagFilterMachine.filter(pool, listOf("tech", "news"))

        assertEquals(2, countOf(filtered(result).counts, "tech"))
        assertEquals(2, countOf(filtered(result).counts, "news"))
    }

    @Test
    fun `repeated identical call produces identical result`() {
        val first = FeedTagFilterMachine.filter(sources, listOf("tech"))
        val second = FeedTagFilterMachine.filter(sources, listOf("tech"))

        assertEquals(first, second)
    }

    @Test
    fun `source with multiple tags matches on any one selected tag`() {
        val pool = listOf(source("s1", "alpha", "beta", "gamma"))

        val result = FeedTagFilterMachine.filter(pool, listOf("beta"))

        assertEquals(listOf("s1"), filtered(result).matchedSourceIds)
    }

    @Test
    fun `duplicate tags within one source are counted once`() {
        val pool = listOf(source("s1", "tech", "tech", "TECH"))

        val result = FeedTagFilterMachine.filter(pool, listOf("tech"))

        assertEquals(1, countOf(filtered(result).counts, "tech"))
    }

    @Test
    fun `two sources sharing one tag both contribute to its count`() {
        val pool = listOf(source("s1", "tech"), source("s2", "tech"))

        val result = FeedTagFilterMachine.filter(pool, listOf("tech"))

        assertEquals(2, countOf(filtered(result).counts, "tech"))
    }

    @Test
    fun `large sample union match and counts stay balanced`() {
        val poolTags = listOf("tech", "news", "sports", "politics")
        val big = (0 until 100).map { i ->
            source("src-%03d".format(i), poolTags[i % poolTags.size])
        }

        val result = filtered(FeedTagFilterMachine.filter(big, listOf("tech", "news")))

        assertEquals(50, result.matchedCount)
        assertEquals(25, countOf(filtered(result).counts, "tech"))
        assertEquals(25, countOf(filtered(result).counts, "news"))
        assertEquals(25, countOf(filtered(result).counts, "sports"))
    }

    @Test
    fun `result is stable regardless of source input arrangement`() {
        val forward = FeedTagFilterMachine.filter(sources, listOf("tech"))
        val reversed = FeedTagFilterMachine.filter(sources.reversed(), listOf("tech"))

        assertEquals(filtered(forward).matchedSourceIds, filtered(reversed).matchedSourceIds)
    }

    @Test
    fun `matched source ids are emitted in lexicographic order`() {
        val pool = listOf(
            source("b1", "tech"),
            source("a2", "tech"),
            source("c3", "tech"),
        )

        val result = FeedTagFilterMachine.filter(pool, listOf("tech"))

        assertEquals(listOf("a2", "b1", "c3"), filtered(result).matchedSourceIds)
    }

    @Test
    fun `overlong tag is rejected without truncation`() {
        val longTag = "a".repeat(FeedTagFilterLimits.MAX_TAG_LENGTH + 1)

        val result = FeedTagFilterMachine.filter(sources, listOf(longTag))

        val reject = rejected(result)
        assertEquals(FeedTagFilterRejectReason.TAG_TOO_LONG, reject.reason)
        assertEquals(listOf(longTag), reject.offendingTags)
    }

    @Test
    fun `clear selection event returns all selected`() {
        val result = FeedTagFilterMachine.apply(
            sources,
            FeedTagFilterEvent.ClearSelection,
        )

        assertTrue(result is FeedTagFilterState.AllSelected)
        assertEquals(3, (result as FeedTagFilterState.AllSelected).totalSourceCount)
    }

    @Test
    fun `select tags event is equivalent to direct filter call`() {
        val viaEvent = FeedTagFilterMachine.apply(
            sources,
            FeedTagFilterEvent.SelectTags(listOf("tech")),
        )
        val direct = FeedTagFilterMachine.filter(sources, listOf("tech"))

        assertEquals(viaEvent, direct)
    }
}
