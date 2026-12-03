package io.legado.app.core.terrain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 第一人称地平线单测（纯 JVM）。
 * 覆盖：平地非遮蔽、高地遮蔽标记、缺传感器 manual 降级、非法步长 / 量程空序列不崩。
 */
class FirstPersonHorizonTest {

    private fun samplerOf(elev: Float): TerrainSampler {
        val tile = TerrariumTile(0, 0, 0, 4, 4, FloatArray(16) { elev }, degraded = false)
        return TerrainSampler { _, _, _ -> tile }
    }

    private fun observation(heading: Double = 90.0, pitch: Double = 0.0) =
        HorizonObservation(
            lat = 30.0,
            lng = 120.0,
            altM = 0.0,
            headingDeg = heading,
            pitchDeg = pitch,
            source = HorizonSource.GPS,
        )

    @Test
    fun `flat terrain produces nonblocking samples`() {
        val horizon = FirstPersonHorizon(samplerOf(0f), stepKm = 1.0, maxRangeKm = 10.0)
        val result = horizon.scan(observation(), zoom = 2)
        assertEquals(10, result.samples.size)
        assertFalse(result.degraded)
        assertTrue(result.samples.all { !it.blocked })
        assertTrue(result.samples.all { it.terrainElevM == 0f })
    }

    @Test
    fun `high terrain marks samples blocked`() {
        // 观测者脚下 0m、前方 1000m：loader 首调（眼高采样）给平地，后续视线点给高地。
        var calls = 0
        val sampler = TerrainSampler { _, _, _ ->
            calls++
            val elev = if (calls == 1) 0f else 1000f
            TerrariumTile(0, 0, 0, 4, 4, FloatArray(16) { elev }, degraded = false)
        }
        val horizon = FirstPersonHorizon(sampler, stepKm = 1.0, maxRangeKm = 10.0)
        val result = horizon.scan(observation(), zoom = 2)
        assertTrue(result.samples.isNotEmpty())
        assertTrue(result.samples.all { it.blocked })
    }

    @Test
    fun `missing sensor falls back to manual without blank state`() {
        val horizon = FirstPersonHorizon(samplerOf(0f), stepKm = 1.0, maxRangeKm = 10.0)
        val result = horizon.scan(
            observation(heading = Double.NaN, pitch = 0.0),
            zoom = 2,
        )
        assertTrue(result.degraded)
        assertTrue(result.notes.isNotEmpty())
        // 降级后仍产出视线序列，不留空白态。
        assertEquals(10, result.samples.size)
    }

    @Test
    fun `invalid step or range yields empty degraded result`() {
        val horizon = FirstPersonHorizon(
            samplerOf(0f),
            stepKm = 100.0,
            maxRangeKm = 30.0,
        )
        val result = horizon.scan(observation(), zoom = 2)
        assertTrue(result.samples.isEmpty())
        assertTrue(result.degraded)
    }

    @Test
    fun `sight angle follows terrain elevation`() {
        // 前方高地 1000m：近距视线仰角为正；平地 0m：仰角为小负值（眼高俯视）。
        var highCalls = 0
        val highSampler = TerrainSampler { _, _, _ ->
            highCalls++
            val elev = if (highCalls == 1) 0f else 1000f
            TerrariumTile(0, 0, 0, 4, 4, FloatArray(16) { elev }, degraded = false)
        }
        val high = FirstPersonHorizon(highSampler, stepKm = 2.0, maxRangeKm = 10.0)
        val highSample = high.scan(observation(), zoom = 2).samples.first()
        assertTrue(highSample.sightElDeg > 0.0)

        val flat = FirstPersonHorizon(samplerOf(0f), stepKm = 2.0, maxRangeKm = 10.0)
        val flatSample = flat.scan(observation(), zoom = 2).samples.first()
        assertTrue(flatSample.sightElDeg <= 0.0)
    }
}
