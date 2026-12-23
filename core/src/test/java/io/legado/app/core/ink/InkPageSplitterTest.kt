package io.legado.app.core.ink

import io.legado.app.core.ink.InkContinuationConfig
import io.legado.app.core.ink.InkContinuationPoint
import io.legado.app.core.ink.InkContinuationStroke
import io.legado.app.core.ink.InkPageBounds
import io.legado.app.core.ink.ContinuationRejectReason
import io.legado.app.core.ink.ContinuationState
import io.legado.app.core.ink.InkPageSplitter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkPageSplitter] 页底截断（跨页切段）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径（`InkPageSplitter.kt` / `InkPageContinuationState.kt`）：
 * 部分越界切成本页段与下一页段，两段在插值端点处相接；本页段末点与下一页段首点为同一
 * 插值端点；起笔点归本页段，越界点归下一页段；尾段点数不足最小段点数时整笔并入本页保留；
 * 起笔即越界落越界拒绝、不成段；全在页内整笔保留且点序不变；空序列 / 非有限坐标 / 页高非法 /
 * 页顶负值各落对应拒绝分支。坐标断言一律带 delta，不只断分支名。
 */
class InkPageSplitterTest {

    /** 坐标比对容差：插值 Float 算术允许的误差带。 */
    private val delta = 1e-4f

    /** 夹具：页高 100、页顶偏移 0，页底 boundaryY = 100。 */
    private val bounds = InkPageBounds(pageHeight = 100f, pageTopOffset = 0f)

    private fun stroke(id: String, vararg points: InkContinuationPoint) =
        InkContinuationStroke(id = id, points = points.toList())

    private fun pt(x: Float, y: Float) = InkContinuationPoint(x = x, y = y)

    /** 取切分态快照；非 [ContinuationState.Split] 时断言失败。 */
    private fun requireSplit(state: ContinuationState): ContinuationState.Split {
        assertTrue("应为 Split 已切分态，实际 $state", state is ContinuationState.Split)
        return state as ContinuationState.Split
    }

    @Test
    fun `部分越界切成两段 本页段收下起笔 下页段接插值端点`() {
        val result = InkPageSplitter.split(
            stroke(
                "s1",
                pt(0f, 0f),
                pt(0f, 50f),
                pt(0f, 150f),
                pt(0f, 200f),
            ),
            bounds,
        )

        val split = requireSplit(result)
        // 来源笔 id 原样回带；续画标记恒 true；越界原始点数 2（不含插值端点）。
        assertEquals("s1", split.originalStrokeId)
        assertTrue(split.continuation)
        assertEquals(2, split.overflowCount)

        // 起笔点归属本页段；本页段末点为页底插值端点。
        assertEquals(0f, split.currentPagePoints.first().x, delta)
        assertEquals(0f, split.currentPagePoints.first().y, delta)
        val cut = split.currentPagePoints.last()
        assertEquals(100f, cut.y, delta)

        // 下一页段首点为同一插值端点，末点为最后一个原始越界点。
        assertEquals(cut, split.nextPagePoints.first())
        assertEquals(200f, split.nextPagePoints.last().y, delta)
        assertEquals(3, split.currentPageCount)
        assertEquals(3, split.nextPageCount)
    }

    @Test
    fun `切点按页内点与越界点线性插值 页底 y 取边界值`() {
        val result = InkPageSplitter.split(
            stroke(
                "s2",
                pt(10f, 50f),
                pt(30f, 150f),
                pt(50f, 180f),
            ),
            bounds,
        )

        val split = requireSplit(result)
        val cut = split.currentPagePoints.last()
        // t = (100 - 50) / (150 - 50) = 0.5；x = 10 + 0.5 × (30 - 10) = 20；y = 100。
        assertEquals(20f, cut.x, delta)
        assertEquals(100f, cut.y, delta)
        assertEquals(cut, split.nextPagePoints.first())
        assertEquals(180f, split.nextPagePoints.last().y, delta)
    }

