package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 同一高亮跨页片段合并器单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：两页连续合并 / 三页连续合并 / 单页单片 / 单缺口 / 多缺口列出 / 同页多片拒绝 /
 * 页码 0 与负数拒绝 / 偏移倒序拒绝 / 负偏移拒绝 / 片段集空拒绝 / 片段数超上限拒绝 /
 * 跨度超上限拒绝 / 幂等 / 乱序输入归一 / 文本首尾直拼 / 大样本连续合并 / 确定序不依赖输入原序 /
 * 事件入口与直调一致 / 缺口态不产出合并全文。断言落到具体页码、跨度、缺口清单、合并文本与原因码。
 */
class CrossPageHighlightMergerTest {

    // ---------- 主路径：连续合并 ----------

    @Test
    fun `two consecutive pages merge into one fragment`() {
        val result = CrossPageHighlightMerger.merge(
            listOf(
                frag(page = 1, text = "春秋"),
                frag(page = 2, text = "左传"),
            ),
        )

        assertTrue(result is CrossPageHighlightState.Merged)
        val merged = result as CrossPageHighlightState.Merged
        assertEquals("春秋左传", merged.mergedText)
        assertEquals(1, merged.firstPage)
        assertEquals(2, merged.lastPage)
        assertEquals(2, merged.pageSpan)
        assertEquals(listOf(1, 2), merged.orderedFragments.map { it.page })
    }

    @Test
    fun `three consecutive pages merge in page order`() {
        val result = CrossPageHighlightMerger.merge(
            listOf(
                frag(page = 1, text = "隐公"),
                frag(page = 2, text = "元年"),
                frag(page = 3, text = "春"),
            ),
        )

        val merged = result as CrossPageHighlightState.Merged
        assertEquals("隐公元年春", merged.mergedText)
        assertEquals(1, merged.firstPage)
        assertEquals(3, merged.lastPage)
        assertEquals(3, merged.pageSpan)
    }

    @Test
    fun `single fragment on one page merges with span one`() {
        val result = CrossPageHighlightMerger.merge(
            listOf(frag(page = 7, text = "一句高亮")),
        )

        val merged = result as CrossPageHighlightState.Merged
        assertEquals("一句高亮", merged.mergedText)
        assertEquals(7, merged.firstPage)
        assertEquals(7, merged.lastPage)
        assertEquals(1, merged.pageSpan)
        assertEquals(1, merged.orderedFragments.size)
    }

    @Test
    fun `text fragments concatenate head to tail without separator`() {
        val result = CrossPageHighlightMerger.merge(
            listOf(
                frag(page = 1, start = 0, end = 2, text = "鲁隐"),
                frag(page = 2, start = 3, end = 5, text = "公"),
            ),
        )

        val merged = result as CrossPageHighlightState.Merged
        assertEquals("鲁隐公", merged.mergedText)
        assertEquals("", merged.mergedText.filter { it == '，' || it == ' ' || it == '\n' })
    }

    // ---------- 缺口态 ----------

    @Test
    fun `one missing page is listed in gap state`() {
        val result = CrossPageHighlightMerger.merge(
            listOf(
                frag(page = 1, text = "甲"),
                frag(page = 3, text = "丙"),
            ),
        )

        assertTrue(result is CrossPageHighlightState.HasGap)
        val gap = result as CrossPageHighlightState.HasGap
        assertEquals(listOf(2), gap.missingPages)
        assertEquals(1, gap.firstPage)
        assertEquals(3, gap.lastPage)
        assertEquals(listOf(1, 3), gap.orderedFragments.map { it.page })
    }

    @Test
    fun `multiple missing pages are listed in ascending order`() {
        val result = CrossPageHighlightMerger.merge(
            listOf(
                frag(page = 1, text = "甲"),
                frag(page = 3, text = "丙"),
                frag(page = 5, text = "戊"),
            ),
        )

        val gap = result as CrossPageHighlightState.HasGap
        assertEquals(listOf(2, 4), gap.missingPages)
        assertEquals(1, gap.firstPage)
        assertEquals(5, gap.lastPage)
    }

    @Test
    fun `gap state does not carry merged whole text`() {
        val result = CrossPageHighlightMerger.merge(
            listOf(
                frag(page = 2, text = "乙"),
                frag(page = 4, text = "丁"),
            ),
        )

        val gap = result as CrossPageHighlightState.HasGap
        assertEquals(listOf(3), gap.missingPages)
        assertTrue(gap.orderedFragments.all { it.text.isNotBlank() })
    }

    // ---------- 拒绝分支 ----------

