package io.legado.app.core.text.layout.fold

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

/**
 * 翻页折叠几何与正反可见区判定单测（纯 JVM，只用 org.junit + JDK，不引 Android / Compose 类型）。
 *
 * 覆盖口径：①foldX 页内钳制标 clamped；②页尺寸 ≤0 判 invalid；③两区面积和等于页面积；
 * ④退化区被剔除标 collapsed；⑤镜像与逆镜像互逆；⑥折线外侧点原样返回标 outside；
 * ⑦折角未过中线背面零可见标 backHidden；⑧折角过中线正面零可见标 frontHidden；
 * ⑨折叠进度随抓取点单调；⑩正反两面同时可见（中间态）；⑪统计与输入一致。
 * 断言全部针对真实结论数值，不写恒真断言；不跑编译（禁本地编译，留云端 CI）。
 */
class FoldGeometryTest {

    private val pageW = 400.0
    private val pageH = 600.0
    private val spineX = 0.0

    private fun line(grabX: Double, grabY: Double = 300.0) =
        FoldLine(grabX = grabX, grabY = grabY, spineX = spineX, pageW = pageW, pageH = pageH)

    // —— ① foldX 在页内钳制标 clamped ——

    @Test
    fun `fold x clamped inside page and flagged`() {
        // 向右穿出页沿：折边贴右沿，标 clamped。
        val beyondRight = line(500.0)
        assertEquals(pageW, beyondRight.foldX, 1e-9)
        assertTrue(beyondRight.clamped)

        // 向左穿书脊：折边贴书脊，标 clamped。
        val beyondLeft = line(-50.0)
        assertEquals(spineX, beyondLeft.foldX, 1e-9)
        assertTrue(beyondLeft.clamped)

        // 页内抓取：不钳制，折边即抓取横坐标。
        val inside = line(150.0)
        assertFalse(inside.clamped)
        assertEquals(150.0, inside.foldX, 1e-9)
    }

    // —— ② 页尺寸 ≤0 判 invalid ——

    @Test
    fun `non positive page size is invalid`() {
        assertTrue(FoldLine(150.0, 300.0, spineX, 0.0, pageH).invalid)
        assertTrue(FoldLine(150.0, 300.0, spineX, pageW, -1.0).invalid)
        assertFalse(line(150.0).invalid)
    }

    // —— ③ 两区面积和等于页面积 ——

    @Test
    fun `two region areas sum to page area`() {
        val regions = FoldRegions.regions(line(160.0))
        assertEquals(2, regions.size)
        val areaSum = regions.sumOf { it.area }
        assertEquals(pageW * pageH, areaSum, 1e-6)
    }

    // —— ④ 退化区被剔除标 collapsed ——

    @Test
    fun `degenerate region collapsed and filtered out`() {
        // 折边贴书脊：折起条带零宽被剔除，整页归未翻区。
        val regions = FoldRegions.regions(line(0.0))
        assertEquals(1, regions.size)
        assertEquals(FoldRegionKind.UNFOLDED, regions.first().kind)

        val zeroWidth = FoldRegion(FoldRegionKind.FOLDED, 0.0, 0.0, 0.0, pageH)
        assertTrue(zeroWidth.collapsed)
        assertEquals(0.0, zeroWidth.area, 1e-9)
    }

    // —— ⑤ 镜像与逆镜像互逆 ——

    @Test
    fun `mirror then unmirror returns original within tolerance`() {
        val origin = FoldPoint(80.0, 200.0)
        val crease = line(160.0)
        val back = MirrorMap.mirror(origin, crease)
        assertFalse(back.outside)
        val again = MirrorMap.unmirror(back.point, crease)
        val err = hypot(again.point.x - origin.x, again.point.y - origin.y)
        assertTrue(err <= MirrorMap.ROUND_TRIP_EPS)
    }

    // —— ⑥ 折线外侧点原样返回标 outside ——

    @Test
    fun `point outside crease returns unchanged flagged outside`() {
        val outsidePoint = FoldPoint(350.0, 100.0)
        val result = MirrorMap.mirror(outsidePoint, line(160.0))
        assertTrue(result.outside)
        assertEquals(outsidePoint.x, result.point.x, 1e-9)
        assertEquals(outsidePoint.y, result.point.y, 1e-9)
    }

