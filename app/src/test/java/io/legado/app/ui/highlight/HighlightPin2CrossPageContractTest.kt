package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 落文 · 跨页片段合并器现状契约 pin2（纯 JVM，零平台依赖）。
 *
 * 本批只钉既有行为，不引入新语义（W22）：补钉既有 CrossPageHighlightMergerTest
 * 未覆盖的分支——恰达条数 / 跨度上限放行、拒绝原因枚举顺序、密封状态三分支构成、
 * 重复页码取最小页、零宽段内偏移放行、收紧后自定义上限拒绝。断言逐条回源
 * app/src/main/java/io/legado/app/ui/highlight/CrossPageHighlightMerger.kt 与
 * CrossPageHighlightState.kt 行号。
 *
 * 与既有件分工：CrossPageHighlightMergerTest 已覆盖两 / 三页合并、缺口列出、各拒绝
 * 主路径、乱序归一、幂等与事件入口；本件只钉上述既有件漏测的边界与结构分支。
 */
class HighlightPin2CrossPageContractTest {

    // ---------- 恰达上限放行 ----------

    @Test
    fun `fragment count equal limit passes merge`() {
        // 被 pin：CrossPageHighlightMerger.kt:75 仅 fragments.size > fragmentLimit 拒绝；
        // 条数恰等于上限不触发 FRAGMENT_OVER_LIMIT。CrossPageHighlightLimits.MAX_FRAGMENT_COUNT
        // 沿用既有实现，不新增口径（CrossPageHighlightState.kt:16）
        val fragments = (1..CrossPageHighlightLimits.MAX_FRAGMENT_COUNT)
            .map { frag(page = it, text = "页$it") }

        val result = CrossPageHighlightMerger.merge(fragments)

        assertTrue(result is CrossPageHighlightState.Merged)
        val merged = result as CrossPageHighlightState.Merged
        assertEquals(CrossPageHighlightLimits.MAX_FRAGMENT_COUNT, merged.orderedFragments.size)
    }

    @Test
    fun `page span equal limit passes merge`() {
        // 被 pin：CrossPageHighlightMerger.kt:95 仅 span > spanLimit 拒绝；跨度恰等于上限不触发
        // PAGE_SPAN_OVER_LIMIT。CrossPageHighlightLimits.MAX_PAGE_SPAN 沿用既有实现，不新增口径
        // （CrossPageHighlightState.kt:22）
        val fragments = (1..CrossPageHighlightLimits.MAX_PAGE_SPAN)
            .map { frag(page = it, text = "字$it") }

        val result = CrossPageHighlightMerger.merge(fragments)

        assertTrue(result is CrossPageHighlightState.Merged)
        val merged = result as CrossPageHighlightState.Merged
        assertEquals(CrossPageHighlightLimits.MAX_PAGE_SPAN, merged.pageSpan)
    }

    // ---------- 拒绝原因枚举与密封结构 ----------

    @Test
    fun `cross page reject reason enum pins six reasons in declaration order`() {
        // 被 pin：CrossPageHighlightState.kt:48 EMPTY_FRAGMENTS；:51 PAGE_NON_POSITIVE；
        // :54 DUPLICATE_PAGE；:57 OFFSET_REVERSED；:60 FRAGMENT_OVER_LIMIT；:63 PAGE_SPAN_OVER_LIMIT
        assertEquals(
            listOf(
                CrossPageRejectReason.EMPTY_FRAGMENTS,
                CrossPageRejectReason.PAGE_NON_POSITIVE,
                CrossPageRejectReason.DUPLICATE_PAGE,
                CrossPageRejectReason.OFFSET_REVERSED,
                CrossPageRejectReason.FRAGMENT_OVER_LIMIT,
                CrossPageRejectReason.PAGE_SPAN_OVER_LIMIT,
            ),
            CrossPageRejectReason.entries.toList(),
        )
    }