    @Test
    fun `empty fragment set is rejected`() {
        val result = CrossPageHighlightMerger.merge(emptyList())

        val rejected = result as CrossPageHighlightState.Rejected
        assertEquals(CrossPageRejectReason.EMPTY_FRAGMENTS, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `zero page number is rejected`() {
        val result = CrossPageHighlightMerger.merge(
            listOf(frag(page = 0, text = "页码为零")),
        )

        val rejected = result as CrossPageHighlightState.Rejected
        assertEquals(CrossPageRejectReason.PAGE_NON_POSITIVE, rejected.reason)
    }

    @Test
    fun `negative page number is rejected`() {
        val result = CrossPageHighlightMerger.merge(
            listOf(frag(page = -3, text = "页码为负")),
        )

        val rejected = result as CrossPageHighlightState.Rejected
        assertEquals(CrossPageRejectReason.PAGE_NON_POSITIVE, rejected.reason)
    }

    @Test
    fun `reversed in-segment offset is rejected`() {
        val result = CrossPageHighlightMerger.merge(
            listOf(HighlightPageFragment(page = 1, start = 8, end = 3, text = "倒序")),
        )

        val rejected = result as CrossPageHighlightState.Rejected
        assertEquals(CrossPageRejectReason.OFFSET_REVERSED, rejected.reason)
    }

    @Test
    fun `negative in-segment offset is rejected`() {
        val result = CrossPageHighlightMerger.merge(
            listOf(HighlightPageFragment(page = 1, start = -1, end = 4, text = "负偏移")),
        )

        val rejected = result as CrossPageHighlightState.Rejected
        assertEquals(CrossPageRejectReason.OFFSET_REVERSED, rejected.reason)
    }

    @Test
    fun `duplicate page with two fragments is rejected`() {
        val result = CrossPageHighlightMerger.merge(
            listOf(
                frag(page = 2, text = "上半"),
                frag(page = 2, text = "下半"),
            ),
        )

        val rejected = result as CrossPageHighlightState.Rejected
        assertEquals(CrossPageRejectReason.DUPLICATE_PAGE, rejected.reason)
        assertTrue(rejected.detail.contains("2"))
    }

    @Test
    fun `fragment count over default limit is rejected`() {
        val fragments = (1..CrossPageHighlightLimits.MAX_FRAGMENT_COUNT + 1)
            .map { frag(page = it, text = "页$it") }

        val result = CrossPageHighlightMerger.merge(fragments)

        val rejected = result as CrossPageHighlightState.Rejected
        assertEquals(CrossPageRejectReason.FRAGMENT_OVER_LIMIT, rejected.reason)
    }

    @Test
    fun `page span over default limit is rejected`() {
        val fragments = (1..CrossPageHighlightLimits.MAX_PAGE_SPAN + 1)
            .map { frag(page = it, text = "页$it") }

        val result = CrossPageHighlightMerger.merge(
            fragments,
            fragmentLimit = CrossPageHighlightLimits.MAX_FRAGMENT_COUNT + 1,
        )

        val rejected = result as CrossPageHighlightState.Rejected
        assertEquals(CrossPageRejectReason.PAGE_SPAN_OVER_LIMIT, rejected.reason)
    }

    // ---------- 定序 / 幂等 / 确定性 ----------

    @Test
    fun `unsorted input is normalized to ascending page order`() {
        val shuffled = listOf(
            frag(page = 3, text = "丙"),
            frag(page = 1, text = "甲"),
            frag(page = 2, text = "乙"),
        )

        val result = CrossPageHighlightMerger.merge(shuffled)

        val merged = result as CrossPageHighlightState.Merged
        assertEquals("甲乙丙", merged.mergedText)
        assertEquals(listOf(1, 2, 3), merged.orderedFragments.map { it.page })
    }

    @Test
    fun `merge result is idempotent across repeated calls`() {
        val fragments = listOf(
            frag(page = 1, text = "先"),
            frag(page = 2, text = "后"),
        )

        val first = CrossPageHighlightMerger.merge(fragments)
        val second = CrossPageHighlightMerger.merge(fragments)

        assertEquals(first, second)
    }

    @Test
    fun `different permutations yield identical deterministic result`() {
        val permutationA = listOf(
            frag(page = 1, text = "甲"),
            frag(page = 2, text = "乙"),
            frag(page = 3, text = "丙"),
        )
        val permutationB = listOf(
            frag(page = 3, text = "丙"),
            frag(page = 1, text = "甲"),
            frag(page = 2, text = "乙"),
        )

        val resultA = CrossPageHighlightMerger.merge(permutationA)
        val resultB = CrossPageHighlightMerger.merge(permutationB)

        assertEquals(resultA, resultB)
        val mergedA = resultA as CrossPageHighlightState.Merged
        assertEquals("甲乙丙", mergedA.mergedText)
    }

    @Test
    fun `large consecutive sample merges head and tail correctly`() {
        val fragments = (1..15).map { frag(page = it, text = "字$it") }

        val result = CrossPageHighlightMerger.merge(fragments)

        val merged = result as CrossPageHighlightState.Merged
        assertEquals(1, merged.firstPage)
        assertEquals(15, merged.lastPage)
        assertEquals(15, merged.pageSpan)
        assertEquals("字1字2字3字4字5字6字7字8字9字10字11字12字13字14字15", merged.mergedText)
    }

    @Test
    fun `event entry delegates to direct merge with same result`() {
        val fragments = listOf(
            frag(page = 1, text = "事"),
            frag(page = 2, text = "件"),
        )

        val viaEvent = CrossPageHighlightMerger.transition(
            CrossPageHighlightEvent.FragmentsProvided(fragments),
        )
        val direct = CrossPageHighlightMerger.merge(fragments)

        assertEquals(direct, viaEvent)
    }

    // ---------- 夹具 ----------

    /** 构造一页片段：起止偏移默认按文本长度取整段，页码为入参。 */
    private fun frag(page: Int, start: Int = 0, end: Int? = null, text: String) =
        HighlightPageFragment(page = page, start = start, end = end ?: text.length, text = text)
}
