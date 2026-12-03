package io.legado.app.core.sky

import io.legado.app.core.sky.ConstellationLinePlanner.AsterismLabel
import io.legado.app.core.sky.ConstellationLinePlanner.DropReason
import io.legado.app.core.sky.ConstellationLinePlanner.LabelHideReason
import io.legado.app.core.sky.ConstellationLinePlanner.LinePair
import io.legado.app.core.sky.ConstellationLinePlanner.LinePlannerVerdict
import io.legado.app.core.sky.ConstellationLinePlanner.LineStyleTier
import io.legado.app.core.sky.ConstellationLinePlanner.ScreenPoint
import io.legado.app.core.sky.ConstellationLinePlanner.SkyScheme
import io.legado.app.core.sky.ConstellationLinePlanner.SkySegmentVisibility
import io.legado.app.core.sky.ConstellationLinePlanner.StarNode
import io.legado.app.core.sky.ConstellationLinePlanner.Viewport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 连线规划单测：主路径（整段在屏 / 体系样式 / 截断 / 标签锚点 / 稳定序 / 确定性）
 * + 边界（空表、孤儿 id、双出屏、赤经 0/360 折返、负值赤经、极区、fov 0 / 180、缩放越界、
 * 双暗抽稀、暗星降档不断线、标签避让、自环、万星批量、500 段单星官、非法视口 / 缩放）。
 * 断言落到端点 id、线段条数、可见性枚举、标签锚点坐标、稳定序，禁空断言。
 */
class ConstellationLinePlannerTest {

    private fun star(
        id: String,
        ra: Double = 100.0,
        dec: Double = 20.0,
        mag: Double = 3.0,
        asterism: String? = null,
    ) = StarNode(id, ra, dec, mag, asterism)

    private fun pair(a: String, b: String, scheme: SkyScheme = SkyScheme.XINGGUAN) = LinePair(a, b, scheme)

    private fun viewport(ra: Double = 100.0, dec: Double = 20.0, fov: Double = 30.0) = Viewport(ra, dec, fov)

    private fun plan(
        stars: List<StarNode>,
        pairs: List<LinePair>,
        vp: Viewport = viewport(),
        zoom: Double = 1.0,
        screen: Map<String, ScreenPoint> = emptyMap(),
    ) = ConstellationLinePlanner.plan(stars, pairs, vp, zoom, screen)

    private fun asPlanned(v: LinePlannerVerdict): LinePlannerVerdict.Planned {
        assertTrue("应落 Planned 分支，实得 $v", v is LinePlannerVerdict.Planned)
        return v as LinePlannerVerdict.Planned
    }

    // ─────────────────────────── 主路径 ───────────────────────────

    /** 两端在屏内：整段 FULL，星官基准线宽 1.0px、alpha 0.55，PRIMARY 档。 */
    @Test
    fun fullSegmentInsideWindowUsesXingguanStyle() {
        val planned = asPlanned(plan(
            stars = listOf(star("a", 100.0, 20.0), star("b", 101.0, 20.5)),
            pairs = listOf(pair("a", "b")),
        ))
        assertEquals(1, planned.segments.size)
        val seg = planned.segments.first()
        assertEquals(SkySegmentVisibility.FULL, seg.visibility)
        assertEquals("a", seg.fromStarId)
        assertEquals("b", seg.toStarId)
        assertEquals(LineStyleTier.PRIMARY, seg.widthTier)
        assertEquals(LineStyleTier.PRIMARY, seg.alphaTier)
        assertEquals(1.0, seg.baseWidthPx.toDouble(), 1e-9)
        assertEquals(0.55, seg.baseAlpha.toDouble(), 1e-9)
    }

    /** 星座体系基准线宽 0.8px、alpha 0.45（切片-26:55）。 */
    @Test
    fun constellationSchemeUsesThinnerGrayStyle() {
        val planned = asPlanned(plan(
            stars = listOf(star("a"), star("b", 101.0, 20.0)),
            pairs = listOf(pair("a", "b", SkyScheme.CONSTELLATION)),
        ))
        val seg = planned.segments.first()
        assertEquals(SkyScheme.CONSTELLATION, seg.scheme)
        assertEquals(0.8, seg.baseWidthPx.toDouble(), 1e-9)
        assertEquals(0.45, seg.baseAlpha.toDouble(), 1e-9)
    }

