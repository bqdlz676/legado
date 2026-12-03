package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 行军路线折线单测：主路径（两点直线 / 拐点圆弧化 / 急转半径压减 / 末段箭头 / 左右法向候选位 /
 * 重叠档塌缩 / 并行偏移 / 共线合并 / 自交检测 / 确定性）+ 边界（节点不足 / 半径 0 / 档位 0 /
 * 非有限坐标 / 并行越界）。断言均可失败；无 `@Ignore`、无恒真断言。
 */
class RoutePolylineTest {

    private fun node(id: String, x: Double, y: Double) = RouteNode(id = id, x = x, y = y)

    private fun asRouted(result: RouteResult): RouteResult.Routed {
        assertTrue("应落 Routed 分支，实得 $result", result is RouteResult.Routed)
        return result as RouteResult.Routed
    }

    private fun asMerged(result: RouteResult): RouteResult.Merged {
        assertTrue("应落 Merged 分支，实得 $result", result is RouteResult.Merged)
        return result as RouteResult.Merged
    }

    private fun asOffset(result: RouteResult): RouteResult.Offset {
        assertTrue("应落 Offset 分支，实得 $result", result is RouteResult.Offset)
        return result as RouteResult.Offset
    }

    private fun asInsufficient(result: RouteResult): RouteInsufficientReason {
        assertTrue("应落 InsufficientData 分支，实得 $result", result is RouteResult.InsufficientData)
        return (result as RouteResult.InsufficientData).reason
    }

    @Test
    fun `two point straight line keeps both nodes and no corners`() {
        val result = asRouted(RoutePolyline.plan(
            nodes = listOf(node("a", 0.0, 0.0), node("b", 100.0, 0.0)),
        ))

        assertEquals(2, result.polyline.points.size)
        assertTrue(result.polyline.corners.isEmpty())
        assertEquals(0.0, result.polyline.points.first().x.toDouble(), 1e-9)
        assertEquals(100.0, result.polyline.points.last().x.toDouble(), 1e-9)
    }

    @Test
    fun `corner rounding inserts cuts and preserves original node`() {
        val result = asRouted(RoutePolyline.plan(
            nodes = listOf(node("a", 0.0, 0.0), node("p", 50.0, 0.0), node("b", 50.0, 50.0)),
        ))

        assertEquals(1, result.polyline.corners.size)
        // 原节点保留在输出折线中；入边切点落在原入边（y=0）上，出边切点落在原出边（x=50）上。
        assertTrue(result.polyline.points.any { it.x == 50.0 && it.y == 0.0 })
        val corner = result.polyline.corners.single()
        assertTrue(corner.cutIn.y == 0.0 && corner.cutIn.x in 0.0..50.0)
        assertTrue(corner.cutOut.x == 50.0 && corner.cutOut.y in 0.0..50.0)
        assertTrue(corner.radius > 0.0)
    }

    @Test
    fun `sharp turn receives smaller radius than gentle turn`() {
        val result = asRouted(RoutePolyline.plan(
            nodes = listOf(
                node("a", 0.0, 0.0),
                node("g", 50.0, 0.0),
                node("s", 100.0, 50.0),
                node("d", 150.0, 0.0),
            ),
        ))

        assertEquals(2, result.polyline.corners.size)
        val gentle = result.polyline.corners[0].radius
        val sharp = result.polyline.corners[1].radius
        assertTrue("急转半径应小于缓转半径，实得 gentle=$gentle sharp=$sharp", sharp < gentle)
    }

    @Test
    fun `arrows on last segment follow direction and split length`() {
        val config = RouteGeometryConfig.Default.copy(arrowsOnLastSegment = 2)
        val result = asRouted(RoutePolyline.plan(
            nodes = listOf(node("a", 0.0, 0.0), node("b", 100.0, 0.0)),
            config = config,
        ))

        assertEquals(2, result.arrows.size)
        assertTrue(result.arrows.all { it.segmentIndex == 0 })
        assertTrue(result.arrows.all { it.directionX > 0.0 && it.directionY == 0.0 })
        // 两支箭头槽位中心分居末段前后半段，锚点都落在段内。
        assertTrue(result.arrows[0].anchor.x < result.arrows[1].anchor.x)
        assertTrue(result.arrows.all { it.anchor.x in 0.0..100.0 })
        assertTrue(result.arrows.all { it.length > 0.0 })
    }

