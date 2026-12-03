package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 经纬网密度分级与抽稀裁决单测：档位间隔 / 条数、线宽档、透明度数值、极点跳过清单、
 * 预算抽稀留痕、边界拒入、连续求值确定性。断言全部落到具体数值与枚举，不做空断言。
 */
class GraticuleDensityResolverTest {

    private fun request(
        zoom: Int? = 2,
        ratio: Double? = null,
        fov: Double = 60.0,
        width: Int = 600,
        height: Int = 1000,
        sky: Boolean = false,
        lowEnd: Boolean = false,
        budget: Int = GraticuleDensityResolver.DEFAULT_BUDGET,
    ) = GraticuleRequest(
        zoomLevel = zoom,
        cameraRatio = ratio,
        fovDeg = fov,
        widthPx = width,
        heightPx = height,
        skyMode = sky,
        lowEndDevice = lowEnd,
        budget = budget,
    )

    private fun planned(req: GraticuleRequest): GraticuleResult.Planned =
        GraticuleDensityResolver.resolve(req) as GraticuleResult.Planned

    private fun reason(req: GraticuleRequest): GraticuleInsufficientReason =
        (GraticuleDensityResolver.resolve(req) as GraticuleResult.InsufficientData).reason

    @Test
    fun `zoom 0 far tier 30 degrees 12 meridians 5 parallels`() {
        val p = planned(request(zoom = 0))
        assertEquals(GraticuleDensityTier.FAR, p.tier)
        assertEquals(30, p.meridianIntervalDeg)
        assertEquals(30, p.parallelIntervalDeg)
        assertEquals(12, p.meridianCount)
        assertEquals(5, p.parallelCount)
        assertEquals(LineWidthTier.MEDIUM, p.lineWidth)
    }

    @Test
    fun `zoom 1 mid tier 15 degrees 24 meridians 11 parallels`() {
        val p = planned(request(zoom = 1))
        assertEquals(GraticuleDensityTier.MID, p.tier)
        assertEquals(15, p.meridianIntervalDeg)
        assertEquals(24, p.meridianCount)
        assertEquals(11, p.parallelCount)
        assertEquals(LineWidthTier.THIN, p.lineWidth)
    }

    @Test
    fun `zoom 2 near tier 10 degrees 36 meridians 17 parallels`() {
        val p = planned(request(zoom = 2))
        assertEquals(GraticuleDensityTier.NEAR, p.tier)
        assertEquals(10, p.meridianIntervalDeg)
        assertEquals(36, p.meridianCount)
        assertEquals(17, p.parallelCount)
        assertEquals(LineWidthTier.THIN, p.lineWidth)
    }

    @Test
    fun `zoom 3 detail tier 5 degrees 72 meridians 35 parallels`() {
        val p = planned(request(zoom = 3))
        assertEquals(GraticuleDensityTier.DETAIL, p.tier)
        assertEquals(5, p.meridianIntervalDeg)
        assertEquals(72, p.meridianCount)
        assertEquals(35, p.parallelCount)
        assertEquals(LineWidthTier.HAIRLINE, p.lineWidth)
    }

    @Test
    fun `zoom 4 max tier 2 degrees 180 meridians 89 parallels`() {
        val p = planned(request(zoom = 4, budget = 1000))
        assertEquals(GraticuleDensityTier.MAX, p.tier)
        assertEquals(2, p.meridianIntervalDeg)
        assertEquals(180, p.meridianCount)
        assertEquals(89, p.parallelCount)
    }

    @Test
    fun `zoom 9 closest tier 1 degree 360 meridians 179 parallels with wide budget`() {
        val p = planned(request(zoom = 9, budget = 1000))
        assertEquals(GraticuleDensityTier.CLOSEST, p.tier)
        assertEquals(1, p.meridianIntervalDeg)
        assertEquals(360, p.meridianCount)
        assertEquals(179, p.parallelCount)
    }

    @Test
    fun `distance ratio bands map far mid near`() {
        assertEquals(GraticuleDensityTier.FAR, planned(request(zoom = null, ratio = 4.0)).tier)
        assertEquals(GraticuleDensityTier.MID, planned(request(zoom = null, ratio = 2.0)).tier)
        assertEquals(GraticuleDensityTier.NEAR, planned(request(zoom = null, ratio = 0.5)).tier)
    }

    @Test
    fun `sky mode grid token tertiary opacity 0_12`() {
        val p = planned(request(sky = true))
        assertEquals(GraticuleDensityResolver.GRID_TOKEN, p.gridToken)
        assertEquals(0.12, p.gridOpacity.toDouble(), 1e-9)
        assertTrue(p.skyMode)
    }

    @Test
    fun `map mode grid opacity fallback 0_18`() {
        val p = planned(request(sky = false))
        assertEquals(GraticuleDensityResolver.GRID_TOKEN, p.gridToken)
        assertEquals(0.18, p.gridOpacity.toDouble(), 1e-9)
        assertFalse(p.skyMode)
    }

