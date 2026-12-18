package io.legado.app.ui.map.lod

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MAP-LOD-01 纯 JVM 单测：统一尺度、四层显隐表、标签 LOD 规划器。
 * 不触碰 Android / Compose，全部在 JVM 下跑断言。
 */
class LabelLodPlannerTest {

    private val bigViewport = LodViewport(0.0, 0.0, 1000.0, 1000.0)

    private fun label(
        id: String,
        priority: Int,
        x: Double,
        y: Double,
        w: Double = 40.0,
        h: Double = 20.0,
        category: MapElement = MapElement.PLACE_NAME,
        layer: MapSceneLayer = MapSceneLayer.CHANGAN,
    ) = LodLabel(id, priority, w, h, x, y, category, layer)

    /** 显隐表钉死口径：与 LayerVisibilityTable KDoc 逐格同源。 */
    private val expectedVisibility: Map<MapSceneLayer, Map<MapElement, Boolean>> = mapOf(
        MapSceneLayer.CHANGAN to mapOf(
            MapElement.BOUNDARY to true,
            MapElement.PLACE_NAME to true,
            MapElement.MARKER to true,
            MapElement.ROUTE to true,
        ),
        MapSceneLayer.CHINA to mapOf(
            MapElement.BOUNDARY to true,
            MapElement.PLACE_NAME to true,
            MapElement.MARKER to true,
            MapElement.ROUTE to true,
        ),
        MapSceneLayer.EARTH to mapOf(
            MapElement.BOUNDARY to false,
            MapElement.PLACE_NAME to true,
            MapElement.MARKER to false,
            MapElement.ROUTE to false,
        ),
        MapSceneLayer.SKY to mapOf(
            MapElement.BOUNDARY to false,
            MapElement.PLACE_NAME to true,
            MapElement.MARKER to false,
            MapElement.ROUTE to false,
        ),
    )

    // ── 统一缩放尺度 ──

    @Test
    fun `四层区间首尾相接无空洞无重叠`() {
        val layers = MapSceneLayer.values()
        for (i in layers.indices) {
            val (lower, upper) = MapLayerScale.rangeOf(layers[i])
            assertEquals(lower, i.toDouble(), 1e-9)
            assertEquals(upper, i.toDouble() + 1.0, 1e-9)
            if (i > 0) {
                val prevUpper = MapLayerScale.rangeOf(layers[i - 1]).second
                assertEquals(prevUpper, lower, 1e-9)
            }
        }
        assertEquals(MapLayerScale.SCALE_MIN, 0.0, 1e-9)
        assertEquals(MapLayerScale.SCALE_MAX, 4.0, 1e-9)
    }

    @Test
    fun `边界点反查唯一归属相邻层`() {
        assertEquals(MapSceneLayer.CHANGAN, MapLayerScale.layerAt(0.0))
        assertEquals(MapSceneLayer.CHANGAN, MapLayerScale.layerAt(0.999))
        assertEquals(MapSceneLayer.CHINA, MapLayerScale.layerAt(1.0))
        assertEquals(MapSceneLayer.CHINA, MapLayerScale.layerAt(1.999))
        assertEquals(MapSceneLayer.EARTH, MapLayerScale.layerAt(2.0))
        assertEquals(MapSceneLayer.EARTH, MapLayerScale.layerAt(2.999))
        assertEquals(MapSceneLayer.SKY, MapLayerScale.layerAt(3.0))
        assertEquals(MapSceneLayer.SKY, MapLayerScale.layerAt(3.999))
    }

    @Test
    fun `toGlobal 与 localZoom 往返一致`() {
        for (layer in MapSceneLayer.values()) {
            val global = MapLayerScale.toGlobal(layer, 0.5)
            val back = MapLayerScale.localZoom(layer, global)
            assertEquals(0.5, back, 1e-9)
            assertEquals(layer, MapLayerScale.layerAt(global))
        }
    }

