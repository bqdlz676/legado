package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 势力疆界单测：主路径（面积 / 质心 / 共用边界去重 / 相邻不同色 / 三势力四色可行 /
 * 描边随层级 / 确定性）+ 简化（DP 抽点）+ 边界（点列 2 个不足 / 势力数 0 / 层级越界 /
 * 非有限坐标 / 套色上限）+ 自交（检测与 Conflicted 拒绝）。
 * 投影端口取恒等映射：经纬 (lat, lng) 直映平面 (x=lng, y=lat)，几何断言可手算复核。
 */
class TerritoryLayerContractTest {

    /** 恒等投影端口：不经真实投影校正，只把经纬搬到平面坐标供几何断言。 */
    private val identityProjector = TerritoryProjector { lat, lng -> GeoPoint(lng, lat) }

    /** 轴对齐方块环：经纬口径 lat=y、lng=x，四角逆时针。 */
    private fun square(id: String, x0: Double, y0: Double, x1: Double, y1: Double) =
        TerritoryBoundary(id, id, listOf(
            GeoLatLng(y0, x0), GeoLatLng(y0, x1), GeoLatLng(y1, x1), GeoLatLng(y1, x0)))

    private fun asLayered(r: TerritoryLayerResult): TerritoryLayerResult.Layered {
        assertTrue("应落 Layered，实得 $r", r is TerritoryLayerResult.Layered)
        return r as TerritoryLayerResult.Layered
    }

    private fun asSimplified(r: TerritoryLayerResult): TerritoryLayerResult.Simplified {
        assertTrue("应落 Simplified，实得 $r", r is TerritoryLayerResult.Simplified)
        return r as TerritoryLayerResult.Simplified
    }

    private fun asConflicted(r: TerritoryLayerResult): TerritoryLayerResult.Conflicted {
        assertTrue("应落 Conflicted，实得 $r", r is TerritoryLayerResult.Conflicted)
        return r as TerritoryLayerResult.Conflicted
    }

    private fun asInsufficient(r: TerritoryLayerResult): TerritoryInsufficientReason {
        assertTrue("应落 InsufficientData，实得 $r", r is TerritoryLayerResult.InsufficientData)
        return (r as TerritoryLayerResult.InsufficientData).reason
    }

    @Test
    fun `single faction area equals shoelace value`() {
        val layer = asLayered(TerritoryLayerContract.resolve(
            listOf(square("a", 0.0, 0.0, 10.0, 10.0)), 5, identityProjector)).layers.single()
        assertEquals(100.0, layer.area.toDouble(), 1e-9)
    }

    @Test
    fun `centroid falls at polygon center`() {
        val layer = asLayered(TerritoryLayerContract.resolve(
            listOf(square("a", 0.0, 0.0, 10.0, 10.0)), 5, identityProjector)).layers.single()
        assertEquals(5.0, layer.centroid.x.toDouble(), 1e-9)
        assertEquals(5.0, layer.centroid.y.toDouble(), 1e-9)
    }

    @Test
    fun `dp simplification drops redundant collinear point`() {
        // 底边中点 (5,0) 落在 (0,0)-(10,0) 边上，距离为 0，DP 必须抽掉。
        val boundary = TerritoryBoundary("a", "a", listOf(
            GeoLatLng(0.0, 0.0), GeoLatLng(0.0, 5.0), GeoLatLng(0.0, 10.0),
            GeoLatLng(10.0, 10.0), GeoLatLng(10.0, 0.0)))
        val simplified = asSimplified(TerritoryLayerContract.resolve(
            listOf(boundary), 5, identityProjector))
        assertTrue("应抽掉至少 1 点，实得 dropped=${simplified.dropped}", simplified.dropped >= 1)
        assertEquals(4, simplified.layers.single().loop.size)
    }

    @Test
    fun `shared boundary recorded as adjacency without duplicate stroke`() {
        val a = square("a", 0.0, 0.0, 10.0, 10.0)
        val b = square("b", 10.0, 0.0, 20.0, 10.0)
        val layers = asLayered(TerritoryLayerContract.resolve(
            listOf(a, b), 5, identityProjector)).layers
        val la = layers.first { it.id == "a" }
        val lb = layers.first { it.id == "b" }
        assertEquals(listOf("b"), la.sharedWith)
        assertEquals(listOf("a"), lb.sharedWith)
    }

    @Test
    fun `adjacent factions receive different palette indices`() {
        val a = square("a", 0.0, 0.0, 10.0, 10.0)
        val b = square("b", 10.0, 0.0, 20.0, 10.0)
        val layers = asLayered(TerritoryLayerContract.resolve(
            listOf(a, b), 5, identityProjector)).layers
        val ca = layers.first { it.id == "a" }.colorIndex
        val cb = layers.first { it.id == "b" }.colorIndex
        assertTrue("相邻须不同色，实得 a=$ca b=$cb", ca != cb)
    }

