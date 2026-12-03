package io.legado.app.core.globe

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地图指北针与比例尺单测：主路径（上北 / 上南翻转 / 偏斜夹角 / 正位归类 / 四角避让 /
 * 整刻度 1-2-5 / 古今双标 / 迟滞保留与换档 / 钳制双向）+ 边界（跨度 0 / 像素宽 0 /
 * 朝向越界 / 占位重复 / 精度倒置 / 非有限）+ 机制项（确定性）。
 */
class MapScaleCompassTest {

    private fun request(
        bearing: Double = 0.0,
        spanKm: Double = 10.0,
        widthPx: Int = 1000,
        occupied: List<Corner> = emptyList(),
        config: ScaleConfig = ScaleConfig.Default,
        previousStep: ScaleStep? = null,
    ) = MapMarkRequest(
        upBearingDeg = bearing,
        viewportSpanKm = spanKm,
        viewportWidthPx = widthPx,
        occupied = occupied,
        config = config,
        previousStep = previousStep,
    )

    private fun asPlaced(result: MapMarkResult): MapMarkResult.Placed {
        assertTrue("应落 Placed 分支，实得 $result", result is MapMarkResult.Placed)
        return result as MapMarkResult.Placed
    }

    private fun asUnanchored(result: MapMarkResult): MapMarkResult.Unanchored {
        assertTrue("应落 Unanchored 分支，实得 $result", result is MapMarkResult.Unanchored)
        return result as MapMarkResult.Unanchored
    }

    private fun asClamped(result: MapMarkResult): MapMarkResult.Clamped {
        assertTrue("应落 Clamped 分支，实得 $result", result is MapMarkResult.Clamped)
        return result as MapMarkResult.Clamped
    }

    private fun asInsufficient(result: MapMarkResult): MarkInsufficientReason {
        assertTrue("应落 InsufficientData 分支，实得 $result", result is MapMarkResult.InsufficientData)
        return (result as MapMarkResult.InsufficientData).reason
    }

    @Test
    fun `north-up bearing zero faces north with zero needle angle`() {
        val result = asPlaced(MapScaleCompass.mark(request()))

        assertEquals(MapFacing.NORTH_UP, result.compass.facing)
        assertEquals(0.0, result.compass.needleAngleDeg.toDouble(), 1e-9)
        assertEquals(0.0, result.compass.includedAngleDeg.toDouble(), 1e-9)
        assertEquals(Corner.TOP_RIGHT, result.compass.corner)
    }

    @Test
    fun `south-up bearing 180 flips facing and needle`() {
        val result = asPlaced(MapScaleCompass.mark(request(bearing = 180.0)))

        assertEquals(MapFacing.SOUTH_UP, result.compass.facing)
        assertEquals(180.0, result.compass.needleAngleDeg.toDouble(), 1e-9)
        assertEquals(180.0, result.compass.includedAngleDeg.toDouble(), 1e-9)
    }

    @Test
    fun `skewed bearing 45 reports acute included angle and reversed needle`() {
        val result = asPlaced(MapScaleCompass.mark(request(bearing = 45.0)))

        assertEquals(MapFacing.SKEWED, result.compass.facing)
        assertEquals(45.0, result.compass.includedAngleDeg.toDouble(), 1e-9)
        assertEquals(315.0, result.compass.needleAngleDeg.toDouble(), 1e-9)
    }

    @Test
    fun `east-up bearing 90 classified east with westward needle`() {
        val result = asPlaced(MapScaleCompass.mark(request(bearing = 90.0)))

        assertEquals(MapFacing.EAST_UP, result.compass.facing)
        assertEquals(270.0, result.compass.needleAngleDeg.toDouble(), 1e-9)
        assertEquals(90.0, result.compass.includedAngleDeg.toDouble(), 1e-9)
    }

    @Test
    fun `corner pick avoids occupied top-right and takes next preferred`() {
        val result = asPlaced(
            MapScaleCompass.mark(request(occupied = listOf(Corner.TOP_RIGHT))),
        )

        assertEquals(Corner.TOP_LEFT, result.compass.corner)
    }

    @Test
    fun `all four corners occupied returns unanchored with null corner`() {
        val occupied = Corner.values().toList()

        val result = asUnanchored(MapScaleCompass.mark(request(occupied = occupied)))

        assertEquals(UnanchorReason.ALL_CORNERS_OCCUPIED, result.reason)
        assertTrue(result.compass.corner == null)
        assertEquals(MapFacing.NORTH_UP, result.compass.facing)
    }

    @Test
    fun `scale bar ground length lands on a 1-2-5 step inside px bounds`() {
        // spanKm=10, widthPx=1000 → 10 m/px；目标 90px → 900 m，向上取整到 1000 m。
        val result = asPlaced(MapScaleCompass.mark(request()))

        assertEquals(10.0, result.scale.metersPerPx.toDouble(), 1e-9)
        assertEquals(1000.0, result.scale.groundMeters.toDouble(), 1e-9)
        assertEquals(100.0, result.scale.barPx.toDouble(), 1e-9)
        assertEquals(1, result.scale.step.mantissa)
        assertEquals(3, result.scale.step.exponent)
        assertTrue(result.scale.barPx in ScaleConfig.Default.minBarPx..ScaleConfig.Default.maxBarPx)
    }

    @Test
    fun `snapping picks mantissa 5 for mid range raw length`() {
        // 7 km / 1000px → 7 m/px；目标 90px → 630 m，最近邻整刻度 5 × 10^2 = 500 m。
        val result = asPlaced(MapScaleCompass.mark(request(spanKm = 7.0)))

        assertEquals(5, result.scale.step.mantissa)
        assertEquals(2, result.scale.step.exponent)
        assertEquals(500.0, result.scale.groundMeters.toDouble(), 1e-9)
        assertTrue(result.scale.step.mantissa in setOf(1, 2, 5))
    }

