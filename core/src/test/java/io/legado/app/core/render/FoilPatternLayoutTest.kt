package io.legado.app.core.render

import io.legado.app.core.compute.RectCells
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * 封面烫金纹样几何排布内核单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：回纹四边成框、四角有转接 L 角；万字环按周长等分、首尾闭合不重叠；
 * 云纹出圆弧图元；题签占位压入的图元挖空避让；线宽随封面尺寸缩放且有最小下限；
 * 题签占满 / 尺寸 0 / 等分数 0 / 线宽越界 / 图元超上限各有独立边界态；同输入两次排布逐位相等。
 */
class FoilPatternLayoutTest {

    private companion object {
        /** 容差：格坐标浮点比对口径，与几何内核同精度。 */
        const val EPS: Float = 1e-4f
    }

    private fun request(
        width: Float = 24f,
        height: Float = 32f,
        margin: Float = 2f,
        pattern: FoilPatternKind = FoilPatternKind.HUIWEN_BORDER,
        divisions: Int = FoilPatternLayout.DEFAULT_DIVISIONS,
        minLineWidth: Float = FoilPatternLayout.MIN_LINE_WIDTH_CELLS,
        placeholders: List<RectCells> = emptyList(),
    ) = FoilPatternRequest(
        frame = FoilCoverFrame(width, height, margin),
        signPlaceholders = placeholders,
        pattern = pattern,
        divisions = divisions,
        minLineWidthCells = minLineWidth,
    )

    private fun requireLaid(outcome: FoilPatternOutcome): FoilPatternOutcome.Laid {
        assertTrue("应正常安放，实得 $outcome", outcome is FoilPatternOutcome.Laid)
        return outcome as FoilPatternOutcome.Laid
    }

    private fun segments(primitives: List<FoilPrimitive>): List<FoilPrimitive.Segment> =
        primitives.filterIsInstance<FoilPrimitive.Segment>()

    private fun arcs(primitives: List<FoilPrimitive>): List<FoilPrimitive.Arc> =
        primitives.filterIsInstance<FoilPrimitive.Arc>()

    /** 线段外接盒（格坐标），避让比对用，与内核同一口径。 */
    private fun segmentBbox(seg: FoilPrimitive.Segment) = RectCells(
        minOf(seg.x1, seg.x2),
        minOf(seg.y1, seg.y2),
        abs(seg.x2 - seg.x1),
        abs(seg.y2 - seg.y1),
    )

    @Test
    fun `huiwen border draws all four sides`() {
        // 回纹外框：顶边 y 贴上内缘、底边 y 贴下内缘、左边 x 贴左内缘、右边 x 贴右内缘。
        val laid = requireLaid(FoilPatternLayout.plan(request()))
        val x0 = 2f
        val y0 = 2f
        val x1 = 22f
        val y1 = 30f
        val segs = segments(laid.primitives)
        assertTrue("顶边线段存在", segs.any { abs(it.y1 - y0) < EPS && abs(it.y2 - y0) < EPS })
        assertTrue("底边线段存在", segs.any { abs(it.y1 - y1) < EPS && abs(it.y2 - y1) < EPS })
        assertTrue("左边线段存在", segs.any { abs(it.x1 - x0) < EPS && abs(it.x2 - x0) < EPS })
        assertTrue("右边线段存在", segs.any { abs(it.x1 - x1) < EPS && abs(it.x2 - x1) < EPS })
    }

    @Test
    fun `wanzi continuous divides perimeter into equal tiles`() {
        // 万字环：N 等分对应 2N 段折肘；段数与等分数严格对应，不多不少。
        val divisions = 8
        val laid = requireLaid(
            FoilPatternLayout.plan(request(pattern = FoilPatternKind.WANZI_CONTINUOUS, divisions = divisions)),
        )
        assertEquals("折肘段数 = 2 × 等分数", divisions * 2, segments(laid.primitives).size)
        assertEquals("云头圆弧数应为 0", 0, arcs(laid.primitives).size)
    }