    @Test
    fun `three chain factions stay colorable within four palette`() {
        val a = square("a", 0.0, 0.0, 10.0, 10.0)
        val b = square("b", 10.0, 0.0, 20.0, 10.0)
        val c = square("c", 20.0, 0.0, 30.0, 10.0)
        val layers = asLayered(TerritoryLayerContract.resolve(
            listOf(a, b, c), 5, identityProjector)).layers
        val colors = layers.associate { it.id to it.colorIndex }
        assertTrue("槽位须落 0..3，实得 $colors", colors.values.all { it in 0..3 })
        assertTrue("a 与 b 不同色", colors.getValue("a") != colors.getValue("b"))
        assertTrue("b 与 c 不同色", colors.getValue("b") != colors.getValue("c"))
    }

    @Test
    fun `self crossing bowtie is detected with crossing record`() {
        // 蝴蝶结：两条对角线 proper crossing，非相邻边相交于中心。
        val bowtie = TerritoryBoundary("x", "x", listOf(
            GeoLatLng(0.0, 0.0), GeoLatLng(10.0, 10.0),
            GeoLatLng(0.0, 10.0), GeoLatLng(10.0, 0.0)))
        val conflicted = asConflicted(TerritoryLayerContract.resolve(
            listOf(bowtie), 5, identityProjector))
        assertTrue("应至少 1 处自交，实得 ${conflicted.intersections}",
            conflicted.intersections.isNotEmpty())
        assertEquals("x", conflicted.intersections.single().territoryId)
    }

    @Test
    fun `self crossing is rejected into Conflicted branch`() {
        val bowtie = TerritoryBoundary("x", "x", listOf(
            GeoLatLng(0.0, 0.0), GeoLatLng(10.0, 10.0),
            GeoLatLng(0.0, 10.0), GeoLatLng(10.0, 0.0)))
        val conflicted = asConflicted(TerritoryLayerContract.resolve(
            listOf(bowtie), 5, identityProjector))
        assertEquals(TerritoryConflictReason.SELF_INTERSECTION, conflicted.reason)
    }

    @Test
    fun `loop with two points is rejected as too short`() {
        val short = TerritoryBoundary("s", "s", listOf(GeoLatLng(0.0, 0.0), GeoLatLng(10.0, 10.0)))
        val reason = asInsufficient(TerritoryLayerContract.resolve(
            listOf(short), 5, identityProjector))
        assertEquals(TerritoryInsufficientReason.LOOP_TOO_SHORT, reason)
    }

    @Test
    fun `empty territory list is rejected`() {
        val reason = asInsufficient(TerritoryLayerContract.resolve(
            emptyList(), 5, identityProjector))
        assertEquals(TerritoryInsufficientReason.NO_TERRITORIES, reason)
    }

    @Test
    fun `zoom below minimum or above maximum is rejected`() {
        val territories = listOf(square("a", 0.0, 0.0, 10.0, 10.0))
        val low = asInsufficient(TerritoryLayerContract.resolve(territories, -1, identityProjector))
        assertEquals(TerritoryInsufficientReason.ZOOM_OUT_OF_RANGE, low)
        val high = asInsufficient(TerritoryLayerContract.resolve(territories, 19, identityProjector))
        assertEquals(TerritoryInsufficientReason.ZOOM_OUT_OF_RANGE, high)
    }

    @Test
    fun `palette overflow when adjacent exceed slot capacity`() {
        val a = square("a", 0.0, 0.0, 10.0, 10.0)
        val b = square("b", 10.0, 0.0, 20.0, 10.0)
        val reason = asInsufficient(TerritoryLayerContract.resolve(
            listOf(a, b), 5, identityProjector, TerritoryConfig(paletteSize = 1)))
        assertEquals(TerritoryInsufficientReason.PALETTE_OVERFLOW, reason)
    }

    @Test
    fun `non finite coordinate is rejected`() {
        val broken = TerritoryBoundary("n", "n", listOf(
            GeoLatLng(Double.NaN, 0.0), GeoLatLng(0.0, 10.0), GeoLatLng(10.0, 10.0)))
        val reason = asInsufficient(TerritoryLayerContract.resolve(
            listOf(broken), 5, identityProjector))
        assertEquals(TerritoryInsufficientReason.NON_FINITE_COORD, reason)
    }

    @Test
    fun `stroke width grows as zoom level rises`() {
        val territories = listOf(square("a", 0.0, 0.0, 10.0, 10.0))
        val low = asLayered(TerritoryLayerContract.resolve(
            territories, TerritoryLayerContract.HARD_MIN_ZOOM, identityProjector)).layers.single()
        val high = asLayered(TerritoryLayerContract.resolve(
            territories, TerritoryLayerContract.HARD_MAX_ZOOM, identityProjector)).layers.single()
        assertTrue("高层应粗于低层，实得 low=${low.strokeWidthPx} high=${high.strokeWidthPx}",
            high.strokeWidthPx > low.strokeWidthPx)
    }

    @Test
    fun `same input twice yields identical geometry and coloring`() {
        val territories = listOf(
            square("a", 0.0, 0.0, 10.0, 10.0), square("b", 10.0, 0.0, 20.0, 10.0))
        val first = asLayered(TerritoryLayerContract.resolve(territories, 6, identityProjector))
        val second = asLayered(TerritoryLayerContract.resolve(territories, 6, identityProjector))
        val snap = { ls: List<TerritoryLayer> ->
            ls.map { it.id to (it.area to it.centroid to it.colorIndex) } }
        assertEquals(snap(first.layers), snap(second.layers))
        assertEquals(first.palette, second.palette)
    }
}