    @Test
    fun `modern and ancient labels are consistent in units`() {
        val result = asPlaced(MapScaleCompass.mark(request()))

        assertEquals("1 km", result.scale.modernLabel)
        assertEquals("2 里", result.scale.ancientLabel)
        // 古制对照值 = 米 / 500；1000 m 折 2 里，双标不得各算各的。
        assertEquals(
            result.scale.groundMeters / MapScaleCompass.METERS_PER_LI,
            2.0,
            1e-9,
        )
    }

    @Test
    fun `sub kilometer modern label keeps meters unit`() {
        // 2 km / 1000px → 2 m/px；目标 90px → 180 m，最近邻 200 m：今制标米，古制标 0.4 里。
        val result = asPlaced(
            MapScaleCompass.mark(request(spanKm = 2.0, widthPx = 1000)),
        )

        assertEquals("200 m", result.scale.modernLabel)
        assertEquals("0.4 里", result.scale.ancientLabel)
    }

    @Test
    fun `hysteresis retains previous step inside retention band`() {
        // 上一档 1000 m；目标 900 m 落在 [800, 1250] 迟滞带宽内，保留旧档不跳变。
        val prev = ScaleStep(mantissa = 1, exponent = 3)

        val result = asPlaced(MapScaleCompass.mark(request(previousStep = prev)))

        assertEquals(1000.0, result.scale.groundMeters.toDouble(), 1e-9)
        assertEquals(prev, result.scale.step)
    }

    @Test
    fun `hysteresis switches to candidate outside retention band`() {
        // 上一档 100 m；2 m/px 下目标 180 m，远超带宽上限 125 m，切到新整刻度。
        val prev = ScaleStep(mantissa = 1, exponent = 2)

        val result = asPlaced(
            MapScaleCompass.mark(request(spanKm = 2.0, widthPx = 1000, previousStep = prev)),
        )

        assertTrue(result.scale.step != prev)
        assertTrue(result.scale.groundMeters > prev.valueMeters)
    }

    @Test
    fun `span zero rejected`() {
        val reason = asInsufficient(MapScaleCompass.mark(request(spanKm = 0.0)))

        assertEquals(MarkInsufficientReason.SPAN_NON_POSITIVE, reason)
    }

    @Test
    fun `pixel width zero rejected`() {
        val reason = asInsufficient(MapScaleCompass.mark(request(widthPx = 0)))

        assertEquals(MarkInsufficientReason.PIXEL_WIDTH_NON_POSITIVE, reason)
    }

    @Test
    fun `bearing outside zero-to-360 rejected`() {
        val high = asInsufficient(MapScaleCompass.mark(request(bearing = 360.0)))
        val low = asInsufficient(MapScaleCompass.mark(request(bearing = -1.0)))

        assertEquals(MarkInsufficientReason.ORIENTATION_OUT_OF_RANGE, high)
        assertEquals(MarkInsufficientReason.ORIENTATION_OUT_OF_RANGE, low)
    }

    @Test
    fun `duplicate occupied corner rejected`() {
        val reason = asInsufficient(
            MapScaleCompass.mark(request(occupied = listOf(Corner.TOP_RIGHT, Corner.TOP_RIGHT))),
        )

        assertEquals(MarkInsufficientReason.OCCUPIED_LIST_INVALID, reason)
    }

    @Test
    fun `precision bounds inverted rejected`() {
        val config = ScaleConfig(minBarPx = 100.0, maxBarPx = 50.0, targetBarPx = 90.0)

        val reason = asInsufficient(MapScaleCompass.mark(request(config = config)))

        assertEquals(MarkInsufficientReason.SCALE_PRECISION_INVALID, reason)
    }

    @Test
    fun `non finite bearing rejected`() {
        val reason = asInsufficient(MapScaleCompass.mark(request(bearing = Double.NaN)))

        assertEquals(MarkInsufficientReason.NON_FINITE_NUMERIC, reason)
    }

    @Test
    fun `scale below minimum px clamped with reason`() {
        // 1 m/px；整刻度 100 m → 条长 100px，压到软下限 120px 以下。
        val config = ScaleConfig(minBarPx = 120.0, maxBarPx = 300.0, targetBarPx = 130.0)

        val result = asClamped(
            MapScaleCompass.mark(request(spanKm = 1.0, widthPx = 1000, config = config)),
        )

        assertEquals(ScaleClampReason.BAR_BELOW_MIN_PX, result.reason)
        assertTrue(result.scale.barPx < config.minBarPx)
    }

    @Test
    fun `scale above maximum px clamped with reason`() {
        // 10 m/px；目标 80px → 800 m，最近邻 1000 m → 条长 100px，压到软上限 80px 以上。
        val config = ScaleConfig(minBarPx = 30.0, maxBarPx = 80.0, targetBarPx = 80.0)

        val result = asClamped(MapScaleCompass.mark(request(config = config)))

        assertEquals(ScaleClampReason.BAR_ABOVE_MAX_PX, result.reason)
        assertTrue(result.scale.barPx > config.maxBarPx)
    }

    @Test
    fun `repeated runs produce identical snapshots`() {
        val req = request(bearing = 33.0, spanKm = 7.5, widthPx = 1280)

        assertEquals(MapScaleCompass.mark(req), MapScaleCompass.mark(req))
    }
}