    @Test
    fun `wanzi loop closes head to tail without overlap`() {
        // 首尾闭合：第 0 段起点与末段终点同为周长起点；等分弧长不越界、不重叠。
        val divisions = 10
        val laid = requireLaid(
            FoilPatternLayout.plan(request(pattern = FoilPatternKind.WANZI_CONTINUOUS, divisions = divisions)),
        )
        val segs = segments(laid.primitives)
        val first = segs.first()
        val last = segs.last()
        assertTrue(
            "首段起点与末段终点闭合：(${first.x1}, ${first.y1}) vs (${last.x2}, ${last.y2})",
            abs(first.x1 - last.x2) < EPS && abs(first.y1 - last.y2) < EPS,
        )
    }

    @Test
    fun `chanzhi cloud emits arc primitives`() {
        // 缠枝云纹：每朵云头一道圆弧，另配牵枝线段；圆弧数等于等分数。
        val divisions = 6
        val laid = requireLaid(
            FoilPatternLayout.plan(request(pattern = FoilPatternKind.CHANZHI_CLOUD, divisions = divisions)),
        )
        assertEquals("云头圆弧数 = 等分数", divisions, arcs(laid.primitives).size)
        assertTrue("牵枝线段存在", segments(laid.primitives).size >= divisions)
    }

    @Test
    fun `sign placeholder cuts primitives inside it`() {
        // 题签压顶边一带：挖空后保留图元外接盒无一与占位矩形相交。
        val placeholder = RectCells(2f, 2f, 20f, 3f)
        val laid = requireLaid(
            FoilPatternLayout.plan(request(placeholders = listOf(placeholder))),
        )
        val kept = laid.primitives
        assertTrue("避让后仍有其余图元", kept.isNotEmpty())
        kept.filterIsInstance<FoilPrimitive.Segment>().forEach { seg ->
            assertTrue(
                "线段未压入题签占位：$seg",
                !placeholder.intersects(segmentBbox(seg)),
            )
        }
        kept.filterIsInstance<FoilPrimitive.Arc>().forEach { arc ->
            val bbox = RectCells(arc.cx - arc.radius, arc.cy - arc.radius, arc.radius * 2f, arc.radius * 2f)
            assertTrue("圆弧未压入题签占位", !placeholder.intersects(bbox))
        }
    }

    @Test
    fun `line width scales with cover size`() {
        // 线宽随较短边比例缩放：大封面基准线宽明显大于小封面（均高于最小下限）。
        val small = requireLaid(
            FoilPatternLayout.plan(request(width = 20f, height = 24f, minLineWidth = 0.01f)),
        )
        val large = requireLaid(
            FoilPatternLayout.plan(request(width = 40f, height = 48f, minLineWidth = 0.01f)),
        )
        assertTrue(
            "大封面线宽 ${large.area.lineWidthCells} 应大于小封面 ${small.area.lineWidthCells}",
            large.area.lineWidthCells > small.area.lineWidthCells,
        )
    }

    @Test
    fun `line width has minimum visible floor`() {
        // 小封面基准线宽低于下限：抬到最小可视线宽，不放出不可见细线。
        val laid = requireLaid(
            FoilPatternLayout.plan(request(width = 4f, height = 4f, margin = 1f)),
        )
        assertTrue(
            "线宽不低于最小下限 ${FoilPatternLayout.MIN_LINE_WIDTH_CELLS}，实得 ${laid.area.lineWidthCells}",
            laid.area.lineWidthCells >= FoilPatternLayout.MIN_LINE_WIDTH_CELLS - EPS,
        )
    }