    @Test
    fun `尾段越界点数不足最小段 整笔并入本页保留`() {
        val result = InkPageSplitter.split(
            stroke(
                "s3",
                pt(0f, 0f),
                pt(0f, 50f),
                pt(0f, 150f),
            ),
            bounds,
        )

        // 越界原始点数 1 < minSegmentPoints(默认 2)：不单独成段，原笔整笔保留在本页。
        assertTrue("应为 OnPage 未越界态，实际 $result", result is ContinuationState.OnPage)
        val onPage = result as ContinuationState.OnPage
        assertEquals("s3", onPage.strokeId)
        assertEquals(3, onPage.points.size)
        assertEquals(150f, onPage.points.last().y, delta)
    }

    @Test
    fun `起笔即在页界之外 落越界拒绝 不成段`() {
        val result = InkPageSplitter.split(
            stroke(
                "s4",
                pt(0f, 150f),
                pt(0f, 200f),
            ),
            bounds,
        )

        assertTrue("应为 OverflowRejected 越界拒绝态，实际 $result",
            result is ContinuationState.OverflowRejected)
        val rejected = result as ContinuationState.OverflowRejected
        assertEquals("s4", rejected.strokeId)
        assertEquals(2, rejected.overflowCount)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `全部落点在页内 整笔保留点序不变`() {
        val result = InkPageSplitter.split(
            stroke(
                "s5",
                pt(0f, 0f),
                pt(0f, 50f),
                pt(0f, 99f),
            ),
            bounds,
        )

        assertTrue("应为 OnPage 未越界态，实际 $result", result is ContinuationState.OnPage)
        val onPage = result as ContinuationState.OnPage
        assertEquals("s5", onPage.strokeId)
        assertEquals(listOf(pt(0f, 0f), pt(0f, 50f), pt(0f, 99f)), onPage.points)
    }

    @Test
    fun `空点序列拒绝为空笔迹`() {
        val result = InkPageSplitter.split(stroke("s6"), bounds)
        assertTrue("应为 Rejected 拒绝态，实际 $result", result is ContinuationState.Rejected)
        val rejected = result as ContinuationState.Rejected
        assertEquals(ContinuationRejectReason.EMPTY_STROKE, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `非有限坐标拒绝为坐标非法`() {
        val result = InkPageSplitter.split(
            stroke("s7", pt(0f, 0f), pt(0f, Float.NaN)),
            bounds,
        )
        assertTrue("应为 Rejected 拒绝态，实际 $result", result is ContinuationState.Rejected)
        val rejected = result as ContinuationState.Rejected
        assertEquals(ContinuationRejectReason.NON_FINITE_COORD, rejected.reason)
        assertTrue(rejected.detail.isNotBlank())
    }

    @Test
    fun `页高非正拒绝为页高非法`() {
        val badBounds = InkPageBounds(pageHeight = 0f, pageTopOffset = 0f)
        val result = InkPageSplitter.split(stroke("s8", pt(0f, 0f)), badBounds)
        assertTrue("应为 Rejected 拒绝态，实际 $result", result is ContinuationState.Rejected)
        val rejected = result as ContinuationState.Rejected
        assertEquals(ContinuationRejectReason.PAGE_HEIGHT_INVALID, rejected.reason)
    }

    @Test
    fun `页顶偏移为负拒绝为页顶非法`() {
        val badBounds = InkPageBounds(pageHeight = 100f, pageTopOffset = -1f)
        val result = InkPageSplitter.split(stroke("s9", pt(0f, 0f)), badBounds)
        assertTrue("应为 Rejected 拒绝态，实际 $result", result is ContinuationState.Rejected)
        val rejected = result as ContinuationState.Rejected
        assertEquals(ContinuationRejectReason.PAGE_TOP_INVALID, rejected.reason)
    }

    @Test
    fun `默认配置越界容差为零 最小段点数为二`() {
        assertEquals(0f, InkContinuationConfig.Default.overflowTolerance, delta)
        assertEquals(2, InkContinuationConfig.Default.minSegmentPoints)
    }
}
