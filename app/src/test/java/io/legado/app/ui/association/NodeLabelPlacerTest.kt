package io.legado.app.ui.association

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 关系图节点标签避让排布单测：主路径（右侧默认位 / 左侧 / 上下 / 两斜角 / 多节点堆叠）
 * + 边界分支（六方位全撞降级 / 遮挡计数 / 间距边界 / NaN / 无穷 / 宽高非正 / 重复 id /
 * 空表 / 非法配置）+ 确定性（幂等 / 输入打乱一致 / 降级集与排布集互斥）+ reducer 迁移。
 *
 * 纯 JVM，不引平台 / 视图类型；断言既断状态类型与原因码，也断标签框方位与坐标，坐标一律
 * delta 比对。夹具数值由同口径 Python 参考实现预演锁定（W23），未据此声称编译或单测通过。
 */
class NodeLabelPlacerTest {

    private fun node(
        id: String,
        x: Double,
        y: Double,
        w: Double = 40.0,
        h: Double = 16.0,
    ) = LabelNodeInput(id, x, y, w, h, id)

    private fun placedOf(state: LabelLayoutState) = state as LabelLayoutState.Placed

    private fun degradedOf(state: LabelLayoutState) = state as LabelLayoutState.Degraded

    private fun rejectedOf(state: LabelLayoutState) = state as LabelLayoutState.Rejected

    private fun boxOf(boxes: List<LabelBox>, id: String): LabelBox =
        boxes.first { it.id == id }

    private fun assertBox(
        box: LabelBox,
        direction: LabelDirection,
        x0: Double,
        y0: Double,
        width: Double,
        height: Double,
    ) {
        assertEquals(direction, box.direction)
        assertEquals(x0, box.x0, EPS)
        assertEquals(y0, box.y0, EPS)
        assertEquals(width, box.width, EPS)
        assertEquals(height, box.height, EPS)
    }

    private fun boxesNonOverlap(boxes: List<LabelBox>, gap: Double): Boolean {
        for (i in boxes.indices) {
            for (j in i + 1 until boxes.size) {
                if (boxes[i].overlaps(boxes[j], gap)) return false
            }
        }
        return true
    }

    private companion object {
        const val EPS = 1e-9
        val defaultConfig = LabelLayoutConfig.Default
    }

    // ── 主路径：候选方位落位 ──

    @Test
    fun `单节点默认落右侧`() {
        val state = NodeLabelPlacer.place(listOf(node("a", 100.0, 100.0)), defaultConfig)
        val placed = placedOf(state)

        assertEquals(1, placed.boxes.size)
        assertBox(
            boxOf(placed.boxes, "a"),
            LabelDirection.RIGHT,
            106.0, 92.0, 40.0, 16.0,
        )
        assertEquals(0, placed.occlusionCount)
    }

    @Test
    fun `右侧被占改落左侧`() {
        val state = NodeLabelPlacer.place(
            listOf(node("b", 0.0, 0.0), node("a", 30.0, 0.0)),
            defaultConfig,
        )
        val placed = placedOf(state)

        assertBox(boxOf(placed.boxes, "a"), LabelDirection.RIGHT, 36.0, -8.0, 40.0, 16.0)
        assertBox(boxOf(placed.boxes, "b"), LabelDirection.LEFT, -46.0, -8.0, 40.0, 16.0)
        assertEquals(1, placed.occlusionCount)
    }

    @Test
    fun `上方方位标签落在节点上方`() {
        val state = NodeLabelPlacer.place(
            listOf(
                node("t", 0.0, 0.0),
                node("b1", -80.0, -80.0),
                node("b2", -40.0, 10.0),
            ),
            defaultConfig,
        )
        val placed = placedOf(state)

        assertBox(boxOf(placed.boxes, "t"), LabelDirection.TOP, -20.0, -22.0, 40.0, 16.0)
    }

    @Test
    fun `下方方位标签落在节点下方`() {
        val state = NodeLabelPlacer.place(
            listOf(
                node("t", 0.0, 0.0),
                node("b1", -80.0, -80.0),
                node("b2", -40.0, -20.0),
            ),
            defaultConfig,
        )
        val placed = placedOf(state)

        assertBox(boxOf(placed.boxes, "t"), LabelDirection.BOTTOM, -20.0, 6.0, 40.0, 16.0)
    }

    @Test
    fun `右上斜角落位`() {
        val state = NodeLabelPlacer.place(
            listOf(
                node("t", 0.0, 0.0),
                node("b1", -70.0, -30.0),
                node("b2", -40.0, 10.0),
            ),
            defaultConfig,
        )
        val placed = placedOf(state)

        assertBox(boxOf(placed.boxes, "t"), LabelDirection.TOP_RIGHT, 6.0, -22.0, 40.0, 16.0)
    }