    @Test
    fun `cross page sealed state exhaustively covers three variants`() {
        // 被 pin：CrossPageHighlightState.kt:83 Merged；:99 HasGap；:112 Rejected
        val fragment = HighlightPageFragment(page = 1, start = 0, end = 1, text = "甲")
        val states: List<CrossPageHighlightState> = listOf(
            CrossPageHighlightState.Merged("甲", 1, 1, 1, listOf(fragment)),
            CrossPageHighlightState.HasGap(listOf(2), listOf(fragment), 1, 3),
            CrossPageHighlightState.Rejected(CrossPageRejectReason.EMPTY_FRAGMENTS, "片段集为空"),
        )

        val labels = states.map { state ->
            when (state) {
                is CrossPageHighlightState.Merged -> "Merged"
                is CrossPageHighlightState.HasGap -> "HasGap"
                is CrossPageHighlightState.Rejected -> "Rejected"
            }
        }
        assertEquals(listOf("Merged", "HasGap", "Rejected"), labels)
    }

    // ---------- 同页多片：重复页码取最小页 ----------

    @Test
    fun `duplicate page reports smallest duplicated page`() {
        // 被 pin：CrossPageHighlightMerger.kt:130 duplicatePage 按页码升序取首个重复页码；
        // 第 2 页与第 5 页均重复时明细落第 2 页，不依赖输入遍历次序
        val fragments = listOf(
            frag(page = 5, text = "上五"),
            frag(page = 2, text = "上二"),
            frag(page = 2, text = "下二"),
            frag(page = 5, text = "下五"),
        )

        val result = CrossPageHighlightMerger.merge(fragments)

        assertTrue(result is CrossPageHighlightState.Rejected)
        val rejected = result as CrossPageHighlightState.Rejected
        assertEquals(CrossPageRejectReason.DUPLICATE_PAGE, rejected.reason)
        assertTrue(rejected.detail.contains("2"))
    }

    // ---------- 段内偏移边界 ----------

    @Test
    fun `zero width in segment offset passes offset validation`() {
        // 被 pin：CrossPageHighlightMerger.kt:68 偏移非法条件为 start < 0 || end < 0 || end < start；
        // start == end 的零宽区间不满足任一条件，放行进入后续核对
        val result = CrossPageHighlightMerger.merge(
            listOf(HighlightPageFragment(page = 1, start = 3, end = 3, text = "零宽")),
        )

        assertTrue(result is CrossPageHighlightState.Merged)
        assertEquals("零宽", (result as CrossPageHighlightState.Merged).mergedText)
    }

    // ---------- 收紧后自定义上限 ----------

    @Test
    fun `tighter custom fragment limit rejects below default`() {
        // 被 pin：CrossPageHighlightMerger.kt:75 fragmentLimit 为入参；调用方收紧到 2 时，
        // 3 条连续片段即超自定义上限整批拒绝，不截断后段
        val fragments = (1..3).map { frag(page = it, text = "页$it") }

        val result = CrossPageHighlightMerger.merge(fragments, fragmentLimit = 2)

        assertTrue(result is CrossPageHighlightState.Rejected)
        val rejected = result as CrossPageHighlightState.Rejected
        assertEquals(CrossPageRejectReason.FRAGMENT_OVER_LIMIT, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    // ---------- 常量现状 ----------

    @Test
    fun `limits pin fragment count and page span both twenty`() {
        // 被 pin：CrossPageHighlightState.kt:16 MAX_FRAGMENT_COUNT = 20；:22 MAX_PAGE_SPAN = 20
        // （兜底：规格未单列；沿用既有实现，不新增口径）
        assertEquals(20, CrossPageHighlightLimits.MAX_FRAGMENT_COUNT)
        assertEquals(20, CrossPageHighlightLimits.MAX_PAGE_SPAN)
    }

    // ---------- 夹具 ----------

    /** 构造一页片段：起止偏移默认按文本长度取整段，页码为入参。 */
    private fun frag(page: Int, start: Int = 0, end: Int? = null, text: String) =
        HighlightPageFragment(page = page, start = start, end = end ?: text.length, text = text)
}