    @Test
    fun `越界全局尺度夹到两端层 NaN 归长安`() {
        assertEquals(MapSceneLayer.CHANGAN, MapLayerScale.layerAt(-1.0))
        assertEquals(MapSceneLayer.SKY, MapLayerScale.layerAt(99.0))
        assertEquals(MapSceneLayer.CHANGAN, MapLayerScale.layerAt(Double.NaN))
    }

    @Test
    fun `contains 半开判定边界点只归一层`() {
        assertTrue(MapLayerScale.contains(MapSceneLayer.CHINA, 1.0))
        assertFalse(MapLayerScale.contains(MapSceneLayer.CHANGAN, 1.0))
        assertTrue(MapLayerScale.contains(MapSceneLayer.EARTH, 2.0))
        assertFalse(MapLayerScale.contains(MapSceneLayer.CHINA, 2.0))
    }

    // ── 四层 × 四要素显隐表 ──

    @Test
    fun `四层四要素显隐表逐格钉断言`() {
        for (layer in MapSceneLayer.values()) {
            for (element in MapElement.values()) {
                assertEquals(
                    expectedVisibility.getValue(layer).getValue(element),
                    LayerVisibilityTable.visible(layer, element),
                )
            }
        }
    }

    @Test
    fun `四档代表尺度显隐符合表`() {
        val representative = mapOf(
            0.5 to MapSceneLayer.CHANGAN,
            1.5 to MapSceneLayer.CHINA,
            2.5 to MapSceneLayer.EARTH,
            3.5 to MapSceneLayer.SKY,
        )
        for ((scale, layer) in representative) {
            assertEquals(layer, MapLayerScale.layerAt(scale))
            val visibility = LayerVisibilityTable.lookup(layer)
            for (element in MapElement.values()) {
                assertEquals(
                    expectedVisibility.getValue(layer).getValue(element),
                    visibility.visible.getValue(element),
                )
            }
            assertFalse(visibility.fallback)
            assertEquals(1, visibility.atlasLimit)
        }
    }

    @Test
    fun `降级态全量可见且 atlasLimit 等于 1`() {
        val fallback = LayerVisibilityTable.fallback()
        for (element in MapElement.values()) {
            assertTrue(fallback.visible.getValue(element))
        }
        assertEquals(1, fallback.atlasLimit)
        assertTrue(fallback.fallback)
    }

    // ── 标签 LOD 规划器 ──

    @Test
    fun `重叠标签低优先级被丢弃`() {
        val planner = LabelLodPlanner()
        val labels = listOf(
            label("low", 10, 10.0, 10.0),
            label("high", 90, 12.0, 12.0),
        )
        val plan = planner.plan(labels, bigViewport)
        assertEquals(listOf("high"), plan.selected.map { it.id })
        assertEquals(1, plan.droppedByOverlap)
    }

    @Test
    fun `完全包含的内层标签高优先级入选外层丢弃`() {
        val planner = LabelLodPlanner(padding = 0.0)
        val outer = label("outer", 10, 0.0, 0.0, w = 80.0, h = 40.0)
        val inner = label("inner", 90, 20.0, 10.0, w = 20.0, h = 15.0)
        val plan = planner.plan(listOf(outer, inner), bigViewport)
        assertEquals(listOf("inner"), plan.selected.map { it.id })
        assertEquals(1, plan.droppedByOverlap)
    }

    @Test
    fun `同优先级按 id 升序稳定入选`() {
        val planner = LabelLodPlanner()
        val labels = listOf(
            label("b", 50, 10.0, 10.0),
            label("a", 50, 12.0, 12.0),
        )
        val plan = planner.plan(labels, bigViewport)
        assertEquals(listOf("a"), plan.selected.map { it.id })
        assertEquals(1, plan.droppedByOverlap)
    }

