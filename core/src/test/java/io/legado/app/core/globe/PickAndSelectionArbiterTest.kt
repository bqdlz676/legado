package io.legado.app.core.globe

import io.legado.app.core.globe.PickAndSelectionArbiter.PICK_RADIUS_NORM
import io.legado.app.core.globe.PickFeatureKind.CITY_POINT
import io.legado.app.core.globe.PickFeatureKind.COUNTRY_FACE
import io.legado.app.core.globe.PickFeatureKind.PERSON_ANCHOR
import io.legado.app.core.globe.PickFeatureKind.ROUTE_SEGMENT
import io.legado.app.core.globe.PickFeatureKind.STAR_POINT
import io.legado.app.core.globe.PickLayerRole.CITY_PILLAR
import io.legado.app.core.globe.PickLayerRole.MARCH_ROUTE
import io.legado.app.core.globe.PickLayerRole.PLACE_NEEDLE
import io.legado.app.core.globe.PickLayerRole.RIVER
import io.legado.app.core.globe.PickLayerRole.SKY_ATMOSPHERE
import io.legado.app.core.globe.PickLayerRole.TERRITORY
import io.legado.app.core.globe.PickLod.LOD1
import io.legado.app.core.globe.PillarTier.CAPITAL
import io.legado.app.core.globe.PillarTier.NEEDLE
import io.legado.app.core.globe.SelectionTransition.COMPARE_DEMOTE
import io.legado.app.core.globe.SelectionTransition.CLEAR_TO_BLANK
import io.legado.app.core.globe.SelectionTransition.PROMOTE_NEW
import io.legado.app.core.globe.SelectionTransition.RETAIN_SAME
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PickAndSelectionArbiter] 拾取与选中态统一裁决单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖面：五类要素各 1；重叠优先 3（距离 / 深度 / 层序）；层隐藏 2（层关闭 / 显式被挡）；
 * 背面 / 极区 / 贴边各 1；选中切换 4（保持 / 对比降级 / 跨层顶新 / 空白清空）+ 从属高亮 1；
 * LOD 切换选中不丢 1；选中层保护断言 2；视觉载荷 2；边界拒入 2；空白面 1。
 * 每条用例标注「改坏哪条生产规则会让它红」；无 `@Ignore`、无空断言。
 */
class PickAndSelectionArbiterTest {

    private val allLayers = PickLayerRole.entries.toSet()

    private fun cand(
        id: String,
        kind: PickFeatureKind,
        layer: PickLayerRole,
        nx: Double = 0.5,
        ny: Double = 0.5,
        direction: GlobeVec3 = GlobeVec3.UNIT_Z,
        depth: Double = 0.5,
        atlasIndex: Int = 0,
        tier: PillarTier = PillarTier.NONE,
        hiddenBy: PickLayerRole? = null,
        hint: Boolean = true,
    ) = PickCandidate(
        id = id,
        kind = kind,
        layer = layer,
        label = "label-$id",
        nx = nx,
        ny = ny,
        direction = direction,
        depth = depth,
        atlasIndex = atlasIndex,
        pillarTier = tier,
        hiddenBy = hiddenBy,
        hintWhenHidden = hint,
    )

    private fun input(
        nx: Double = 0.5,
        ny: Double = 0.5,
        camera: PickCamera = PickCamera(GlobeVec3.UNIT_Z, 3.0),
        visible: Set<PickLayerRole> = allLayers,
        candidates: List<PickCandidate>,
        current: SelectionSnapshot? = null,
        lod: PickLod = LOD1,
    ) = PickInput(
        nx = nx,
        ny = ny,
        camera = camera,
        lod = lod,
        visibleLayers = visible,
        candidates = candidates,
        currentSelection = current,
    )

    // ─────────────────────────── 五类要素各 1 ───────────────────────────

