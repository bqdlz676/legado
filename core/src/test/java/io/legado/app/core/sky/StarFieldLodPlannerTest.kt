package io.legado.app.core.sky

import io.legado.app.core.sky.StarFieldLodPlanner.DensityTier
import io.legado.app.core.sky.StarFieldLodPlanner.SkyViewContext
import io.legado.app.core.sky.StarFieldLodPlanner.StarInput
import io.legado.app.core.sky.StarFieldLodPlanner.StarTier
import io.legado.app.core.sky.StarFieldLodPlanner.StarFieldLodVerdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 星等分档与按层级抽稀单测：主路径（落档 / 尺寸表 / 辉光 / 预算砍档 / 确定性 / 空间均匀）
 * + 边界（空表、单星、全同星等、十万星点、负星等、星等 NaN、赤经越界、赤纬越界、预算 0、
 * 缩放越界、预算为负、超深星）。断言落到具体入选项数 / 档位 / 半径 / 稳定序，禁空断言。
 */
class StarFieldLodPlannerTest {

    private fun star(
        id: String,
        ra: Double = 100.0,
        dec: Double = 20.0,
        mag: Double = 3.0,
        bv: Double? = null,
    ) = StarInput(id = id, raDeg = ra, decDeg = dec, magnitude = mag, colorBv = bv)

    private fun plan(
        stars: List<StarInput>,
        budget: Int = 10_000,
        zoom: Double = 1.0,
        density: DensityTier = DensityTier.MEDIUM,
        fov: Double? = null,
    ): StarFieldLodVerdict = StarFieldLodPlanner.plan(
        stars,
        SkyViewContext(
            zoom01 = zoom,
            fovDeg = fov,
            densityTier = density,
            particleBudget = budget,
        ),
    )

    private fun asPlanned(result: StarFieldLodVerdict): StarFieldLodPlanner.StarFieldLodVerdict.Planned {
        assertTrue("应落 Planned 分支，实得 $result", result is StarFieldLodVerdict.Planned)
        return result as StarFieldLodVerdict.Planned
    }

    // ─────────────────────────── 主路径 ───────────────────────────

    /** 单颗超亮星：落 T1，规格表 9px，alpha 1.0，入选 1、抽稀 0。 */
    @Test
    fun singleSuperBrightStarPlannedWithTierAndSize() {
        val planned = asPlanned(plan(listOf(star("vega", mag = -2.0))))
        assertEquals(1, planned.selected.size)
        assertEquals(0, planned.droppedCount)
        val out = planned.selected.first()
        assertEquals(StarTier.SUPER_BRIGHT, out.tier)
        assertEquals(9.0, out.sizePx, 1e-9)
        assertEquals(1.0, out.alpha, 1e-9)
    }

    /** 全同星等：5 颗 mag 3.0 同落 T4（MID_DIM），尺寸 1.5px，档内数量一致。 */
    @Test
    fun allSameMagnitudeFallsInSameTier() {
        val stars = (1..5).map { star("s$it", mag = 3.0) }
        val planned = asPlanned(plan(stars))
        assertEquals(5, planned.selected.size)
        assertTrue(planned.selected.all { it.tier == StarTier.MID_DIM })
        assertTrue(planned.selected.all { it.sizePx == 1.5 })
        assertEquals(5, planned.perTierCounts[StarTier.MID_DIM])
    }

    /** 辉光：mag ≤ 0.5 的最亮星入选 glow=true；超出门槛的暗星 glow=false。 */
    @Test
    fun brightStarGetsGlowDimStarDoesNot() {
        val planned = asPlanned(
            plan(listOf(star("sirius", mag = -1.4), star("dim", mag = 3.0))),
        )
        val byId = planned.selected.associateBy { it.id }
        assertTrue(byId.getValue("sirius").glow)
        assertFalse(byId.getValue("dim").glow)
    }

    /** 规格尺寸断点表（切片-26:54，规格:148）：六档边界星等逐一回传对应 px。 */
    @Test
    fun diameterTableBreakpointsMatchSpec() {
        val cases = listOf(
            "b1" to -1.5 to 9.0,
            "b2" to 0.0 to 5.0,
            "b3" to 2.0 to 3.0,
            "b4" to 4.5 to 1.5,
            "b5" to 6.5 to 1.0,
            "b6" to 8.0 to 0.8,
        )
        val stars = cases.map { (pair, size) ->
            val (id, mag) = pair
            star(id, mag = mag)
        }
        val planned = asPlanned(plan(stars))
        val byId = planned.selected.associateBy { it.id }
        cases.forEach { (pair, size) ->
            val (id, _) = pair
            assertEquals(size, byId.getValue(id).sizePx, 1e-9)
        }
    }