    @Test
    fun `两次规划结果一致幂等`() {
        val planner = LabelLodPlanner()
        val labels = listOf(
            label("c", 30, 0.0, 0.0),
            label("a", 80, 5.0, 5.0),
            label("b", 60, 200.0, 200.0),
        )
        val first = planner.plan(labels, bigViewport).selected.map { it.id }
        val second = planner.plan(labels, bigViewport).selected.map { it.id }
        assertEquals(first, second)
        assertEquals(listOf("a", "b"), first)
    }

    @Test
    fun `空输入安全返回空`() {
        val planner = LabelLodPlanner()
        val plan = planner.plan(emptyList(), bigViewport)
        assertTrue(plan.selected.isEmpty())
        assertEquals(0, plan.filteredOut)
        assertEquals(0, plan.droppedByOverlap)
    }

    @Test
    fun `零尺寸视口不入选且不崩溃`() {
        val planner = LabelLodPlanner()
        val zeroViewport = LodViewport(0.0, 0.0, 0.0, 0.0)
        val plan = planner.plan(listOf(label("x", 10, 10.0, 10.0)), zeroViewport)
        assertTrue(plan.selected.isEmpty())
        assertEquals(1, plan.outsideViewport)
    }

    @Test
    fun `负坐标与负尺寸安全不崩溃`() {
        val planner = LabelLodPlanner()
        val bad = label("neg", 10, -50.0, -30.0, w = -10.0, h = -5.0)
        val plan = planner.plan(listOf(bad), bigViewport)
        assertTrue(plan.selected.isEmpty())
    }

    @Test
    fun `可见性过滤先于重叠裁剪`() {
        val planner = LabelLodPlanner()
        val invisible = label(
            id = "route-earth",
            priority = 90,
            x = 10.0,
            y = 10.0,
            category = MapElement.ROUTE,
            layer = MapSceneLayer.EARTH,
        )
        val visible = label("place-changan", 10, 300.0, 300.0)
        val plan = planner.plan(listOf(invisible, visible), bigViewport)
        assertEquals(listOf("place-changan"), plan.selected.map { it.id })
        assertEquals(1, plan.filteredOut)
        assertEquals(0, plan.droppedByOverlap)
    }

    @Test
    fun `密度上限生效超出记容量丢弃`() {
        val planner = LabelLodPlanner(maxLabels = 2)
        val labels = (0 until 5).map { i ->
            label("n$i", 10, i * 100.0, 10.0)
        }
        val plan = planner.plan(labels, bigViewport)
        assertEquals(2, plan.selected.size)
        assertEquals(3, plan.droppedByCapacity)
    }

    @Test
    fun `边界接触不算重叠两个都保留`() {
        val planner = LabelLodPlanner(padding = 0.0)
        val left = label("left", 10, 0.0, 0.0, w = 40.0, h = 20.0)
        val right = label("right", 10, 40.0, 0.0, w = 40.0, h = 20.0)
        val plan = planner.plan(listOf(left, right), bigViewport)
        assertEquals(listOf("left", "right"), plan.selected.map { it.id })
        assertEquals(0, plan.droppedByOverlap)
    }

    @Test
    fun `正常态默认 atlasLimit 等于 1`() {
        val planner = LabelLodPlanner()
        val plan = planner.plan(listOf(label("x", 10, 10.0, 10.0)), bigViewport)
        assertEquals(1, plan.atlasLimit)
    }

    @Test
    fun `降级排标签不做重叠裁剪 atlasLimit 等于 1`() {
        val planner = LabelLodPlanner()
        val labels = listOf(
            label("a", 10, 10.0, 10.0),
            label("b", 20, 12.0, 12.0),
        )
        val plan = planner.planFallback(labels, bigViewport)
        assertEquals(2, plan.selected.size)
        assertEquals(0, plan.droppedByOverlap)
        assertEquals(1, plan.atlasLimit)
        assertEquals(0, plan.filteredOut)
    }
}
