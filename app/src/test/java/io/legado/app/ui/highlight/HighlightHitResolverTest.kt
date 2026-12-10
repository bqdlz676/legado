package io.legado.app.ui.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 跨章高亮区间检索命中状态机单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：大小写不敏感命中、同起止重叠去重取高档、不同起止保留、非法区间拒绝（倒置 / 负偏移 /
 * 越上界）、上限截断与截断计数、上下条定位与首尾不越界、空查询 / 纯空白不检索、超长拒绝、
 * 无命中、幂等、单命中、跨章排序、片段摘要回传、事件归约（下一条 / 上一条 / 清空）；
 * 断言落到具体章节、偏移、档位、计数与拒绝原因。
 */
class HighlightHitResolverTest {

    // ---------- 匹配主路径 ----------

    @Test
    fun `case insensitive match hits upper mixed and lower case text`() {
        val sources = listOf(
            source(
                0,
                "Foo BAR foo",
                span(0, 3, HighlightMark.KEY_POINT),
                span(4, 7, HighlightMark.SECONDARY),
                span(8, 11, HighlightMark.GOLD_MARK),
            )
        )

        val state = HighlightHitResolver.search("foo", sources)

        assertTrue(state is HighlightHitState.HitsFound)
        val found = state as HighlightHitState.HitsFound
        assertEquals(2, found.totalCount)
        assertEquals(0, found.hits[0].start)
        assertEquals(8, found.hits[1].start)
    }

    @Test
    fun `single matching hit returns one found entry`() {
        val sources = listOf(source(0, "重点句子在这里", span(2, 4, HighlightMark.COPPER_TAG)))

        val state = HighlightHitResolver.search("句子", sources)

        assertTrue(state is HighlightHitState.HitsFound)
        val found = state as HighlightHitState.HitsFound
        assertEquals(1, found.totalCount)
        val hit = found.hits[0]
        assertEquals(0, hit.chapterIndex)
        assertEquals(2, hit.start)
        assertEquals(4, hit.end)
        assertEquals(HighlightMark.COPPER_TAG, hit.mark)
    }

    @Test
    fun `snippet summary wraps hit with surrounding context`() {
        val text = "甲".repeat(10) + "十一" + "乙".repeat(18)
        val sources = listOf(source(0, text, span(10, 12, HighlightMark.LIGHT_NOTE)))

        val state = HighlightHitResolver.search("十一", sources)

        assertTrue(state is HighlightHitState.HitsFound)
        val snippet = (state as HighlightHitState.HitsFound).hits[0].snippet
        assertTrue(snippet.contains("十一"))
        assertEquals(24, snippet.length)
    }

    // ---------- 重叠去重 ----------

    @Test
    fun `same start end duplicate keeps higher priority mark`() {
        val sources = listOf(
            source(
                0,
                "核心句核心句",
                span(0, 4, HighlightMark.SECONDARY),
                span(0, 4, HighlightMark.KEY_POINT),
            )
        )

        val state = HighlightHitResolver.search("核心", sources)

        assertTrue(state is HighlightHitState.HitsFound)
        val found = state as HighlightHitState.HitsFound
        assertEquals(1, found.totalCount)
        assertEquals(HighlightMark.KEY_POINT, found.hits[0].mark)
    }

    @Test
    fun `different overlapping spans are both kept`() {
        val sources = listOf(
            source(
                0,
                "长短句长短句",
                span(0, 3, HighlightMark.SECONDARY),
                span(2, 5, HighlightMark.GOLD_MARK),
            )
        )

        val state = HighlightHitResolver.search("句", sources)

        assertTrue(state is HighlightHitState.HitsFound)
        val found = state as HighlightHitState.HitsFound
        assertEquals(2, found.totalCount)
    }

    @Test
    fun `dedup collapses same span duplicates into one counted entry`() {
        val sources = listOf(
            source(
                0,
                "重复区间重复区间",
                span(0, 4, HighlightMark.LIGHT_NOTE),
                span(0, 4, HighlightMark.COPPER_TAG),
                span(0, 4, HighlightMark.SECONDARY),
            )
        )

        val state = HighlightHitResolver.search("重复", sources)

        assertTrue(state is HighlightHitState.HitsFound)
        val found = state as HighlightHitState.HitsFound
        assertEquals(1, found.totalCount)
        // 优先级：COPPER_TAG(3) > SECONDARY(2) > LIGHT_NOTE(1)，同起止取古铜标签。
        // 口径同成对提交分支 wip/b-c2-syserr-1203（生产 HighlightMark 档位序 + 本用例一致）。
        assertEquals(HighlightMark.COPPER_TAG, found.hits[0].mark)
    }