    /** 一端在屏内一端出屏：线段 CLIPPED，截断锚点落在窗口边界，不进 dropped。 */
    @Test
    fun oneEndOffscreenSegmentIsClippedToBoundary() {
        val planned = asPlanned(plan(
            stars = listOf(star("a", 100.0, 20.0), star("b", 130.0, 20.0)),
            pairs = listOf(pair("a", "b")),
        ))
        assertEquals(1, planned.segments.size)
        assertEquals(0, planned.dropped.size)
        val seg = planned.segments.first()
        assertEquals(SkySegmentVisibility.CLIPPED, seg.visibility)
        assertEquals("a", seg.from.refId)
        assertEquals("a", seg.fromStarId)
        // 半视场 15°，截断点赤经差应落在 15° 边界上。
        assertEquals(15.0, seg.to.offsetRaDeg.toDouble(), 1e-6)
        assertEquals(0.0, seg.to.offsetDecDeg.toDouble(), 1e-6)
    }

    /** 标签锚点取成员赤经 / 赤纬均值；近景下星官标签可见。 */
    @Test
    fun labelAnchorIsMemberMeanAndVisibleNearZoom() {
        val planned = asPlanned(plan(
            stars = listOf(
                star("a", 100.0, 20.0, asterism = "anju"),
                star("b", 102.0, 22.0, asterism = "anju"),
            ),
            pairs = listOf(pair("a", "b")),
            zoom = 1.0,
        ))
        assertEquals(1, planned.labels.size)
        val label: AsterismLabel = planned.labels.first()
        assertTrue(label.visible)
        assertNull(label.hideReason)
        assertEquals(2, label.memberCount)
        assertEquals(101.0, label.anchorRaDeg.toDouble(), 1e-9)
        assertEquals(21.0, label.anchorDecDeg.toDouble(), 1e-9)
    }

    /** 稳定序：线段与标签顺序跟随入参顺序，不随 id 排序或哈希遍历。 */
    @Test
    fun stableOrderFollowsInputSequence() {
        val stars = (1..4).map { star("s$it", 100.0 + it * 0.2, 20.0) }
        val pairs = listOf(pair("s3", "s4"), pair("s1", "s2"))
        val planned = asPlanned(plan(stars, pairs))
        assertEquals(listOf("s3", "s4"), planned.segments[0].let { listOf(it.fromStarId, it.toStarId) })
        assertEquals(listOf("s1", "s2"), planned.segments[1].let { listOf(it.fromStarId, it.toStarId) })
    }

    /** 确定性：同输入两次规划，线段端点 id 与锚点逐序相等。 */
    @Test
    fun repeatedPlanProducesIdenticalOutput() {
        val stars = listOf(star("a", 100.0, 20.0), star("b", 101.0, 21.0), star("c", 120.0, 30.0))
        val pairs = listOf(pair("a", "b"), pair("b", "c"))
        val first = asPlanned(plan(stars, pairs))
        val second = asPlanned(plan(stars, pairs))
        assertEquals(first.segments.map { it.fromStarId to it.toStarId }, second.segments.map { it.fromStarId to it.toStarId })
        assertEquals(
            first.segments.map { it.to.offsetRaDeg to it.to.offsetDecDeg },
            second.segments.map { it.to.offsetRaDeg to it.to.offsetDecDeg },
        )
    }

    /** 调用方给了屏内坐标：锚点直用，不另算。 */
    @Test
    fun screenCoordinatesAreUsedDirectlyWhenProvided() {
        val planned = asPlanned(plan(
            stars = listOf(star("a"), star("b", 101.0, 20.0)),
            pairs = listOf(pair("a", "b")),
            screen = mapOf("a" to ScreenPoint(120.0, 240.0), "b" to ScreenPoint(130.0, 245.0)),
        ))
        val seg = planned.segments.first()
        assertEquals(120.0, seg.from.screenX!!.toDouble(), 1e-9)
        assertEquals(240.0, seg.from.screenY!!.toDouble(), 1e-9)
        assertEquals(130.0, seg.to.screenX!!.toDouble(), 1e-9)
        assertEquals(245.0, seg.to.screenY!!.toDouble(), 1e-9)
    }

    // ─────────────────────────── 边界与异常 ───────────────────────────

    /** 空星表：落 EmptyCatalog，不产生线段与标签。 */
    @Test
    fun emptyCatalogReturnsEmptyVerdict() {
        val verdict = plan(emptyList(), listOf(pair("x", "y")))
        assertTrue(verdict is LinePlannerVerdict.EmptyCatalog)
    }

    /** 配对引用不存在的星 id：dropped 记 ORPHAN_STAR，线段清单为空。 */
    @Test
    fun orphanStarIdIsDroppedWithReason() {
        val planned = asPlanned(plan(
            stars = listOf(star("a")),
            pairs = listOf(pair("a", "ghost")),
        ))
        assertEquals(0, planned.segments.size)
        assertEquals(1, planned.dropped.size)
        assertEquals(DropReason.ORPHAN_STAR, planned.dropped.first().reason)
    }

