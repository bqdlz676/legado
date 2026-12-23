package io.legado.app.core.annotate

import io.legado.app.core.annotate.AnnotationAnchor.TextRange
import io.legado.app.core.annotate.AnnotationPlacementState.ChapterScope
import io.legado.app.core.annotate.AnnotationPlacementState.PageScope
import io.legado.app.core.annotate.AnnotationPlacementState.PlacementOutcome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AnnotationPlacer] 批注落点归属（章 / 页 / 偏移三元锚点 + 同页 / 跨页 / 同章 / 跨章）单测，
 * 纯 JVM，只用 org.junit。
 *
 * 断言回源生产件 KDoc 口径：区间闸 / 分页拓扑闸 / 落页 / 页域章域封闭结论；数据不足给原因、
 * 不猜页落点。每条用例标注「改坏哪条生产规则会让它红」。
 */
class AnnotationPlacerTest {

    /** 夹具分页窗口：页 0 [0,10)、页 1 [10,20)、页 2 [20,30)，半开不重叠。 */
    private fun threePages(): List<AnnotationPlacementState.PageWindow> = listOf(
        AnnotationPlacementState.PageWindow(pageIndex = 0, startOffset = 0, endExclusive = 10),
        AnnotationPlacementState.PageWindow(pageIndex = 1, startOffset = 10, endExclusive = 20),
        AnnotationPlacementState.PageWindow(pageIndex = 2, startOffset = 20, endExclusive = 30),
    )

    @Test
    fun `同章同页批注钉入单页归属`() {
        // 红点：同页被判成跨页，或页号 / 标签算错，scope 与 label 断言会红。
        val outcome = AnnotationPlacer.place(chapterIndex = 0, range = TextRange(3, 7), pages = threePages())
        val placed = outcome as PlacementOutcome.Placed
        val scope = placed.placement.pageScope as PageScope.SamePage
        assertEquals(0, scope.pageIndex)
        assertEquals("第 1 页批注", placed.placement.pageLabel)
        assertTrue(placed.placement.chapterScope is ChapterScope.SameChapter)
    }

    @Test
    fun `同章跨页批注记跨页跨度与页位标签`() {
        // 红点：跨页被判成同页，或首尾页序 / 跨页标签取反，scope 字段与 label 断言会红。
        val outcome = AnnotationPlacer.place(chapterIndex = 0, range = TextRange(8, 13), pages = threePages())
        val placed = outcome as PlacementOutcome.Placed
        val scope = placed.placement.pageScope as PageScope.CrossPage
        assertEquals(0, scope.startPage)
        assertEquals(1, scope.endPage)
        assertEquals("第 1–2 页批注", placed.placement.pageLabel)
    }

    @Test
    fun `区间倒置落数据不足不猜落点`() {
        // 红点：倒挂区间被勉强落页，或结论不是 InsufficientData，类型 / 原因断言会红。
        val outcome = AnnotationPlacer.place(chapterIndex = 0, range = TextRange(9, 4), pages = threePages())
        val insufficient = outcome as PlacementOutcome.InsufficientData
        assertTrue(insufficient.reason.contains("区间"))
    }

    @Test
    fun `分页表为空落数据不足`() {
        // 红点：空分页表被默认落到第 0 页，结论类型断言会红。
        val outcome = AnnotationPlacer.place(chapterIndex = 0, range = TextRange(0, 3), pages = emptyList())
        assertTrue(outcome is PlacementOutcome.InsufficientData)
    }

    @Test
    fun `偏移落不进任何窗口落数据不足`() {
        // 红点：越界偏移被夹到末页兜底，结论类型断言会红。
        val outcome = AnnotationPlacer.place(chapterIndex = 0, range = TextRange(28, 35), pages = threePages())
        val insufficient = outcome as PlacementOutcome.InsufficientData
        assertTrue(insufficient.reason.contains("偏移"))
    }

    @Test
    fun `分页窗口倒挂拒入`() {
        // 红点：止端 ≤ 起端的窗口被当成合法拓扑，结论类型断言会红。
        val bad = listOf(
            AnnotationPlacementState.PageWindow(pageIndex = 0, startOffset = 10, endExclusive = 4),
        )
        val outcome = AnnotationPlacer.place(chapterIndex = 0, range = TextRange(0, 3), pages = bad)
        assertTrue(outcome is PlacementOutcome.InsufficientData)
    }

    @Test
    fun `分页窗口重叠拒入`() {
        // 红点：互相重叠的窗口被放行落页，结论类型断言会红。
        val bad = listOf(
            AnnotationPlacementState.PageWindow(pageIndex = 0, startOffset = 0, endExclusive = 12),
            AnnotationPlacementState.PageWindow(pageIndex = 1, startOffset = 8, endExclusive = 20),
        )
        val outcome = AnnotationPlacer.place(chapterIndex = 0, range = TextRange(0, 3), pages = bad)
        assertTrue(outcome is PlacementOutcome.InsufficientData)
    }

    @Test
    fun `负章节序号落数据不足`() {
        // 红点：负章号被当作第 0 章落定，结论类型断言会红。
        val outcome = AnnotationPlacer.place(chapterIndex = -1, range = TextRange(0, 3), pages = threePages())
        assertTrue(outcome is PlacementOutcome.InsufficientData)
    }

    @Test
    fun `章域分类同章与跨章`() {
        // 红点：同章被判跨章，或跨章两端不按章序升序，scope 类型 / 字段断言会红。
        val same = AnnotationPlacer.classifyChapter(2, 2)
        assertTrue(same is ChapterScope.SameChapter)

        val cross = AnnotationPlacer.classifyChapter(4, 1)
        val crossChapter = cross as ChapterScope.CrossChapter
        assertEquals(1, crossChapter.fromChapter)
        assertEquals(4, crossChapter.toChapter)
    }
}