    @Test
    fun `label slot on left normal side`() {
        val result = asRouted(RoutePolyline.plan(
            nodes = listOf(node("a", 0.0, 0.0), node("b", 100.0, 0.0)),
        ))

        val left = result.labels.single { it.side == LabelSide.LEFT }
        assertTrue(left.free)
        assertEquals(1, left.tier)
        // 水平路线切向 (1,0)，左法向 (0,1)：左侧候选位 x 居中、y 为正。
        assertEquals(50.0, left.anchor.x.toDouble(), 1e-9)
        assertTrue(left.anchor.y > 0.0)
    }

    @Test
    fun `label slot on right normal side`() {
        val result = asRouted(RoutePolyline.plan(
            nodes = listOf(node("a", 0.0, 0.0), node("b", 100.0, 0.0)),
        ))

        val right = result.labels.single { it.side == LabelSide.RIGHT }
        assertTrue(right.free)
        assertEquals(1, right.tier)
        // 右法向为负侧：右侧候选位 y 为负。
        assertTrue(right.anchor.y < 0.0)
    }

    @Test
    fun `occupied first tier collapses to next tier on same side`() {
        val config = RouteGeometryConfig.Default.copy(labelWidth = 8.0, labelHeight = 4.0, labelBorderPx = 0.0)
        // 占用矩形压住左侧第 1 档锚点 (50, 14)；左侧应塌到第 2 档 (50, 28)。
        val occupied = listOf(RouteRect(x = 50.0, y = 14.0, width = 4.0, height = 4.0))

        val result = asRouted(RoutePolyline.plan(
            nodes = listOf(node("a", 0.0, 0.0), node("b", 100.0, 0.0)),
            config = config,
            occupied = occupied,
        ))

        val left = result.labels.single { it.side == LabelSide.LEFT }
        assertTrue(left.free)
        assertEquals(2, left.tier)
        assertEquals(28.0, left.anchor.y.toDouble(), 1e-9)
        val right = result.labels.single { it.side == LabelSide.RIGHT }
        assertTrue(right.free)
        assertEquals(1, right.tier)
    }

    @Test
    fun `coincident parallel route shifts to band with offset vector`() {
        val requests = listOf(
            RouteRequest("r1", listOf(node("a", 0.0, 0.0), node("b", 100.0, 0.0))),
            RouteRequest("r2", listOf(node("a", 0.0, 0.0), node("b", 100.0, 0.0))),
        )

        val results = RoutePolyline.planParallel(requests)
        assertEquals(2, results.size)
        assertTrue(results[0] is RouteResult.Routed)
        val offset = asOffset(results[1])

        assertEquals(1, offset.shift.band)
        // 水平路线法向为 (0,1)，第 1 带落在左侧：平移向量 y 为正、x 为 0。
        assertEquals(0.0, offset.shift.offsetX.toDouble(), 1e-9)
        assertTrue(offset.shift.offsetY > 0.0)
        assertEquals(10.0, offset.shift.offsetY.toDouble(), 1e-9)
        assertEquals(10.0, offset.polyline.points.first().y.toDouble(), 1e-9)
    }

    @Test
    fun `collinear shared segment merged into shared list`() {
        val requests = listOf(
            RouteRequest("r1", listOf(node("a", 0.0, 0.0), node("m", 50.0, 0.0), node("b", 100.0, 0.0))),
            RouteRequest("r2", listOf(node("c", 20.0, 0.0), node("d", 80.0, 0.0))),
        )

        val results = RoutePolyline.planParallel(requests)
        assertEquals(2, results.size)
        val merged = asMerged(results[1])

        assertTrue(merged.sharedSegments.isNotEmpty())
        assertTrue(merged.sharedSegments.all { it.kind == SharedSegmentKind.COLLINEAR })
        assertTrue(merged.sharedSegments.any { it.coverage > 0.0 })
    }

    @Test
    fun `self crossing route detected as merged with self crossing segments`() {
        val result = asMerged(RoutePolyline.plan(
            nodes = listOf(
                node("a", 0.0, 0.0),
                node("b", 10.0, 10.0),
                node("c", 0.0, 10.0),
                node("d", 10.0, 0.0),
            ),
        ))

        assertTrue(result.sharedSegments.any { it.kind == SharedSegmentKind.SELF_CROSSING })
        assertTrue(result.sharedSegments.any { it.routeB == null })
    }