    /** 两端均出屏：dropped 记 BOTH_OFFSCREEN。 */
    @Test
    fun bothOffscreenDropped() {
        val planned = asPlanned(plan(
            stars = listOf(star("a", 160.0, 20.0), star("b", 170.0, 25.0)),
            pairs = listOf(pair("a", "b")),
        ))
        assertEquals(0, planned.segments.size)
        assertEquals(DropReason.BOTH_OFFSCREEN, planned.dropped.first().reason)
    }

    /** 赤经 0/360 折返跨越：359° 与 1° 相对 0° 中心都在窗内，角差折回 ±180。 */
    @Test
    fun raWrapAcrossPrimeMeridian() {
        val planned = asPlanned(plan(
            stars = listOf(star("a", 359.0, 0.0), star("b", 1.0, 0.0)),
            pairs = listOf(pair("a", "b")),
            vp = viewport(ra = 0.0, dec = 0.0, fov = 30.0),
        ))
        assertEquals(1, planned.segments.size)
        assertEquals(-1.0, planned.segments.first().from.offsetRaDeg.toDouble(), 1e-9)
        assertEquals(1.0, planned.segments.first().to.offsetRaDeg.toDouble(), 1e-9)
    }

    /** 负值赤经折回 [0,360)，不被当非法坐标剔除，角差折回 -10°。 */
    @Test
    fun negativeRaIsWrappedIntoRange() {
        val planned = asPlanned(plan(
            stars = listOf(star("a", -10.0, 0.0), star("b", 0.0, 0.0)),
            pairs = listOf(pair("a", "b")),
            vp = viewport(ra = 0.0, dec = 0.0, fov = 30.0),
        ))
        assertEquals(1, planned.segments.size)
        assertEquals(-10.0, planned.segments.first().from.offsetRaDeg.toDouble(), 1e-9)
        assertFalse(planned.notes.any { it.contains("非有限值") })
    }

    /** 极区（|赤纬|>89）钳位后参与窗口判断，不崩、不丢。 */
    @Test
    fun polarStarIsAcceptedAfterClamp() {
        val planned = asPlanned(plan(
            stars = listOf(star("a", 0.0, 89.5)),
            pairs = emptyList(),
            vp = viewport(ra = 0.0, dec = 89.0, fov = 30.0),
        ))
        assertTrue(planned.segments.isEmpty())
        assertTrue(planned.notes.any { it.contains("极区") })
    }

    /** 视场角 0：仅中心星入窗，邻星出屏的连线按截断处理，不整段丢弃。 */
    @Test
    fun fovZeroKeepsOnlyCenterStar() {
        val planned = asPlanned(plan(
            stars = listOf(star("a", 100.0, 20.0), star("b", 101.0, 20.0)),
            pairs = listOf(pair("a", "b")),
            vp = viewport(fov = 0.0),
        ))
        assertEquals(1, planned.segments.size)
        assertEquals(SkySegmentVisibility.CLIPPED, planned.segments.first().visibility)
        assertEquals(0, planned.dropped.size)
    }

    /** 视场角 180：全天星点入窗。 */
    @Test
    fun fov180KeepsWholeSky() {
        val planned = asPlanned(plan(
            stars = listOf(star("a", 200.0, -60.0), star("b", 30.0, 70.0)),
            pairs = listOf(pair("a", "b")),
            vp = viewport(fov = 180.0),
        ))
        assertEquals(1, planned.segments.size)
        assertEquals(SkySegmentVisibility.FULL, planned.segments.first().visibility)
    }

    /** 缩放标量越界：钳回 [0,1] 并置 zoomCoerced，不抛异常。 */
    @Test
    fun zoomOutOfRangeIsCoerced() {
        val high = asPlanned(plan(listOf(star("a"), star("b", 101.0, 20.0)), listOf(pair("a", "b")), zoom = 1.7))
        assertTrue(high.zoomCoerced)
        val low = asPlanned(plan(listOf(star("a"), star("b", 101.0, 20.0)), listOf(pair("a", "b")), zoom = -0.3))
        assertTrue(low.zoomCoerced)
    }

    /** 暗星参与连线：降线宽 / 透明度档，线段不断。 */
    @Test
    fun dimStarDowngradesTierWithoutBreakingLine() {
        val planned = asPlanned(plan(
            stars = listOf(star("a", 100.0, 20.0, mag = 2.0), star("b", 101.0, 20.0, mag = 7.0)),
            pairs = listOf(pair("a", "b")),
            zoom = 1.0,
        ))
        assertEquals(1, planned.segments.size)
        val seg = planned.segments.first()
        assertEquals(LineStyleTier.DIMMED, seg.widthTier)
        assertEquals(LineStyleTier.DIMMED, seg.alphaTier)
        assertEquals(1.0 * ConstellationLinePlanner.DIMMED_FACTOR, seg.baseWidthPx, 1e-9)
        assertEquals(0.55 * ConstellationLinePlanner.DIMMED_FACTOR, seg.baseAlpha, 1e-9)
    }