    // ---------- 非法区间拒绝 ----------

    @Test
    fun `inverted range start at least end is rejected`() {
        val sources = listOf(source(0, "正文正文", span(5, 3, HighlightMark.KEY_POINT)))

        val state = HighlightHitResolver.search("正文", sources)

        assertTrue(state is HighlightHitState.Rejected)
        val rejected = state as HighlightHitState.Rejected
        assertEquals(HighlightHitRejectReason.INVALID_RANGE, rejected.reason)
        assertTrue(rejected.detail.contains("起 5 ≥ 止 3"))
    }

    @Test
    fun `negative offset span is rejected`() {
        val sources = listOf(source(0, "正文正文", span(-1, 2, HighlightMark.KEY_POINT)))

        val state = HighlightHitResolver.search("正文", sources)

        assertTrue(state is HighlightHitState.Rejected)
        assertEquals(
            HighlightHitRejectReason.INVALID_RANGE,
            (state as HighlightHitState.Rejected).reason
        )
    }

    @Test
    fun `end beyond chapter text length is rejected`() {
        val sources = listOf(source(0, "短", span(0, 5, HighlightMark.KEY_POINT)))

        val state = HighlightHitResolver.search("短", sources)

        assertTrue(state is HighlightHitState.Rejected)
        val rejected = state as HighlightHitState.Rejected
        assertEquals(HighlightHitRejectReason.INVALID_RANGE, rejected.reason)
        assertTrue(rejected.detail.contains("超出正文长度 1"))
    }

    // ---------- 截断与无命中 ----------

    @Test
    fun `hits over limit are capped with kept and truncated counts`() {
        val text = "甲".repeat(HighlightHitResolver.MAX_HITS + 1)
        val spans = (0..HighlightHitResolver.MAX_HITS).map { span(it, it + 1, HighlightMark.LIGHT_NOTE) }
        val sources = listOf(source(0, text, *spans.toTypedArray()))

        val state = HighlightHitResolver.search("甲", sources)

        assertTrue(state is HighlightHitState.Capped)
        val capped = state as HighlightHitState.Capped
        assertEquals(HighlightHitResolver.MAX_HITS, capped.limit)
        assertEquals(HighlightHitResolver.MAX_HITS, capped.acceptedCount)
        assertEquals(HighlightHitResolver.MAX_HITS, capped.hits.size)
        assertEquals(1, capped.truncatedCount)
        assertEquals(0, capped.currentIndex)
    }

    @Test
    fun `query with no matching span reaches no hits state`() {
        val sources = listOf(source(0, "完全不同的内容", span(0, 4, HighlightMark.KEY_POINT)))

        val state = HighlightHitResolver.search("缺席", sources)

        assertTrue(state is HighlightHitState.NoHits)
    }

    // ---------- 空查询与超长 ----------

    @Test
    fun `empty query reaches empty query state without search`() {
        val sources = listOf(source(0, "正文", span(0, 2, HighlightMark.KEY_POINT)))

        val state = HighlightHitResolver.search("", sources)

        assertTrue(state is HighlightHitState.EmptyQuery)
    }

    @Test
    fun `whitespace only query reaches empty query state`() {
        val state = HighlightHitResolver.search("   ", emptyList())

        assertTrue(state is HighlightHitState.EmptyQuery)
    }

    @Test
    fun `query over max length is rejected before matching`() {
        val longQuery = "甲".repeat(HighlightHitResolver.MAX_QUERY_LENGTH + 1)
        val sources = listOf(source(0, "正文", span(0, 2, HighlightMark.KEY_POINT)))

        val state = HighlightHitResolver.search(longQuery, sources)

        assertTrue(state is HighlightHitState.Rejected)
        val rejected = state as HighlightHitState.Rejected
        assertEquals(HighlightHitRejectReason.QUERY_TOO_LONG, rejected.reason)
        assertTrue(rejected.detail.contains(HighlightHitResolver.MAX_QUERY_LENGTH.toString()))
    }

    // ---------- 排序 ----------

    @Test
    fun `cross chapter sort orders chapter asc then offset asc`() {
        val sources = listOf(
            source(1, "章节乙章节", span(0, 2, HighlightMark.KEY_POINT)),
            source(
                0,
                "甲章节甲乙章节",
                span(5, 7, HighlightMark.GOLD_MARK),
                span(1, 3, HighlightMark.SECONDARY),
            ),
        )

        val state = HighlightHitResolver.search("章节", sources)

        assertTrue(state is HighlightHitState.HitsFound)
        val found = state as HighlightHitState.HitsFound
        assertEquals(3, found.totalCount)
        assertEquals(0, found.hits[0].chapterIndex)
        assertEquals(1, found.hits[0].start)
        assertEquals(0, found.hits[1].chapterIndex)
        assertEquals(5, found.hits[1].start)
        assertEquals(1, found.hits[2].chapterIndex)
        assertEquals(0, found.hits[2].start)
    }