    // —— ⑦ 折角未过中线背面零可见标 backHidden ——

    @Test
    fun `before midline folded region back hidden`() {
        val folded = FoldRegions.regions(line(160.0)).first { it.kind == FoldRegionKind.FOLDED }
        val result = Visibility.assess(folded, line(160.0))
        assertFalse(result.crossedMidline)
        assertTrue(result.frontVisible)
        assertFalse(result.backVisible)
        assertTrue(result.backHidden)
        assertFalse(result.frontHidden)
    }

    // —— ⑧ 折角过中线正面零可见标 frontHidden ——

    @Test
    fun `past midline folded region front hidden`() {
        val folded = FoldRegions.regions(line(300.0)).first { it.kind == FoldRegionKind.FOLDED }
        val result = Visibility.assess(folded, line(300.0))
        assertTrue(result.crossedMidline)
        assertFalse(result.frontVisible)
        assertTrue(result.backVisible)
        assertTrue(result.frontHidden)
        assertFalse(result.backHidden)
    }

    // —— ⑨ 折叠进度随抓取点单调 ——

    @Test
    fun `progress monotonic with grab point in zero one`() {
        val grabs = listOf(50.0, 100.0, 150.0, 200.0, 250.0, 300.0)
        val progress = grabs.map { FoldStats.progressOf(line(it)) }
        assertTrue(progress.all { it >= 0.0 && it <= 1.0 })
        assertTrue(progress.zipWithNext { a, b -> b >= a }.all { it })
        assertTrue(progress.first() > 0.0)
        assertTrue(progress.last() < 1.0)
    }

    // —— ⑩ 正面背面同时可见（中间态）——

    @Test
    fun `front and back both visible in middle state`() {
        val regions = FoldRegions.regions(line(300.0))
        val folded = regions.first { it.kind == FoldRegionKind.FOLDED }
        val unfolded = regions.first { it.kind == FoldRegionKind.UNFOLDED }

        val foldedView = Visibility.assess(folded, line(300.0))
        val unfoldedView = Visibility.assess(unfolded, line(300.0))

        assertTrue(foldedView.backVisible)
        assertTrue(unfoldedView.frontVisible)
    }

    // —— ⑪ 统计与输入一致 ——

    @Test
    fun `stats snapshot matches recorded inputs`() {
        val stats = FoldStats()

        // invalid ×1：页宽为 0。
        stats.recordLine(FoldLine(150.0, 300.0, spineX, 0.0, pageH))
        // clamped ×1：抓取点穿出页沿。
        stats.recordLine(line(500.0))

        // collapsed ×1 + backHidden ×1：零宽折区，未过中线。
        val collapsedRegion = FoldRegion(FoldRegionKind.FOLDED, 0.0, 0.0, 0.0, pageH)
        val foldedBefore = Visibility.assess(collapsedRegion, line(160.0))
        stats.recordRegion(collapsedRegion, foldedBefore)

        // outside ×1：折线外侧点。
        stats.recordMirror(MirrorMap.mirror(FoldPoint(350.0, 100.0), line(160.0)))

        // frontHidden ×1 + 背面可见面积：过中线折起区。
        val foldedPast = FoldRegions.regions(line(300.0)).first { it.kind == FoldRegionKind.FOLDED }
        val pastView = Visibility.assess(foldedPast, line(300.0))
        stats.recordRegion(foldedPast, pastView)

        val snap = stats.snapshot()
        assertEquals(1, snap.invalid)
        assertEquals(1, snap.clamped)
        assertEquals(1, snap.collapsed)
        assertEquals(1, snap.outside)
        assertEquals(1, snap.backHidden)
        assertEquals(1, snap.frontHidden)
        assertEquals(foldedPast.area, snap.backArea, 1e-6)
        assertTrue(snap.frontArea >= 0.0)
        assertEquals(FoldStats.progressOf(line(500.0)), snap.progress, 1e-9)

        assertEquals(FoldStats.Empty, FoldStats().snapshot())
    }
}
