package io.legado.app.core.text.layout.atlas

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地图瓦片视口 / 标注分层 / 路线折线圈单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①–⑪：瓦片覆盖范围正确、越界钳制并标 clamped、世界↔屏幕互逆、
 * zoom ≤0 钳制、标注按 zoom 区间显隐、超上限按 priority 丢弃并标 dropped、
 * 同 priority 按 y 稳定排序、折线点数正确、路线被裁剪标 clipped、
 * 重采样步长 ≤0 回落默认、统计与输入一致。
 * 夹具网格 4×4、瓦片边长 256、原点 (0, 0)；几何单位与生产件同系。
 */
class AtlasKernelTest {

    private val grid = TileGrid(tileSizePx = 256, cols = 4, rows = 4, originX = 0, originY = 0)

    private fun viewport(
        centerX: Double = 512.0,
        centerY: Double = 512.0,
        zoom: Double = 1.0,
        widthPx: Double = 480.0,
        heightPx: Double = 600.0,
    ) = Viewport(centerX, centerY, widthPx, heightPx, zoom)

    private fun label(id: String, y: Double, priority: Int, minZoom: Double = 0.0, maxZoom: Double = 10.0) =
        MapLabel(id, x = y, y = y, tier = LabelTier(minZoom, maxZoom, priority))

    /** ① 瓦片覆盖范围正确：视口落在第 0–1 列、第 1–2 行，共 4 块。 */
    @Test
    fun `瓦片覆盖行列范围正确`() {
        val vp = viewport(centerX = 320.0, centerY = 384.0, widthPx = 200.0, heightPx = 256.0)
        val range = grid.tilesIn(vp)

        assertFalse(range.clamped)
        assertEquals(0, range.colStart)
        assertEquals(1, range.colEnd)
        assertEquals(1, range.rowStart)
        assertEquals(2, range.rowEnd)
        assertEquals(4, range.tileCount)
    }

    /** ② 越界范围钳到网格内并标 clamped；整体在网格外返回空范围。 */
    @Test
    fun `越界瓦片范围钳制并标 clamped`() {
        // 左沿伸出网格一列：列起点 -1 钳回 0，终点仍在网格内。
        val partial = grid.tilesIn(
            viewport(centerX = 100.0, centerY = 384.0, widthPx = 600.0, heightPx = 256.0),
        )
        assertTrue(partial.clamped)
        assertEquals(0, partial.colStart)
        assertEquals(1, partial.colEnd)
        assertEquals(1, partial.rowStart)
        assertEquals(2, partial.rowEnd)

        // 整体落在网格左侧之外：空范围，仍标 clamped。
        val outside = grid.tilesIn(
            viewport(centerX = -400.0, centerY = 384.0, widthPx = 200.0, heightPx = 256.0),
        )
        assertTrue(outside.clamped)
        assertTrue(outside.isEmpty)
        assertEquals(0, outside.tileCount)
    }

    /** ③ 世界 ↔ 屏幕互逆：屏幕点换回世界后偏差小于 0.01。 */
    @Test
    fun `世界屏幕坐标互逆`() {
        val vp = viewport(centerX = 512.0, centerY = 512.0, zoom = 2.0)
        val world = WorldPoint(300.0, 700.0)
        val screen = vp.worldToScreen(world.x, world.y)

        val back = vp.screenToWorld(screen.x, screen.y)

        assertEquals(world.x, back.x, 0.01)
        assertEquals(world.y, back.y, 0.01)
    }

    /** ④ zoom ≤0 钳到最小值并标 clamped。 */
    @Test
    fun `zoom 非正钳到最小值`() {
        val zero = viewport(zoom = 0.0)
        assertTrue(zero.clamped)
        assertEquals(Viewport.MIN_ZOOM, zero.zoom, 0.0)

        val negative = viewport(zoom = -3.0)
        assertTrue(negative.clamped)
        assertEquals(Viewport.MIN_ZOOM, negative.zoom, 0.0)
    }

    /** ⑤ 标注按 zoom 区间显隐：两端含边界，区间外不可见。 */
    @Test
    fun `标注按缩放区间显隐`() {
        val tier = LabelTier(minZoom = 2.0, maxZoom = 4.0, priority = 1)

        assertTrue(tier.visibleAt(3.0))
        assertTrue(tier.visibleAt(2.0))
        assertTrue(tier.visibleAt(4.0))
        assertFalse(tier.visibleAt(1.5))
        assertFalse(tier.visibleAt(5.0))
    }

