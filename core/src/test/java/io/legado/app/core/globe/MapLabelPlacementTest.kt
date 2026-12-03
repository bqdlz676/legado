package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地图标注落位单测：主路径（低层密度 / 高层全放出 / 避让隐藏 / 优先级让位 / 沿线中点 /
 * 遮挡隐藏）+ 边界（空输入 / 层级硬越界 / 软层级夹取 / 尺寸 0 / 优先级未知 / 折线 <2 /
 * 边框 0 / 非有限坐标 / 全隐藏降级）+ 机制项（确定性）。
 */
class MapLabelPlacementTest {

    private fun candidate(
        id: String,
        kind: LabelKind?,
        x: Double = 0.0,
        y: Double = 0.0,
        width: Double = 40.0,
        height: Double = 20.0,
        polyline: List<GeoPoint>? = null,
        name: String = id,
    ) = MapLabelCandidate(
        id = id,
        name = name,
        kind = kind,
        anchorX = x,
        anchorY = y,
        width = width,
        height = height,
        polyline = polyline,
    )

    private fun asPlaced(result: MapLabelPlacementResult): MapLabelPlacementResult.Placed {
        assertTrue("应落 Placed 分支，实得 $result", result is MapLabelPlacementResult.Placed)
        return result as MapLabelPlacementResult.Placed
    }

    private fun asDegraded(result: MapLabelPlacementResult): MapLabelPlacementResult.Degraded {
        assertTrue("应落 Degraded 分支，实得 $result", result is MapLabelPlacementResult.Degraded)
        return result as MapLabelPlacementResult.Degraded
    }

    private fun asInsufficient(result: MapLabelPlacementResult): PlacementInsufficientReason {
        assertTrue("应落 InsufficientData 分支，实得 $result", result is MapLabelPlacementResult.InsufficientData)
        return (result as MapLabelPlacementResult.InsufficientData).reason
    }

    @Test
    fun `empty input returns Empty branch`() {
        val result = MapLabelPlacement.place(emptyList(), zoom = 5)

        assertTrue(result is MapLabelPlacementResult.Empty)
    }

    @Test
    fun `low zoom keeps only cities, other kinds density filtered`() {
        val candidates = listOf(
            candidate("city", LabelKind.CITY, 0.0, 0.0),
            candidate("pass", LabelKind.PASS, 100.0, 0.0),
            candidate("river", LabelKind.RIVER, 200.0, 0.0),
            candidate("mountain", LabelKind.MOUNTAIN, 300.0, 0.0),
        )

        val result = asPlaced(MapLabelPlacement.place(candidates, zoom = 1))

        assertEquals(1, result.labels.size)
        assertEquals("city", result.labels.single().id)
        assertEquals(3, result.hidden.size)
        assertTrue(result.hidden.all { it.hideReason == LabelHideReason.DENSITY_FILTERED })
        assertTrue(result.hidden.any { it.id == "mountain" })
    }

    @Test
    fun `high zoom releases all kinds including mountain names`() {
        val candidates = listOf(
            candidate("city", LabelKind.CITY, 0.0, 0.0),
            candidate("pass", LabelKind.PASS, 100.0, 0.0),
            candidate("river", LabelKind.RIVER, 200.0, 0.0),
            candidate("mountain", LabelKind.MOUNTAIN, 300.0, 0.0),
        )

        val result = asPlaced(MapLabelPlacement.place(candidates, zoom = 12))

        assertEquals(4, result.labels.size)
        assertEquals(0, result.hidden.size)
        assertTrue(result.labels.any { it.kind == LabelKind.MOUNTAIN })
    }

    @Test
    fun `overlapping same frame hides later conflicting label`() {
        val candidates = listOf(
            candidate("city-a", LabelKind.CITY, 0.0, 0.0),
            candidate("city-b", LabelKind.CITY, 1.0, 0.0),
        )

        val result = asDegraded(MapLabelPlacement.place(candidates, zoom = 12))

        assertEquals(PlacementDegradationReason.AVOIDANCE_FORCED_HIDE, result.reason)
        assertEquals(1, result.labels.size)
        assertEquals("city-a", result.labels.single().id)
        assertEquals(1, result.hidden.size)
        assertEquals("city-b", result.hidden.single().id)
        assertEquals(LabelHideReason.AVOIDANCE_CONFLICT, result.hidden.single().hideReason)
    }

