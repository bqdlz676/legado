package io.legado.app.ui.map.hud

import io.legado.app.ui.map.hud.ScaleBarMeasure.ScaleBarView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 比例尺纯 JVM 换算单测：缩放极值 / 纬度极值 / 密度与可视宽非法 / 零像素兜底 / 米千米文案。
 * 断言打在 [ScaleBarMeasure.measure] 真实输出上，改坏口径即红；无 assume 跳过。
 */
class ScaleBarMeasureTest {

    @Test
    fun `ready at equator baseline returns positive bar and km label`() {
        val view = ScaleBarMeasure.measure(zoom = 0, latDeg = 0.0, dpi = 96, viewWidthPx = 1000)
        assertTrue(view is ScaleBarView.Ready)
        val ready = view as ScaleBarView.Ready
        assertTrue(ready.barPx > 0L)
        assertTrue(ready.metersPerPixel > 0.0)
        assertTrue(ready.labelText.endsWith("km"))
    }

    @Test
    fun `zoom extremes zero and twenty do not crash`() {
        val low = ScaleBarMeasure.measure(zoom = 0, latDeg = 30.0, dpi = 96, viewWidthPx = 800)
        val high = ScaleBarMeasure.measure(zoom = 20, latDeg = 30.0, dpi = 96, viewWidthPx = 800)
        assertTrue(low is ScaleBarView.Ready)
        assertTrue(high is ScaleBarView.Ready)
        assertTrue((high as ScaleBarView.Ready).barPx > 0L)
        assertTrue((high as ScaleBarView.Ready).labelText.endsWith("m"))
    }

    @Test
    fun `mid latitude keeps positive resolution`() {
        val view = ScaleBarMeasure.measure(zoom = 10, latDeg = 45.0, dpi = 120, viewWidthPx = 720)
        assertTrue(view is ScaleBarView.Ready)
        val ready = view as ScaleBarView.Ready
        assertTrue(ready.barPx > 0L)
        assertTrue(ready.metersPerPixel > 0.0)
    }

    @Test
    fun `poles degenerate to invalid instead of overflowing bar`() {
        val north = ScaleBarMeasure.measure(zoom = 0, latDeg = 90.0, dpi = 96, viewWidthPx = 800)
        val south = ScaleBarMeasure.measure(zoom = 0, latDeg = -90.0, dpi = 96, viewWidthPx = 800)
        assertTrue(north is ScaleBarView.Invalid)
        assertTrue(south is ScaleBarView.Invalid)
        assertEquals(ScaleBarMeasure.KEY_LAT, (north as ScaleBarView.Invalid).reasonKey)
    }

    @Test
    fun `latitude out of range and non numeric fall back invalid`() {
        assertTrue(ScaleBarMeasure.measure(0, 91.0, 96, 800) is ScaleBarView.Invalid)
        assertTrue(ScaleBarMeasure.measure(0, -91.0, 96, 800) is ScaleBarView.Invalid)
        assertTrue(ScaleBarMeasure.measure(0, Double.NaN, 96, 800) is ScaleBarView.Invalid)
        val bad = ScaleBarMeasure.measure(0, Double.POSITIVE_INFINITY, 96, 800)
        assertEquals(ScaleBarMeasure.KEY_LAT, (bad as ScaleBarView.Invalid).reasonKey)
    }

    @Test
    fun `non positive dpi falls back invalid`() {
        val zero = ScaleBarMeasure.measure(10, 30.0, 0, 800)
        val neg = ScaleBarMeasure.measure(10, 30.0, -12, 800)
        assertEquals(ScaleBarMeasure.KEY_DPI, (zero as ScaleBarView.Invalid).reasonKey)
        assertEquals(ScaleBarMeasure.KEY_DPI, (neg as ScaleBarView.Invalid).reasonKey)
    }

    @Test
    fun `non positive view width falls back invalid`() {
        val zero = ScaleBarMeasure.measure(10, 30.0, 96, 0)
        val neg = ScaleBarMeasure.measure(10, 30.0, 96, -40)
        assertEquals(ScaleBarMeasure.KEY_WIDTH, (zero as ScaleBarView.Invalid).reasonKey)
        assertEquals(ScaleBarMeasure.KEY_WIDTH, (neg as ScaleBarView.Invalid).reasonKey)
    }

    @Test
    fun `zoom out of range falls back invalid`() {
        val low = ScaleBarMeasure.measure(-1, 30.0, 96, 800)
        val high = ScaleBarMeasure.measure(21, 30.0, 96, 800)
        assertEquals(ScaleBarMeasure.KEY_ZOOM, (low as ScaleBarView.Invalid).reasonKey)
        assertEquals(ScaleBarMeasure.KEY_ZOOM, (high as ScaleBarView.Invalid).reasonKey)
    }

    @Test
    fun `step candidate is from one two five series`() {
        val view = ScaleBarMeasure.measure(zoom = 14, latDeg = 20.0, dpi = 96, viewWidthPx = 800)
        val ready = view as ScaleBarView.Ready
        val allowed = intArrayOf(1, 2, 5, 10, 20, 50, 100, 200, 500, 1_000, 2_000, 5_000)
        assertTrue(allowed.contains(ready.stepMeters))
    }
}