    @Test
    fun `右下斜角落位`() {
        val state = NodeLabelPlacer.place(
            listOf(
                node("t", 0.0, 0.0),
                node("b1", -70.0, 0.0),
                node("b2", -20.0, -20.0),
            ),
            defaultConfig,
        )
        val placed = placedOf(state)

        assertBox(boxOf(placed.boxes, "t"), LabelDirection.BOTTOM_RIGHT, 6.0, 6.0, 40.0, 16.0)
    }

    // ── 降级与计数 ──

    @Test
    fun `六方位全撞标签进降级集不静默丢弃`() {
        val state = NodeLabelPlacer.place(
            listOf(
                node("t", 0.0, 0.0),
                node("l", -28.0, 0.0),
                node("r", 28.0, 0.0),
            ),
            defaultConfig,
        )
        val degraded = degradedOf(state)

        assertEquals(setOf("t"), degraded.hiddenIds)
        assertEquals(2, degraded.boxes.size)
        assertEquals(LabelDegradeReason.SLOTS_EXHAUSTED, degraded.reason)
        assertEquals(6, degraded.occlusionCount)
    }

    @Test
    fun `遮挡计数按相撞试次回报`() {
        val state = NodeLabelPlacer.place(
            listOf(node("b", 0.0, 0.0), node("a", 30.0, 0.0)),
            defaultConfig,
        )
        val placed = placedOf(state)

        assertTrue("应有至少一次相撞试次", placed.occlusionCount >= 1)
    }

    @Test
    fun `间距正好等于间距不算碰撞`() {
        // a 右框右边界 46，b 右框左边界 52，恰好相隔 6px；严格不等式贴边放行。
        val state = NodeLabelPlacer.place(
            listOf(node("a", 0.0, 0.0), node("b", 46.0, 0.0)),
            defaultConfig,
        )
        val placed = placedOf(state)

        assertEquals(2, placed.boxes.size)
        assertTrue(boxesNonOverlap(placed.boxes, defaultConfig.gapPx))
    }

    @Test
    fun `两节点标签框互不重叠`() {
        val state = NodeLabelPlacer.place(
            listOf(node("a", 0.0, 0.0), node("b", 120.0, 60.0)),
            defaultConfig,
        )
        val placed = placedOf(state)

        assertEquals(2, placed.boxes.size)
        assertTrue(boxesNonOverlap(placed.boxes, defaultConfig.gapPx))
    }

    @Test
    fun `多节点堆叠全部落位且框互不重叠`() {
        val nodes = (0 until 12).map { i ->
            node("n$i", (i % 4) * 120.0, (i / 4) * 120.0)
        }
        val state = NodeLabelPlacer.place(nodes, defaultConfig)
        val placed = placedOf(state)

        assertEquals(12, placed.boxes.size)
        assertTrue(boxesNonOverlap(placed.boxes, defaultConfig.gapPx))
    }

    // ── 入口拒绝分支 ──

    @Test
    fun `坐标 NaN 拒绝`() {
        val state = NodeLabelPlacer.place(
            listOf(node("a", Double.NaN, 0.0)),
            defaultConfig,
        )
        val rejected = rejectedOf(state)

        assertEquals(LabelRejectReason.NON_FINITE_COORD, rejected.reason)
        assertTrue(rejected.detail.contains("a"))
    }

    @Test
    fun `坐标无穷大拒绝`() {
        val state = NodeLabelPlacer.place(
            listOf(node("a", 0.0, Double.POSITIVE_INFINITY)),
            defaultConfig,
        )
        val rejected = rejectedOf(state)

        assertEquals(LabelRejectReason.NON_FINITE_COORD, rejected.reason)
    }

    @Test
    fun `标签宽高非正拒绝`() {
        val zeroWidth = NodeLabelPlacer.place(
            listOf(node("a", 0.0, 0.0, w = 0.0, h = 16.0)),
            defaultConfig,
        )
        val negativeHeight = NodeLabelPlacer.place(
            listOf(node("b", 0.0, 0.0, w = 40.0, h = -1.0)),
            defaultConfig,
        )

        assertEquals(
            LabelRejectReason.SIZE_NON_POSITIVE,
            rejectedOf(zeroWidth).reason,
        )
        assertEquals(
            LabelRejectReason.SIZE_NON_POSITIVE,
            rejectedOf(negativeHeight).reason,
        )
    }

    @Test
    fun `重复节点 id 拒绝`() {
        val state = NodeLabelPlacer.place(
            listOf(node("a", 0.0, 0.0), node("a", 120.0, 0.0)),
            defaultConfig,
        )
        val rejected = rejectedOf(state)

        assertEquals(LabelRejectReason.DUPLICATE_ID, rejected.reason)
    }