    /** ⑥ 超上限按 priority 降序保留，落选者进 dropped 并标裁下。 */
    @Test
    fun `超上限按优先级丢弃并标 dropped`() {
        val labels = listOf(
            label("king", y = 10.0, priority = 5),
            label("city", y = 20.0, priority = 3),
            label("pass", y = 30.0, priority = 4),
            label("hill", y = 40.0, priority = 2),
        )

        val pick = LabelTierPlanner.pickLabels(labels, zoom = 3.0, maxCount = 2)

        assertEquals(listOf("king", "pass"), pick.kept.map { it.id })
        assertEquals(listOf("city", "hill"), pick.dropped.map { it.id })
    }

    /** ⑦ 同 priority 按 y 升序；y 相同保留入参次序（稳定排序）。 */
    @Test
    fun `同级按 y 稳定排序`() {
        val labels = listOf(
            label("A", y = 30.0, priority = 10),
            label("B", y = 10.0, priority = 10),
            label("C", y = 20.0, priority = 10),
            label("D", y = 10.0, priority = 10),
        )

        val pick = LabelTierPlanner.pickLabels(labels, zoom = 3.0, maxCount = 4)

        assertEquals(listOf("B", "D", "C", "A"), pick.kept.map { it.id })
    }

    /** ⑧ 路线转屏幕折线：大步长不插点，两端点坐标与视口换算一致。 */
    @Test
    fun `路线折线屏幕点数与坐标正确`() {
        val vp = viewport(centerX = 50.0, centerY = 0.0, zoom = 1.0, widthPx = 200.0, heightPx = 200.0)
        val route = RoutePath(listOf(WorldPoint(0.0, 0.0), WorldPoint(100.0, 0.0)))

        val polyline = route.toScreen(vp, resampleStep = 1000.0)

        assertEquals(2, polyline.points.size)
        assertEquals(50.0, polyline.points[0].x, 0.01)
        assertEquals(100.0, polyline.points[0].y, 0.01)
        assertEquals(150.0, polyline.points[1].x, 0.01)
        assertEquals(100.0, polyline.points[1].y, 0.01)
    }

    /** ⑨ 有拐点在视口世界矩形之外标 clipped；全部在内不标。 */
    @Test
    fun `路线越出视口标 clipped`() {
        val vp = viewport(centerX = 50.0, centerY = 0.0, zoom = 1.0, widthPx = 200.0, heightPx = 200.0)

        val outOfView = RoutePath(listOf(WorldPoint(0.0, 0.0), WorldPoint(2000.0, 0.0))).toScreen(vp)
        assertTrue(outOfView.clipped)

        val inside = RoutePath(listOf(WorldPoint(0.0, 0.0), WorldPoint(100.0, 0.0))).toScreen(vp)
        assertFalse(inside.clipped)
    }

    /** ⑩ 重采样步长 ≤0 回落默认；合法大步长不插点。 */
    @Test
    fun `步长非正回落默认步长`() {
        val vp = viewport(centerX = 200.0, centerY = 0.0, zoom = 1.0, widthPx = 800.0, heightPx = 200.0)
        val route = RoutePath(listOf(WorldPoint(0.0, 0.0), WorldPoint(400.0, 0.0)))

        val fallback = route.toScreen(vp, resampleStep = -1.0)
        assertEquals(RoutePath.DEFAULT_RESAMPLE_STEP, fallback.stepUsed, 0.0)
        assertTrue(fallback.points.size > 2)

        val coarse = route.toScreen(vp, resampleStep = 1000.0)
        assertEquals(2, coarse.points.size)
    }

    /** ⑪ 统计与输入一致：瓦片 / 可见 / 裁下 / 裁剪路线 / 钳制次数逐项对账。 */
    @Test
    fun `统计快照与输入一致`() {
        val stats = AtlasStats()

        stats.recordTiles(TileRange(0, 1, 1, 2, clamped = false))
        stats.recordTiles(TileRange(0, 0, 0, 0, clamped = true))

        val pick = LabelPick(
            kept = listOf(label("king", 10.0, 5), label("pass", 30.0, 4)),
            dropped = listOf(label("city", 20.0, 3)),
        )
        stats.recordLabels(pick)

        val clippedRoute = RoutePath(listOf(WorldPoint(0.0, 0.0), WorldPoint(2000.0, 0.0)))
            .toScreen(viewport(centerX = 50.0, centerY = 0.0, widthPx = 200.0, heightPx = 200.0))
        stats.recordRoute(clippedRoute)

        stats.recordViewport(viewport(zoom = 0.0))

        val snapshot = stats.snapshot()
        assertEquals(5, snapshot.coveredTiles)
        assertEquals(3, snapshot.visibleLabels)
        assertEquals(1, snapshot.droppedLabels)
        assertEquals(1, snapshot.clippedRoutes)
        assertEquals(2, snapshot.clampedCount)
    }
}