    @Test
    fun `higher priority wins conflict, lower kind hides`() {
        val candidates = listOf(
            candidate("mountain", LabelKind.MOUNTAIN, 1.0, 0.0),
            candidate("city", LabelKind.CITY, 0.0, 0.0),
        )

        val result = asDegraded(MapLabelPlacement.place(candidates, zoom = 12))

        assertEquals("city", result.labels.single().id)
        assertEquals("mountain", result.hidden.single().id)
        assertEquals(LabelHideReason.AVOIDANCE_CONFLICT, result.hidden.single().hideReason)
    }

    @Test
    fun `along-line river label anchors at polyline midpoint`() {
        val line = listOf(GeoPoint(0.0, 0.0), GeoPoint(100.0, 0.0))
        val candidates = listOf(candidate("river", LabelKind.RIVER, polyline = line))

        val result = asPlaced(MapLabelPlacement.place(candidates, zoom = 12))

        val label = result.labels.single()
        assertTrue(label.alongLine)
        assertEquals(50.0, label.anchorX.toDouble(), 1e-9)
        assertEquals(0.0, label.anchorY.toDouble(), 1e-9)
    }

    @Test
    fun `polyline with fewer than two points rejected`() {
        val candidates = listOf(
            candidate("river", LabelKind.RIVER, polyline = listOf(GeoPoint(1.0, 2.0))),
        )

        val reason = asInsufficient(MapLabelPlacement.place(candidates, zoom = 12))

        assertEquals(PlacementInsufficientReason.INVALID_POLYLINE, reason)
    }

    @Test
    fun `zoom below soft lower bound clamps to min zoom`() {
        // 配置下限 6：请求 0 若不夹取，PASS 在 0 级被密度过滤；夹到 6 后 PASS 应放出。
        val config = LabelPlacementConfig.Default.copy(minZoom = 6, maxZoom = 18)
        val candidates = listOf(
            candidate("city", LabelKind.CITY, 0.0, 0.0),
            candidate("pass", LabelKind.PASS, 100.0, 0.0),
        )

        val result = asPlaced(MapLabelPlacement.place(candidates, zoom = 0, config = config))

        assertEquals(2, result.labels.size)
        assertTrue(result.labels.any { it.id == "pass" })
    }

    @Test
    fun `zoom above soft upper bound clamps to max zoom`() {
        // 配置上限 4：请求 18 若不夹取，山名在 10 级以上放出；夹到 4 后山名应被过滤。
        val config = LabelPlacementConfig.Default.copy(minZoom = 0, maxZoom = 4)
        val candidates = listOf(
            candidate("city", LabelKind.CITY, 0.0, 0.0),
            candidate("mountain", LabelKind.MOUNTAIN, 100.0, 0.0),
        )

        val result = asPlaced(MapLabelPlacement.place(candidates, zoom = 18, config = config))

        assertEquals(1, result.labels.size)
        assertEquals("city", result.labels.single().id)
        assertEquals("mountain", result.hidden.single().id)
        assertEquals(LabelHideReason.DENSITY_FILTERED, result.hidden.single().hideReason)
    }

    @Test
    fun `zero label size rejected`() {
        val candidates = listOf(
            candidate("city", LabelKind.CITY, width = 0.0, height = 20.0),
        )

        val reason = asInsufficient(MapLabelPlacement.place(candidates, zoom = 12))

        assertEquals(PlacementInsufficientReason.INVALID_LABEL_SIZE, reason)
    }

    @Test
    fun `unknown priority kind rejected`() {
        val candidates = listOf(candidate("mystery", kind = null, x = 0.0, y = 0.0))

        val reason = asInsufficient(MapLabelPlacement.place(candidates, zoom = 12))

        assertEquals(PlacementInsufficientReason.UNKNOWN_PRIORITY, reason)
    }

    @Test
    fun `occluded label hidden by terrain probe`() {
        val candidates = listOf(
            candidate("city", LabelKind.CITY, 0.0, 0.0),
            candidate("pass", LabelKind.PASS, 100.0, 0.0),
        )
        val probe = LabelOcclusionProbe { x, _ -> x < 50.0 }

        val result = asDegraded(MapLabelPlacement.place(candidates, zoom = 12, occlusionProbe = probe))

        assertEquals(PlacementDegradationReason.PARTIALLY_OCCLUDED, result.reason)
        assertEquals(1, result.labels.size)
        assertEquals("pass", result.labels.single().id)
        assertEquals(1, result.hidden.size)
        assertEquals("city", result.hidden.single().id)
        assertEquals(LabelHideReason.OCCLUDED, result.hidden.single().hideReason)
    }