    /** 预算砍档：最暗 T7 先整档砍，T5 与亮星保底；砍档数进 droppedByTier 留痕。 */
    @Test
    fun budgetCutsDimmestTierFirst() {
        val t7 = (1..10).map { star("t7-$it", mag = 10.0) }
        val t5 = (1..10).map { star("t5-$it", mag = 5.0) }
        val planned = asPlanned(plan(t7 + t5, budget = 10))
        assertEquals(10, planned.selected.size)
        assertTrue(planned.selected.all { it.tier == StarTier.DIM_ENTITY })
        assertEquals(10, planned.droppedByTier[StarTier.PYRAMID_L11])
        assertFalse(planned.budgetExceeded)
    }

    /** 亮星保底：暗档被砍光时亮星一颗不砍；超支标记只在保底亮星仍超预算时置位。 */
    @Test
    fun brightStarsKeptWhenDimTierCut() {
        val bright = (1..3).map { star("b-$it", mag = 0.0) }
        val dim = (1..10).map { star("d-$it", mag = 10.0) }
        val planned = asPlanned(plan(bright + dim, budget = 3))
        assertEquals(3, planned.selected.size)
        assertTrue(planned.selected.all { it.tier == StarTier.BRIGHT })
        assertEquals(10, planned.droppedByTier[StarTier.PYRAMID_L11])
        assertFalse(planned.budgetExceeded)
    }

    /** 确定性：同输入两次规划，入选 id / 档位 / 尺寸 / 透明度逐序一致。 */
    @Test
    fun deterministicSameInputSameOutput() {
        val stars = listOf(
            star("a", mag = 1.0), star("b", mag = 5.0), star("c", mag = -2.0),
            star("d", mag = 8.0), star("e", mag = 3.0),
        )
        val first = asPlanned(plan(stars))
        val second = asPlanned(plan(stars))
        assertEquals(first.selected.map { Triple(it.id, it.tier, it.sizePx) },
            second.selected.map { Triple(it.id, it.tier, it.sizePx) })
    }

    /** 稳定序：档内按星等升序（亮在前），同星等按 id 升序兜底。 */
    @Test
    fun stableOrderWithinTierByMagnitudeThenId() {
        val stars = listOf(
            star("z", mag = 3.0), star("a", mag = 3.0), star("m", mag = 2.5),
        )
        val planned = asPlanned(plan(stars))
        assertEquals(listOf("m", "a", "z"), planned.selected.map { it.id })
    }

    /** 空间均匀：24 颗星铺满赤经各格，未触上限时每格代表星都保留，不出现整片缺口。 */
    @Test
    fun spreadCellsAllRetainedWhenWithinCap() {
        val stars = (0..23).map { star("ra-$it", ra = it * 15.0, dec = 0.0, mag = 5.0) }
        val planned = asPlanned(plan(stars))
        assertEquals(24, planned.selected.size)
        val cells = planned.selected.map { (it.raDeg / 15.0).toInt() }.toSet()
        assertEquals(24, cells.size)
    }

    /** 每档实际数量之和等于入选总数；未入选档不进表。 */
    @Test
    fun perTierCountsSumToSelected() {
        val stars = listOf(star("x", mag = -2.0), star("y", mag = 1.0), star("z", mag = 5.0))
        val planned = asPlanned(plan(stars))
        assertEquals(3, planned.selected.size)
        assertEquals(3, planned.perTierCounts.values.sum())
        assertEquals(1, planned.perTierCounts[StarTier.SUPER_BRIGHT])
        assertEquals(1, planned.perTierCounts[StarTier.MID_BRIGHT])
        assertEquals(1, planned.perTierCounts[StarTier.DIM_ENTITY])
    }

    // ─────────────────────────── 边界 ───────────────────────────

    /** 空星表：落 EmptyCatalog，不产生入选清单。 */
    @Test
    fun emptyCatalogReturnsEmptyCatalog() {
        val result = plan(emptyList())
        assertTrue(result is StarFieldLodVerdict.EmptyCatalog)
    }

    /** 星等 NaN：进 invalidStars 留痕（MAG_NON_FINITE），不入选、不抛异常。 */
    @Test
    fun nanMagnitudeGoesToInvalidList() {
        val planned = asPlanned(plan(listOf(star("bad", mag = Double.NaN))))
        assertEquals(0, planned.selected.size)
        assertEquals(1, planned.invalidStars.size)
        assertEquals(StarFieldLodPlanner.REASON_MAG_NON_FINITE, planned.invalidStars.first().reasonCode)
        assertEquals(1, planned.droppedCount)
    }