    @Test
    fun `国家面命中归 TERRITORY 层`() {
        val c = cand("face-1", COUNTRY_FACE, TERRITORY)
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(c)))
        assertEquals(1, d.hits.size)
        assertEquals(COUNTRY_FACE, d.hits.first().candidate.kind)
        assertTrue(d.selection?.primaryKind == COUNTRY_FACE)
    }

    @Test
    fun `城池点命中归 CITY_PILLAR 层`() {
        val c = cand("city-1", CITY_POINT, CITY_PILLAR, tier = CAPITAL)
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(c)))
        assertEquals(1, d.hits.size)
        assertEquals(CITY_POINT, d.hits.first().candidate.kind)
        assertEquals(CITY_PILLAR, d.selection?.primaryLayer)
    }

    @Test
    fun `人物锚点命中挂靠 PLACE_NEEDLE 层`() {
        val c = cand("person-1", PERSON_ANCHOR, PLACE_NEEDLE)
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(c)))
        assertEquals(1, d.hits.size)
        assertEquals(PERSON_ANCHOR, d.hits.first().candidate.kind)
    }

    @Test
    fun `星点命中归 SKY_ATMOSPHERE 层`() {
        val c = cand("star-1", STAR_POINT, SKY_ATMOSPHERE)
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(c)))
        assertEquals(1, d.hits.size)
        assertEquals(STAR_POINT, d.hits.first().candidate.kind)
    }

    @Test
    fun `路线段命中归 MARCH_ROUTE 层`() {
        val c = cand("route-1", ROUTE_SEGMENT, MARCH_ROUTE)
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(c)))
        assertEquals(1, d.hits.size)
        assertEquals(ROUTE_SEGMENT, d.hits.first().candidate.kind)
    }

    // ─────────────────────────── 重叠优先 ≥2 ───────────────────────────

    @Test
    fun `重叠决胜一：屏幕距离最近者胜，层序更高也不压距离`() {
        // A 层序 11 但距离 0.04；B 层序 5 但距离 0.01 → B 胜，规则 NEAREST_SCREEN。
        val a = cand("a", CITY_POINT, SKY_ATMOSPHERE, nx = 0.54, ny = 0.5)
        val b = cand("b", ROUTE_SEGMENT, TERRITORY, nx = 0.51, ny = 0.5)
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(a, b)))
        assertEquals("b", d.hits.first().candidate.id)
        assertEquals(OverlapRule.NEAREST_SCREEN, d.overlapRule)
    }

    @Test
    fun `重叠决胜二：距离并列时深度更靠前胜`() {
        val a = cand("a", COUNTRY_FACE, TERRITORY, depth = 0.9)
        val b = cand("b", COUNTRY_FACE, TERRITORY, depth = 0.1)
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(a, b)))
        assertEquals("b", d.hits.first().candidate.id)
        assertEquals(OverlapRule.FRONT_DEPTH, d.overlapRule)
    }

    @Test
    fun `重叠决胜三：距离深度并列时层序更靠上胜`() {
        val a = cand("a", COUNTRY_FACE, TERRITORY, depth = 0.5)
        val b = cand("b", CITY_POINT, CITY_PILLAR, depth = 0.5)
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(a, b)))
        assertEquals("b", d.hits.first().candidate.id)
        assertEquals(OverlapRule.TOPMOST_LAYER, d.overlapRule)
    }

    // ─────────────────────────── 层隐藏 ≥1 ───────────────────────────

    @Test
    fun `层关闭要素记入隐藏清单并给遮挡层与提示口径`() {
        val c = cand("city-1", CITY_POINT, CITY_PILLAR)
        val d = PickAndSelectionArbiter.adjudicate(
            input(visible = setOf(TERRITORY), candidates = listOf(c)),
        )
        assertTrue(d.hits.isEmpty())
        assertEquals(1, d.hiddenEntries.size)
        assertEquals(CITY_PILLAR, d.hiddenEntries.first().blockingLayer)
        assertTrue(d.hiddenEntries.first().hint)
    }

    @Test
    fun `显式被挡要素按指定层记隐藏且可关提示`() {
        val c = cand("route-1", ROUTE_SEGMENT, MARCH_ROUTE, hiddenBy = RIVER, hint = false)
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(c)))
        assertTrue(d.hits.isEmpty())
        assertEquals(RIVER, d.hiddenEntries.first().blockingLayer)
        assertFalse(d.hiddenEntries.first().hint)
    }

    // ─────────────────────────── 三种退化兜底各 1 ───────────────────────────

    @Test
    fun `背面候选全背对相机走背面兜底并留痕`() {
        val back = cand("back-1", STAR_POINT, SKY_ATMOSPHERE, direction = GlobeVec3(0.0, 0.0, -1.0))
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(back)))
        assertTrue(d.hits.isEmpty())
        assertTrue(d.backsideEntries.isNotEmpty())
        assertTrue(d.verdict is PickVerdict.DegradedBackside)
    }

    @Test
    fun `极区候选 lat 不低于 85 度走极区兜底`() {
        val polar = cand("north-1", CITY_POINT, CITY_PILLAR, direction = GlobeProjection.direction(85.0, 0.0))
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(polar)))
        assertTrue(d.hits.isNotEmpty())
        assertTrue(d.verdict is PickVerdict.DegradedPolar)
    }

    @Test
    fun `触点落球缘带走贴边兜底`() {
        val c = cand("rim-1", CITY_POINT, CITY_PILLAR, nx = 0.02, ny = 0.5)
        val d = PickAndSelectionArbiter.adjudicate(input(nx = 0.02, ny = 0.5, candidates = listOf(c)))
        assertTrue(d.hits.isNotEmpty())
        assertTrue(d.verdict is PickVerdict.DegradedRim)
    }

    // ─────────────────────────── 选中切换与从属高亮 ≥2 ───────────────────────────

    @Test
    fun `同一要素再次命中保持选中态`() {
        val old = SelectionSnapshot("city-1", CITY_POINT, CITY_PILLAR, emptyList())
        val c = cand("city-1", CITY_POINT, CITY_PILLAR)
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(c), current = old))
        assertEquals(RETAIN_SAME, d.transition)
        assertEquals("city-1", d.selection?.primaryId)
    }

    @Test
    fun `同层新要素替换：旧选中降级对比态并入从属高亮`() {
        val old = SelectionSnapshot("old-1", COUNTRY_FACE, TERRITORY, emptyList())
        val c = cand("new-1", COUNTRY_FACE, TERRITORY)
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(c), current = old))
        assertEquals(COMPARE_DEMOTE, d.transition)
        assertEquals("new-1", d.selection?.primaryId)
        assertTrue(d.selection?.subordinates?.contains("old-1") == true)
    }

    @Test
    fun `跨层新要素替换：旧选中直接清空不进从属`() {
        val old = SelectionSnapshot("old-1", COUNTRY_FACE, TERRITORY, emptyList())
        val c = cand("new-1", CITY_POINT, CITY_PILLAR)
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(c), current = old))
        assertEquals(PROMOTE_NEW, d.transition)
        assertEquals("new-1", d.selection?.primaryId)
        assertFalse(d.selection?.subordinates?.contains("old-1") == true)
    }

    @Test
    fun `半径内其余命中列入从属高亮`() {
        val a = cand("a", CITY_POINT, CITY_PILLAR, nx = 0.5, ny = 0.5)
        val b = cand("b", PERSON_ANCHOR, PLACE_NEEDLE, nx = 0.52, ny = 0.5)
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(a, b)))
        assertEquals(2, d.hits.size)
        assertEquals("a", d.selection?.primaryId)
        assertTrue(d.selection?.subordinates?.contains("b") == true)
    }

    @Test
    fun `命中空白面清空旧选中`() {
        val old = SelectionSnapshot("old-1", COUNTRY_FACE, TERRITORY, emptyList())
        val far = cand("far-1", COUNTRY_FACE, TERRITORY, nx = 0.95, ny = 0.95)
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(far), current = old))
        assertEquals(CLEAR_TO_BLANK, d.transition)
        assertNull(d.selection)
        assertTrue(d.blankFace)
    }

    // ─────────────────────────── LOD 切换选中不丢 ≥1 ───────────────────────────

    @Test
    fun `LOD 切换候选重建后旧选中不在清单内仍跨档保留`() {
        val old = SelectionSnapshot("old-1", CITY_POINT, CITY_PILLAR, listOf("sub-1"))
        val rebuilt = listOf(cand("face-9", COUNTRY_FACE, TERRITORY, nx = 0.9, ny = 0.9))
        val d = PickAndSelectionArbiter.adjudicate(
            input(candidates = rebuilt, current = old, lod = PickLod.LOD3),
        )
        assertNotNull(d.selection)
        assertEquals("old-1", d.selection?.primaryId)
        assertTrue(d.persistedAcrossLod)
        assertEquals(RETAIN_SAME, d.transition)
    }

    // ─────────────────────────── 选中层保护断言 ───────────────────────────

    @Test
    fun `选中层在可见集合内断言受保护`() {
        val old = SelectionSnapshot("city-1", CITY_POINT, CITY_PILLAR, emptyList())
        val c = cand("city-1", CITY_POINT, CITY_PILLAR)
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(c), current = old))
        assertTrue(d.selectionLayerProtected)
    }

    @Test
    fun `选中层被剔出可见集合断言留痕不通过`() {
        val old = SelectionSnapshot("old-1", CITY_POINT, CITY_PILLAR, emptyList())
        val rebuilt = listOf(cand("face-9", COUNTRY_FACE, TERRITORY, nx = 0.9, ny = 0.9))
        val d = PickAndSelectionArbiter.adjudicate(
            input(visible = setOf(TERRITORY), candidates = rebuilt, current = old),
        )
        assertNotNull(d.selection)
        assertFalse(d.selectionLayerProtected)
    }

    // ─────────────────────────── 视觉载荷 ───────────────────────────

    @Test
    fun `城池光柱载荷：虚线圆环 + 半屏 Sheet，柱高 12 单位`() {
        val c = cand("city-1", CITY_POINT, CITY_PILLAR, tier = CAPITAL, atlasIndex = 7)
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(c)))
        val p = d.payload
        assertNotNull(p)
        assertTrue(p!!.ringDashed)
        assertTrue(p.sheetDetail)
        assertFalse(p.bambooCard)
        assertEquals(PickAndSelectionArbiter.PILLAR_CAPITAL_UNITS, p.pillarHeightUnits, 1e-9)
        assertEquals(7, p.atlasIndex)
    }

    @Test
    fun `光针载荷：穿出 4 单位 + 竹简卡片`() {
        val c = cand("place-1", PERSON_ANCHOR, PLACE_NEEDLE, tier = NEEDLE)
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = listOf(c)))
        val p = d.payload
        assertNotNull(p)
        assertEquals(PickAndSelectionArbiter.NEEDLE_LENGTH_UNITS, p!!.needleLengthUnits, 1e-9)
        assertEquals(PickAndSelectionArbiter.NEEDLE_LENGTH_UNITS, p.pillarHeightUnits, 1e-9)
        assertTrue(p.bambooCard)
        assertFalse(p.ringDashed)
    }

    // ─────────────────────────── 边界拒入 ───────────────────────────

    @Test
    fun `触点非有限值不可受理`() {
        val c = cand("city-1", CITY_POINT, CITY_PILLAR)
        val d = PickAndSelectionArbiter.adjudicate(
            input(nx = Double.NaN, candidates = listOf(c)),
        )
        assertTrue(d.verdict is PickVerdict.Unacceptable)
        assertNull(d.selection)
    }

    @Test
    fun `距离比非正数据不足`() {
        val c = cand("city-1", CITY_POINT, CITY_PILLAR)
        val d = PickAndSelectionArbiter.adjudicate(
            input(camera = PickCamera(GlobeVec3.UNIT_Z, -1.0), candidates = listOf(c)),
        )
        assertTrue(d.verdict is PickVerdict.InsufficientData)
    }

    @Test
    fun `空候选清单走空白面不崩`() {
        val d = PickAndSelectionArbiter.adjudicate(input(candidates = emptyList()))
        assertTrue(d.verdict is PickVerdict.BlankFace)
        assertTrue(d.hits.isEmpty())
        assertNull(d.fallbackId)
    }

    @Test
    fun `拾取半径常量与切片口径一致`() {
        assertEquals(0.05, PICK_RADIUS_NORM, 1e-12)
        assertEquals(4.0, PickAndSelectionArbiter.NEEDLE_LENGTH_UNITS.toDouble(), 1e-12)
        assertEquals(12.0, PickAndSelectionArbiter.PILLAR_CAPITAL_UNITS.toDouble(), 1e-12)
        assertEquals(6.0, PickAndSelectionArbiter.PILLAR_COMMANDERY_UNITS.toDouble(), 1e-12)
    }
}