    @Test
    fun `空节点清单拒绝`() {
        val state = NodeLabelPlacer.place(emptyList(), defaultConfig)
        val rejected = rejectedOf(state)

        assertEquals(LabelRejectReason.EMPTY_INPUT, rejected.reason)
    }

    @Test
    fun `非法配置拒绝`() {
        val negativeGap = NodeLabelPlacer.place(
            listOf(node("a", 0.0, 0.0)),
            LabelLayoutConfig(gapPx = -1.0),
        )
        val zeroBudget = NodeLabelPlacer.place(
            listOf(node("a", 0.0, 0.0)),
            LabelLayoutConfig(maxOcclusionCount = 0),
        )

        assertEquals(
            LabelRejectReason.INVALID_CONFIG,
            rejectedOf(negativeGap).reason,
        )
        assertEquals(
            LabelRejectReason.INVALID_CONFIG,
            rejectedOf(zeroBudget).reason,
        )
    }

    // ── 确定性与集合一致性 ──

    @Test
    fun `同输入两次排布幂等一致`() {
        val nodes = listOf(
            node("c", 0.0, 0.0),
            node("a", 30.0, 0.0),
            node("b", -40.0, 60.0),
        )

        val first = placedOf(NodeLabelPlacer.place(nodes, defaultConfig))
        val second = placedOf(NodeLabelPlacer.place(nodes, defaultConfig))

        assertEquals(first.boxes, second.boxes)
        assertEquals(first.occlusionCount, second.occlusionCount)
    }

    @Test
    fun `输入顺序打乱结果一致`() {
        val nodes = listOf(
            node("c", 0.0, 0.0),
            node("a", 30.0, 0.0),
            node("b", -40.0, 60.0),
            node("d", 90.0, 90.0),
        )
        val baseline = placedOf(NodeLabelPlacer.place(nodes, defaultConfig))
        val shuffled = nodes.reversed()
        val swapped = placedOf(NodeLabelPlacer.place(shuffled, defaultConfig))

        assertEquals(baseline.boxes, swapped.boxes)
        assertEquals(baseline.occlusionCount, swapped.occlusionCount)
    }

    @Test
    fun `降级集与排布集互斥`() {
        val state = NodeLabelPlacer.place(
            listOf(
                node("t", 0.0, 0.0),
                node("l", -28.0, 0.0),
                node("r", 28.0, 0.0),
            ),
            defaultConfig,
        )
        val degraded = degradedOf(state)
        val placedIds = degraded.boxes.map { it.id }.toSet()

        assertTrue(degraded.hiddenIds.intersect(placedIds).isEmpty())
        assertFalse(degraded.hiddenIds.contains("l"))
        assertFalse(degraded.hiddenIds.contains("r"))
    }

    @Test
    fun `大节点集抽样账实相符`() {
        val nodes = (0 until 40).map { i ->
            node("n${i.toString().padStart(2, '0')}", (i % 5) * 120.0, (i / 5) * 120.0)
        }
        val state = NodeLabelPlacer.place(nodes, defaultConfig)

        when (state) {
            is LabelLayoutState.Placed -> {
                assertEquals(40, state.boxes.size)
                assertTrue(boxesNonOverlap(state.boxes, defaultConfig.gapPx))
            }
            is LabelLayoutState.Degraded -> {
                val accounted = state.boxes.map { it.id }.toSet() + state.hiddenIds
                assertEquals(40, accounted.size)
            }
            is LabelLayoutState.Rejected -> fail("大节点集不应拒绝：${state.detail}")
        }
    }

    @Test
    fun `遮挡预算耗尽后续节点按预算口径降级`() {
        val state = NodeLabelPlacer.place(
            listOf(node("b", 0.0, 0.0), node("a", 30.0, 0.0)),
            LabelLayoutConfig(maxOcclusionCount = 1),
        )
        val degraded = degradedOf(state)

        assertEquals(setOf("b"), degraded.hiddenIds)
        assertEquals(LabelDegradeReason.OCCLUSION_BUDGET_EXHAUSTED, degraded.reason)
    }

    // ── reducer 迁移 ──

    @Test
    fun `reducer 布局事件产出排布态`() {
        val event = LabelLayoutEvent.Layout(listOf(node("a", 10.0, 20.0)), defaultConfig)
        val state = LabelLayoutReducer.reduce(LabelLayoutState.Rejected(
            LabelRejectReason.NOT_STARTED, "stub",
        ), event)

        val placed = placedOf(state)
        assertEquals(1, placed.boxes.size)
    }

    @Test
    fun `reducer 复位回到未起步态`() {
        val busy = LabelLayoutState.Placed(emptyList(), 0)
        val state = LabelLayoutReducer.reduce(busy, LabelLayoutEvent.Reset)
        val rejected = rejectedOf(state)

        assertEquals(LabelRejectReason.NOT_STARTED, rejected.reason)
    }
}