    @Test
    fun `all hidden still carries degradation reason and hidden list`() {
        val candidates = listOf(
            candidate("city-a", LabelKind.CITY, 0.0, 0.0),
            candidate("city-b", LabelKind.CITY, 100.0, 0.0),
        )
        val probe = LabelOcclusionProbe { _, _ -> true }

        val result = asDegraded(MapLabelPlacement.place(candidates, zoom = 12, occlusionProbe = probe))

        assertEquals(PlacementDegradationReason.ALL_LABELS_HIDDEN, result.reason)
        assertTrue(result.labels.isEmpty())
        assertEquals(2, result.hidden.size)
        assertTrue(result.hidden.all { it.hideReason == LabelHideReason.OCCLUDED })
    }

    @Test
    fun `placement is deterministic across repeated runs`() {
        val candidates = listOf(
            candidate("mountain", LabelKind.MOUNTAIN, 1.0, 0.0),
            candidate("city", LabelKind.CITY, 0.0, 0.0),
            candidate("river", LabelKind.RIVER, 200.0, 0.0,
                polyline = listOf(GeoPoint(180.0, 0.0), GeoPoint(220.0, 10.0))),
            candidate("pass", LabelKind.PASS, 300.0, 0.0),
        )

        val first = MapLabelPlacement.place(candidates, zoom = 12)
        val second = MapLabelPlacement.place(candidates, zoom = 12)

        assertEquals(first, second)
    }

    @Test
    fun `zero border padding rejected`() {
        val config = LabelPlacementConfig.Default.copy(borderPx = 0.0)
        val candidates = listOf(candidate("city", LabelKind.CITY, 0.0, 0.0))

        val reason = asInsufficient(MapLabelPlacement.place(candidates, zoom = 12, config = config))

        assertEquals(PlacementInsufficientReason.INVALID_BORDER, reason)
    }

    @Test
    fun `hard zoom out of range rejected`() {
        val candidates = listOf(candidate("city", LabelKind.CITY, 0.0, 0.0))

        val low = asInsufficient(MapLabelPlacement.place(candidates, zoom = -1))
        val high = asInsufficient(MapLabelPlacement.place(candidates, zoom = 19))

        assertEquals(PlacementInsufficientReason.ZOOM_OUT_OF_RANGE, low)
        assertEquals(PlacementInsufficientReason.ZOOM_OUT_OF_RANGE, high)
    }

    @Test
    fun `non finite anchor coordinate rejected`() {
        val candidates = listOf(
            candidate("city", LabelKind.CITY, x = Double.NaN, y = 0.0),
        )

        val reason = asInsufficient(MapLabelPlacement.place(candidates, zoom = 12))

        assertEquals(PlacementInsufficientReason.NON_FINITE_INPUT, reason)
    }

    @Test
    fun `empty display name rejected`() {
        val candidates = listOf(
            candidate("city", LabelKind.CITY, name = ""),
        )

        val reason = asInsufficient(MapLabelPlacement.place(candidates, zoom = 12))

        assertEquals(PlacementInsufficientReason.EMPTY_NAME, reason)
    }

    @Test
    fun `config zoom bounds inverted rejected`() {
        val config = LabelPlacementConfig.Default.copy(minZoom = 10, maxZoom = 3)
        val candidates = listOf(candidate("city", LabelKind.CITY, 0.0, 0.0))

        val reason = asInsufficient(MapLabelPlacement.place(candidates, zoom = 5, config = config))

        assertEquals(PlacementInsufficientReason.INVALID_CONFIG, reason)
    }

    @Test
    fun `non overlapping labels all visible without conflict`() {
        val candidates = listOf(
            candidate("city", LabelKind.CITY, 0.0, 0.0),
            candidate("pass", LabelKind.PASS, 200.0, 0.0),
        )

        val result = asPlaced(MapLabelPlacement.place(candidates, zoom = 12))

        assertEquals(2, result.labels.size)
        assertTrue(result.hidden.isEmpty())
        assertFalse(result.labels.any { it.hidden })
    }
}