    // ---------- 定位不越界 ----------

    @Test
    fun `next moves current index forward`() {
        val state = foundState()

        val afterNext = HighlightHitResolver.next(state)

        assertTrue(afterNext is HighlightHitState.HitsFound)
        assertEquals(1, (afterNext as HighlightHitState.HitsFound).currentIndex)
    }

    @Test
    fun `previous moves current index backward`() {
        val started = HighlightHitResolver.next(foundState())

        val afterPrevious = HighlightHitResolver.previous(started)

        assertTrue(afterPrevious is HighlightHitState.HitsFound)
        assertEquals(0, (afterPrevious as HighlightHitState.HitsFound).currentIndex)
    }

    @Test
    fun `next at last hit stays at last without out of bounds`() {
        val state = HighlightHitResolver.next(HighlightHitResolver.next(foundState()))

        assertTrue(state is HighlightHitState.HitsFound)
        val found = state as HighlightHitState.HitsFound
        assertEquals(found.hits.lastIndex, found.currentIndex)
    }

    @Test
    fun `previous at first hit stays at first without out of bounds`() {
        val state = HighlightHitResolver.previous(foundState())

        assertTrue(state is HighlightHitState.HitsFound)
        assertEquals(0, (state as HighlightHitState.HitsFound).currentIndex)
    }

    // ---------- 幂等与事件归约 ----------

    @Test
    fun `repeated search of same input yields identical hits`() {
        val sources = listOf(
            source(0, "相同输入相同输入", span(0, 4, HighlightMark.KEY_POINT)),
            source(1, "另一章另一章", span(2, 4, HighlightMark.GOLD_MARK)),
        )

        val first = HighlightHitResolver.search("输入", sources)
        val second = HighlightHitResolver.search("输入", sources)

        assertTrue(first is HighlightHitState.HitsFound)
        assertTrue(second is HighlightHitState.HitsFound)
        assertEquals(
            (first as HighlightHitState.HitsFound).hits,
            (second as HighlightHitState.HitsFound).hits
        )
    }

    @Test
    fun `reduce cleared event returns empty query`() {
        val state = HighlightHitResolver.reduce(
            HighlightHitEvent.Cleared,
            foundState(),
            emptyList(),
        )

        assertTrue(state is HighlightHitState.EmptyQuery)
    }

    @Test
    fun `reduce move next and previous events navigate within found hits`() {
        val sources = listOf(source(0, "一二三一二三", span(0, 1, HighlightMark.KEY_POINT), span(3, 4, HighlightMark.GOLD_MARK)))
        val initial = HighlightHitResolver.search("一", sources)

        val movedNext = HighlightHitResolver.reduce(HighlightHitEvent.MoveNext, initial, sources)
        val movedBack = HighlightHitResolver.reduce(HighlightHitEvent.MovePrevious, movedNext, sources)

        assertTrue(movedNext is HighlightHitState.HitsFound)
        assertEquals(1, (movedNext as HighlightHitState.HitsFound).currentIndex)
        assertTrue(movedBack is HighlightHitState.HitsFound)
        assertEquals(0, (movedBack as HighlightHitState.HitsFound).currentIndex)
    }

    @Test
    fun `query entered event routes through search with reject reason`() {
        val sources = listOf(source(0, "正文", span(0, 2, HighlightMark.KEY_POINT)))

        val state = HighlightHitResolver.reduce(
            HighlightHitEvent.QueryEntered(""),
            HighlightHitState.Searching,
            sources,
        )

        assertTrue(state is HighlightHitState.EmptyQuery)
    }

    private fun foundState(): HighlightHitState.HitsFound {
        val sources = listOf(
            source(
                0,
                "甲乙丙甲乙丙",
                span(0, 1, HighlightMark.KEY_POINT),
                span(3, 4, HighlightMark.GOLD_MARK),
            )
        )
        val state = HighlightHitResolver.search("甲", sources)
        assertTrue(state is HighlightHitState.HitsFound)
        return state as HighlightHitState.HitsFound
    }

    private fun source(
        chapterIndex: Int,
        text: String,
        vararg spans: HighlightSpanCandidate,
    ): HighlightHitSource = HighlightHitSource(chapterIndex, text, spans.toList())

    private fun span(start: Int, end: Int, mark: HighlightMark): HighlightSpanCandidate =
        HighlightSpanCandidate(start, end, mark)
}