    @Test
    fun `single node rejected as insufficient nodes`() {
        val reason = asInsufficient(RoutePolyline.plan(listOf(node("a", 0.0, 0.0))))
        assertEquals(RouteInsufficientReason.INSUFFICIENT_NODES, reason)
    }

    @Test
    fun `zero corner radius rejected`() {
        val config = RouteGeometryConfig.Default.copy(cornerRadius = 0.0)
        val reason = asInsufficient(RoutePolyline.plan(
            nodes = listOf(node("a", 0.0, 0.0), node("b", 100.0, 0.0)),
            config = config,
        ))
        assertEquals(RouteInsufficientReason.INVALID_CORNER_RADIUS, reason)
    }

    @Test
    fun `zero label tiers rejected`() {
        val config = RouteGeometryConfig.Default.copy(tiersPerSide = 0)
        val reason = asInsufficient(RoutePolyline.plan(
            nodes = listOf(node("a", 0.0, 0.0), node("b", 100.0, 0.0)),
            config = config,
        ))
        assertEquals(RouteInsufficientReason.INVALID_LABEL_TIERS, reason)
    }

    @Test
    fun `non finite coordinate rejected`() {
        val reason = asInsufficient(RoutePolyline.plan(
            nodes = listOf(node("a", 0.0, 0.0), node("b", Double.NaN, 0.0)),
        ))
        assertEquals(RouteInsufficientReason.NON_FINITE_COORD, reason)
    }

    @Test
    fun `parallel shift beyond band limit rejected`() {
        val config = RouteGeometryConfig.Default.copy(maxParallelBands = 1)
        val requests = listOf(
            RouteRequest("r1", listOf(node("a", 0.0, 0.0), node("b", 100.0, 0.0))),
            RouteRequest("r2", listOf(node("a", 0.0, 0.0), node("b", 100.0, 0.0))),
            RouteRequest("r3", listOf(node("a", 0.0, 0.0), node("b", 100.0, 0.0))),
        )

        val results = RoutePolyline.planParallel(requests, config)
        assertEquals(3, results.size)
        assertTrue(results[0] is RouteResult.Routed)
        assertTrue(results[1] is RouteResult.Offset)
        assertEquals(
            RouteInsufficientReason.PARALLEL_SHIFT_OUT_OF_BOUNDS,
            asInsufficient(results[2]),
        )
    }

    @Test
    fun `same input produces identical snapshot deterministically`() {
        val nodes = listOf(
            node("a", 0.0, 0.0),
            node("p", 50.0, 0.0),
            node("b", 50.0, 50.0),
        )

        val first = asRouted(RoutePolyline.plan(nodes))
        val second = asRouted(RoutePolyline.plan(nodes))

        assertEquals(first.polyline.points, second.polyline.points)
        assertEquals(first.polyline.corners, second.polyline.corners)
        assertEquals(first.labels, second.labels)
        assertEquals(first.arrows, second.arrows)
        // 快照点序列长度可核验：不是空列表兜底。
        assertTrue(first.polyline.points.size >= nodes.size)
        assertTrue(first.arrows.isNotEmpty())
        assertTrue(first.labels.size == 2)
    }

    @Test
    fun `arrow anchor lies within last segment bounds`() {
        val result = asRouted(RoutePolyline.plan(
            nodes = listOf(node("a", 0.0, 0.0), node("p", 30.0, 40.0), node("b", 100.0, 40.0)),
            config = RouteGeometryConfig.Default.copy(arrowsOnLastSegment = 3),
        ))

        assertEquals(3, result.arrows.size)
        assertTrue(result.arrows.all { it.length <= RoutePolyline.MAX_ARROW_LENGTH + 1e-9 })
        // 末段为 (30,40) → (100,40)，箭头锚点 x 落在 30..100、y≈40。
        assertTrue(result.arrows.all { it.anchor.x in 30.0..100.0 })
        assertTrue(result.arrows.all { kotlin.math.abs(it.anchor.y - 40.0) < 1e-9 })
        assertTrue(result.arrows.all { it.directionX > 0.0 && kotlin.math.abs(it.directionY) < 1e-9 })
    }
}