    /** 远景双暗：dropped 记 BOTH_DIM；近景同对线保留只降档。 */
    @Test
    fun bothDimDroppedAtFarZoomKeptNearZoom() {
        val stars = listOf(star("a", 100.0, 20.0, mag = 5.0), star("b", 101.0, 20.0, mag = 5.0))
        val far = asPlanned(plan(stars, listOf(pair("a", "b")), zoom = 0.0))
        assertEquals(0, far.segments.size)
        assertEquals(DropReason.BOTH_DIM, far.dropped.first().reason)

        val nearStars = listOf(star("a", 100.0, 20.0, mag = 7.0), star("b", 101.0, 20.0, mag = 7.0))
        val near = asPlanned(plan(nearStars, listOf(pair("a", "b")), zoom = 1.0))
        assertEquals(1, near.segments.size)
        assertEquals(LineStyleTier.DIMMED, near.segments.first().widthTier)
    }

    /** 标签避让：两星官锚点角间距小于 6°，后者隐藏记 MIN_SPACING。 */
    @Test
    fun labelSuppressedByMinSpacing() {
        val planned = asPlanned(plan(
            stars = listOf(
                star("a", 100.0, 20.0, asterism = "A"),
                star("b", 101.5, 20.0, asterism = "B"),
            ),
            pairs = emptyList(),
            zoom = 1.0,
        ))
        assertEquals(2, planned.labels.size)
        assertTrue(planned.labels[0].visible)
        assertFalse(planned.labels[1].visible)
        assertEquals(LabelHideReason.MIN_SPACING, planned.labels[1].hideReason)
    }

    /** 星官成员全部出屏：标签隐藏记 OFFSCREEN。 */
    @Test
    fun labelOffscreenWhenMembersOutsideViewport() {
        val planned = asPlanned(plan(
            stars = listOf(star("a", 200.0, -60.0, asterism = "far")),
            pairs = emptyList(),
        ))
        assertEquals(1, planned.labels.size)
        assertFalse(planned.labels.first().visible)
        assertEquals(LabelHideReason.OFFSCREEN, planned.labels.first().hideReason)
    }

    /** 自环连线：两端同一星 id，dropped 记 SELF_LOOP。 */
    @Test
    fun selfLoopPairIsDropped() {
        val planned = asPlanned(plan(listOf(star("a")), listOf(pair("a", "a"))))
        assertEquals(0, planned.segments.size)
        assertEquals(DropReason.SELF_LOOP, planned.dropped.first().reason)
    }

    /** 万星批量：确定性可复现，不崩不抛。 */
    @Test
    fun batchTenThousandStarsDeterministic() {
        val stars = (0 until 10_000).map { i ->
            val ra = (i * 137.5) % 360.0
            val dec = ((i * 0.37) % 180.0) - 90.0
            star("s$i", ra, dec, mag = 4.0)
        }
        val pairs = (0 until 500).map { i -> pair("s$i", "s${i + 1}") }
        val first = asPlanned(plan(stars, pairs, vp = viewport(fov = 180.0), zoom = 1.0))
        val second = asPlanned(plan(stars, pairs, vp = viewport(fov = 180.0), zoom = 1.0))
        assertEquals(first.segments.size, second.segments.size)
        assertEquals(first.segments.map { it.fromStarId }, second.segments.map { it.fromStarId })
    }

    /** 单星官 500 段：链式配对全部在屏，线段条数与顺序稳定。 */
    @Test
    fun singleAsterismFiveHundredSegments() {
        val stars = (0..500).map { i -> star("s$i", 100.0, 20.0 + i * 0.01, mag = 1.0, asterism = "chain") }
        val pairs = (0 until 500).map { i -> pair("s$i", "s${i + 1}") }
        val planned = asPlanned(plan(stars, pairs, zoom = 1.0))
        assertEquals(500, planned.segments.size)
        assertEquals("s0", planned.segments.first().fromStarId)
        assertEquals("s500", planned.segments.last().toStarId)
    }

    /** 视口中心非有限值：落 InvalidViewport。 */
    @Test
    fun nonFiniteViewportReturnsInvalidViewport() {
        val verdict = plan(
            listOf(star("a")),
            emptyList(),
            viewport(ra = Double.NaN, dec = 20.0),
        )
        assertTrue(verdict is LinePlannerVerdict.InvalidViewport)
    }

    /** 缩放标量非有限值：落 InvalidZoom。 */
    @Test
    fun nonFiniteZoomReturnsInvalidZoom() {
        val verdict = plan(listOf(star("a")), emptyList(), zoom = Double.POSITIVE_INFINITY)
        assertTrue(verdict is LinePlannerVerdict.InvalidZoom)
    }
}
