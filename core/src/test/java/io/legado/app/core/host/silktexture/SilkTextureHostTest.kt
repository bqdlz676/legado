package io.legado.app.core.host.silktexture

import io.legado.app.core.host.silktexture.SilkSpec
import io.legado.app.core.host.silktexture.SilkStage
import io.legado.app.core.host.silktexture.SilkTextureEvent
import io.legado.app.core.host.silktexture.SilkTextureHost
import io.legado.app.core.host.silktexture.SilkTextureStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 绢帛纹理状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class SilkTextureHostTest {

    private fun hostWithSpec(grain: Float = 1f, angle: Float = 0f, opacity: Float = 0.1f, seed: Int = 0): SilkTextureHost {
        val h = SilkTextureHost()
        h.dispatch(SilkTextureEvent.SetSpec(SilkSpec(grainScale = grain, weaveAngleDeg = angle, opacity = opacity, seed = seed)))
        return h
    }

    @Test
    fun `fresh host starts empty with fallback bucket two`() {
        val h = SilkTextureHost()
        assertEquals(SilkStage.Empty, h.stage)
        assertEquals(2, h.state.dpiBucket)
        assertEquals(2, h.state.tileCount)
    }

    @Test
    fun `grain scale clamps to documented range both sides`() {
        val h = hostWithSpec(grain = 9f)
        assertEquals(4f, h.state.spec.grainScale, 1e-4f)
        h.dispatch(SilkTextureEvent.SetSpec(SilkSpec(grainScale = 0.1f, weaveAngleDeg = 0f, opacity = 0.1f, seed = 0)))
        assertEquals(0.5f, h.state.spec.grainScale, 1e-4f)
        // 预置 hostWithSpec(grain=9) 已 clamped 一次，本事件 grain=0.1 越下界再计一次，clampedCount=2（Host.kt:104-111,127-130）。
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `opacity clamps to documented range both sides`() {
        val h = hostWithSpec(opacity = 0.9f)
        assertEquals(0.35f, h.state.spec.opacity, 1e-4f)
        h.dispatch(SilkTextureEvent.SetSpec(SilkSpec(grainScale = 1f, weaveAngleDeg = 0f, opacity = 0.001f, seed = 0)))
        assertEquals(0.02f, h.state.spec.opacity, 1e-4f)
    }

    @Test
    fun `weave angle normalizes to minus one eighty to one eighty range`() {
        val h = hostWithSpec(angle = 200f)
        assertEquals(-160f, h.state.spec.weaveAngleDeg, 1e-4f)
        h.dispatch(SilkTextureEvent.SetSpec(SilkSpec(grainScale = 1f, weaveAngleDeg = -180f, opacity = 0.1f, seed = 0)))
        assertEquals(180f, h.state.spec.weaveAngleDeg, 1e-4f)
        // 预置 angle=200 归一为 -160 已 normalized 一次；本事件 -180 归一为 180 再计一次，normalizedCount=2（Host.kt:114-115,131-134,186-195）。
        assertEquals(2, h.stats.normalizedCount)
    }

    @Test
    fun `clamped or normalized input lands degraded`() {
        val h = hostWithSpec(grain = 9f, angle = 200f)
        assertEquals(SilkStage.Degraded, h.stage)
    }

    @Test
    fun `dpi buckets map low mid high to one two three`() {
        val h = hostWithSpec()
        h.dispatch(SilkTextureEvent.SetDpi(160))
        assertEquals(1, h.state.dpiBucket)
        assertEquals(1, h.state.tileCount)

        h.dispatch(SilkTextureEvent.SetDpi(240))
        assertEquals(2, h.state.dpiBucket)
        assertEquals(2, h.state.tileCount)

        h.dispatch(SilkTextureEvent.SetDpi(480))
        assertEquals(2, h.state.dpiBucket)
        assertEquals(2, h.state.tileCount)

        h.dispatch(SilkTextureEvent.SetDpi(481))
        assertEquals(3, h.state.dpiBucket)
        assertEquals(3, h.state.tileCount)
    }

    @Test
    fun `non positive dpi falls back to bucket two and counts invalid`() {
        val h = hostWithSpec()
        h.dispatch(SilkTextureEvent.SetDpi(0))
        assertEquals(2, h.state.dpiBucket)
        assertEquals(1, h.stats.invalidCount)
        h.dispatch(SilkTextureEvent.SetDpi(-120))
        assertEquals(2, h.state.dpiBucket)
        assertEquals(2, h.stats.invalidCount)
    }

    @Test
    fun `seed change keeps tile count and counts reproducible`() {
        val h = hostWithSpec(seed = 1)
        val before = h.state.tileCount
        h.dispatch(SilkTextureEvent.SetSpec(SilkSpec(grainScale = 1f, weaveAngleDeg = 0f, opacity = 0.1f, seed = 2)))
        assertEquals(before, h.state.tileCount)
        assertEquals(1, h.stats.reproducibleCount)
    }

    @Test
    fun `tile mapping stays one to one with bucket`() {
        val h = SilkTextureHost()
        listOf(1, 2, 3).forEach { bucketValue ->
            h.dispatch(SilkTextureEvent.SetDpi(bucketValue * 160 + 40))
            assertEquals(bucketValue, h.state.tileCount)
        }
    }

    @Test
    fun `reset returns to empty sentinel`() {
        val h = hostWithSpec(seed = 7)
        h.dispatch(SilkTextureEvent.Reset)
        assertEquals(SilkStage.Empty, h.stage)
        assertEquals(0, h.state.spec.seed)
        assertEquals(2, h.state.dpiBucket)
    }

    @Test
    fun `non finite spec enters failed with reason`() {
        val h = SilkTextureHost()
        h.dispatch(SilkTextureEvent.SetSpec(SilkSpec(grainScale = Float.NaN, weaveAngleDeg = 0f, opacity = 0.1f, seed = 0)))
        assertEquals(SilkStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `dpi chosen before spec survives spec application`() {
        val h = SilkTextureHost()
        h.dispatch(SilkTextureEvent.SetDpi(481))
        h.dispatch(SilkTextureEvent.SetSpec(SilkSpec(grainScale = 1f, weaveAngleDeg = 0f, opacity = 0.1f, seed = 3)))
        assertEquals(3, h.state.dpiBucket)
        assertEquals(3, h.state.tileCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = hostWithSpec(grain = 9f)
        h.dispatch(SilkTextureEvent.SetDpi(-5))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["invalidCount"])
        val emptySnap = SilkTextureStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clean spec lands ready`() {
        val h = hostWithSpec(grain = 1.5f, angle = 30f, opacity = 0.2f)
        assertEquals(SilkStage.Ready, h.stage)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(0, h.stats.normalizedCount)
    }
}