    @Test
    fun `equator baseline token stoneBlue opacity 0_30`() {
        val p = planned(request())
        assertEquals(GraticuleDensityResolver.EQUATOR_TOKEN, p.equatorToken)
        assertEquals(0.30, p.equatorOpacity.toDouble(), 1e-9)
    }

    @Test
    fun `low end device drops one tier and leaves trail`() {
        val p = planned(request(zoom = 2, lowEnd = true))
        assertEquals(GraticuleDensityTier.MID, p.tier)
        assertTrue(p.lowEndDevice)
        assertTrue(p.downgradeTrail.any { it.contains("低端机") })
    }

    @Test
    fun `over budget downgrades coarsely with trail entries`() {
        val p = planned(request(zoom = 2, budget = 30))
        assertEquals(GraticuleDensityTier.FAR, p.tier)
        assertTrue(p.withinBudget)
        assertTrue(p.totalLines <= p.budget)
        assertTrue(p.downgradeTrail.any { it.contains("预算") })
    }

    @Test
    fun `budget zero rejected as zero budget`() {
        assertEquals(
            GraticuleInsufficientReason.ZERO_BUDGET,
            reason(request(budget = 0)),
        )
    }

    @Test
    fun `negative budget rejected as invalid budget`() {
        assertEquals(
            GraticuleInsufficientReason.INVALID_BUDGET,
            reason(request(budget = -1)),
        )
    }

    @Test
    fun `zero viewport width rejected`() {
        assertEquals(
            GraticuleInsufficientReason.INVALID_VIEWPORT_SIZE,
            reason(request(width = 0)),
        )
    }

    @Test
    fun `zero viewport height rejected`() {
        assertEquals(
            GraticuleInsufficientReason.INVALID_VIEWPORT_SIZE,
            reason(request(height = 0)),
        )
    }

    @Test
    fun `invalid fov below and above range rejected`() {
        assertEquals(GraticuleInsufficientReason.INVALID_FOV, reason(request(fov = 0.0)))
        assertEquals(GraticuleInsufficientReason.INVALID_FOV, reason(request(fov = 200.0)))
    }

    @Test
    fun `missing both selector rejected`() {
        assertEquals(
            GraticuleInsufficientReason.INVALID_SELECTOR,
            reason(request(zoom = null, ratio = null)),
        )
    }

    @Test
    fun `non finite ratio rejected as invalid selector`() {
        assertEquals(
            GraticuleInsufficientReason.INVALID_SELECTOR,
            reason(request(zoom = null, ratio = Double.NaN)),
        )
    }

    @Test
    fun `pole parallels skipped in stable north south order`() {
        val p = planned(request())
        assertEquals(listOf(90.0, -90.0), p.skippedParallels)
    }

    @Test
    fun `equator always drawn on every tier`() {
        GraticuleDensityTier.values().forEach { tier ->
            val p = planned(request(zoom = tier.ordinal, budget = 1000))
            assertTrue("${tier.name} 纬线条数应 ≥1（含赤道）", p.parallelCount >= 1)
            assertEquals(GraticuleDensityResolver.EQUATOR_TOKEN, p.equatorToken)
        }
    }

    @Test
    fun `ten thousand evaluations deterministic equal`() {
        val req = request(zoom = 3, sky = true, lowEnd = true, budget = 60)
        val first = planned(req)
        repeat(10_000) {
            assertEquals(first, planned(req))
        }
    }

    @Test
    fun `budget exactly equals total lines keeps tier no downgrade`() {
        // NEAR 档 36 + 17 = 53 条；预算恰好 53，不应触发预算抽稀。
        val p = planned(request(zoom = 2, budget = 53))
        assertEquals(GraticuleDensityTier.NEAR, p.tier)
        assertEquals(53, p.totalLines)
        assertTrue(p.withinBudget)
        assertFalse(p.downgradeTrail.any { it.contains("预算抽稀") })
    }

    @Test
    fun `all tier intervals divide 360 and 180`() {
        GraticuleDensityTier.values().forEach { tier ->
            assertTrue("${tier.name} 间隔须整除 360 / 180",
                GraticuleDensityResolver.intervalsAreDivisible(tier))
        }
    }

    @Test
    fun `budget smaller than coarsest tier rejected too small`() {
        // FAR 档 12 + 5 = 17 条；预算 5 连最粗档都放不下。
        assertEquals(
            GraticuleInsufficientReason.BUDGET_TOO_SMALL,
            reason(request(zoom = 0, budget = 5)),
        )
    }

    @Test
    fun `narrow viewport drops one coarser tier with trail`() {
        val p = planned(request(zoom = 2, width = 320))
        assertEquals(GraticuleDensityTier.MID, p.tier)
        assertTrue(p.downgradeTrail.any { it.contains("窄屏") })
    }

    @Test
    fun `total lines equals meridian plus parallel`() {
        val p = planned(request(zoom = 1))
        assertEquals(p.meridianCount + p.parallelCount, p.totalLines)
    }

    @Test
    fun `trail order stable across repeated evaluations`() {
        val req = request(zoom = 4, lowEnd = true, budget = 80)
        val first = planned(req)
        repeat(100) {
            assertEquals(first.downgradeTrail, planned(req).downgradeTrail)
        }
    }
}