    @Test
    fun `sign occupying whole area is skipped`() {
        // 题签占位覆盖内版心 ≥ 95%：纹样无落格空间，走 Skipped 而非压线硬排。
        val placeholder = RectCells(2f, 2f, 20f, 28f)
        val outcome = FoilPatternLayout.plan(request(placeholders = listOf(placeholder)))
        assertTrue("应跳过排布，实得 $outcome", outcome is FoilPatternOutcome.Skipped)
    }

    @Test
    fun `cover size zero is rejected`() {
        // 封面宽 ≤ 0：无合法尺度，走数据不足分支，不按 0 宽兜底。
        val outcome = FoilPatternLayout.plan(request(width = 0f, height = 32f))
        assertTrue("应数据不足，实得 $outcome", outcome is FoilPatternOutcome.InsufficientData)
    }

    @Test
    fun `division count zero is rejected for continuous pattern`() {
        // 万字环等分数 0：构不成连续序列，走数据不足分支，不静默按单点兜底。
        val outcome = FoilPatternLayout.plan(
            request(pattern = FoilPatternKind.WANZI_CONTINUOUS, divisions = 0),
        )
        assertTrue("应数据不足，实得 $outcome", outcome is FoilPatternOutcome.InsufficientData)
    }

    @Test
    fun `primitive cap triggers reduced outcome`() {
        // 等分数拉满：折肘图元超上限，裁剪到 MAX_PRIMITIVES 并回传 Reduced 与原因。
        val outcome = FoilPatternLayout.plan(
            request(pattern = FoilPatternKind.WANZI_CONTINUOUS, divisions = 300),
        )
        assertTrue("应裁剪为 Reduced，实得 $outcome", outcome is FoilPatternOutcome.Reduced)
        val reduced = outcome as FoilPatternOutcome.Reduced
        assertEquals("裁剪后图元数 = 上限", FoilPatternLayout.MAX_PRIMITIVES, reduced.primitives.size)
        assertTrue("裁剪原因非空", reduced.reason.isNotEmpty())
    }

    @Test
    fun `huiwen border has corner joints at four corners`() {
        // 四角转接：每个角点附近存在转接 L 角的端点，角部不断线脱开。
        val laid = requireLaid(FoilPatternLayout.plan(request()))
        val corners = listOf(
            2f to 2f, 22f to 2f, 22f to 30f, 2f to 30f,
        )
        corners.forEach { (cx, cy) ->
            val hasJoint = segments(laid.primitives).any { seg ->
                (abs(seg.x1 - cx) < EPS && abs(seg.y1 - cy) < EPS) ||
                    (abs(seg.x2 - cx) < EPS && abs(seg.y2 - cy) < EPS)
            }
            assertTrue("角点 ($cx, $cy) 应有转接线段", hasJoint)
        }
    }

    @Test
    fun `layout is deterministic for identical input`() {
        // 纯函数口径：同输入两次排布，图元序列逐位相等，不藏时钟 / 随机源。
        val req = request(pattern = FoilPatternKind.WANZI_CONTINUOUS, divisions = 12)
        val first = requireLaid(FoilPatternLayout.plan(req))
        val second = requireLaid(FoilPatternLayout.plan(req))
        assertEquals("两次排布图元序列逐位相等", first.primitives, second.primitives)
        assertEquals("两次排布可布区快照相等", first.area, second.area)
    }

    @Test
    fun `min line width beyond cap is rejected`() {
        // 最小线宽超过较短边上限比例：线会吞没纹样，显式拒绝，不就近夹取到上限。
        val outcome = FoilPatternLayout.plan(request(minLineWidth = 5f))
        assertTrue("应数据不足，实得 $outcome", outcome is FoilPatternOutcome.InsufficientData)
    }

    @Test
    fun `negative margin is rejected`() {
        // 负边距把内版心推出封面之外：显式拒绝，不按 0 边距兜底。
        val outcome = FoilPatternLayout.plan(request(margin = -1f))
        assertTrue("应数据不足，实得 $outcome", outcome is FoilPatternOutcome.InsufficientData)
    }
}