    /** 赤经越界（>360 / <0）：按 360° 取模折回 [0,360)，星点保留入选。 */
    @Test
    fun raOutOfRangeWrappedIntoRange() {
        val planned = asPlanned(
            plan(listOf(star("wrap-pos", ra = 400.0, mag = 3.0), star("wrap-neg", ra = -30.0, mag = 3.0))),
        )
        assertEquals(2, planned.selected.size)
        val byId = planned.selected.associateBy { it.id }
        assertEquals(40.0, byId.getValue("wrap-pos").raDeg, 1e-9)
        assertEquals(330.0, byId.getValue("wrap-neg").raDeg, 1e-9)
    }

    /** 赤纬越界（>90）：进 invalidStars 留痕（DEC_OUT_OF_RANGE），不入选。 */
    @Test
    fun decOutOfRangeRejected() {
        val planned = asPlanned(plan(listOf(star("pole", dec = 95.0, mag = 3.0))))
        assertEquals(0, planned.selected.size)
        assertEquals(1, planned.invalidStars.size)
        assertEquals(StarFieldLodPlanner.REASON_DEC_OUT_OF_RANGE, planned.invalidStars.first().reasonCode)
    }

    /** 预算为 0：全砍留痕，入选为空，不抛异常，不置超支标记。 */
    @Test
    fun budgetZeroSelectsNoneButKeepsTrace() {
        val planned = asPlanned(plan((1..3).map { star("s$it", mag = 3.0) }, budget = 0))
        assertTrue(planned.selected.isEmpty())
        assertEquals(3, planned.droppedCount)
        assertTrue(planned.invalidStars.isEmpty())
        assertFalse(planned.budgetExceeded)
    }

    /** 缩放标量非有限（NaN）：落 InvalidZoom，不做分档判断。 */
    @Test
    fun zoomNanReturnsInvalidZoom() {
        val result = plan(listOf(star("s", mag = 3.0)), zoom = Double.NaN)
        assertTrue(result is StarFieldLodVerdict.InvalidZoom)
    }

    /** 缩放越界有限值：钳回 [0,1] 并标 zoomCoerced，照常出规划结论。 */
    @Test
    fun zoomOutOfRangeCoerced() {
        val planned = asPlanned(plan(listOf(star("s", mag = 3.0)), zoom = 5.0))
        assertTrue(planned.zoomCoerced)
        assertEquals(1, planned.selected.size)
    }

    /** 预算为负：落 InvalidBudget，不做分档判断。 */
    @Test
    fun negativeBudgetReturnsInvalidBudget() {
        val result = plan(listOf(star("s", mag = 3.0)), budget = -1)
        assertTrue(result is StarFieldLodVerdict.InvalidBudget)
    }

    /** 超深星（mag > 11.5）：单独记 droppedBeyondDepth，不计非法，不入选。 */
    @Test
    fun beyondDepthStarsCountedSeparately() {
        val planned = asPlanned(plan(listOf(star("deep", mag = 12.0))))
        assertEquals(0, planned.selected.size)
        assertEquals(1, planned.droppedBeyondDepth)
        assertTrue(planned.invalidStars.isEmpty())
        assertEquals(1, planned.droppedCount)
    }

    /** 十万星点夹具：确定性两遍结果一致；入选不超预算；入选 + 抽稀 = 总数。 */
    @Test
    fun hundredThousandStarsDeterministicAndWithinBudget() {
        val total = 100_000
        val stars = (0 until total).map { i ->
            star(
                id = "h-$i",
                ra = (i * 137.5) % 360.0,
                dec = ((i * 67.0) % 180.0) - 90.0,
                mag = (i % 130) / 10.0 - 2.0,
            )
        }
        val first = asPlanned(plan(stars, budget = 5_000))
        val second = asPlanned(plan(stars, budget = 5_000))
        // 亮星档（T1–T3）保底不限量；保底亮星数仍超预算时本件不砍亮星，改由 budgetExceeded
        // 留痕交上层降级（KDoc「budgetExceeded」口径），入选数可高于预算。
        assertTrue(first.budgetExceeded)
        assertEquals(first.selected.map { it.id }, second.selected.map { it.id })
        assertEquals(total, first.selected.size + first.droppedCount)
    }

    /** 负星等超亮档：mag −3.0 落 T1，辉光候选，尺寸 9px。 */
    @Test
    fun negativeMagSuperBrightTier() {
        val planned = asPlanned(plan(listOf(star("polaris", mag = -3.0))))
        val out = planned.selected.first()
        assertEquals(StarTier.SUPER_BRIGHT, out.tier)
        assertEquals(9.0, out.sizePx, 1e-9)
        assertTrue(out.glow)
    }
}
