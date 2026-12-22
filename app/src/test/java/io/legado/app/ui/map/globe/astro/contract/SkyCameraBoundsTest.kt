package io.legado.app.ui.map.globe.astro.contract

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 附录 L 相机边界 / 八态 / bench 阈值单测：距离 6.0→10.0 夹紧、八态齐备、阈值登记。纯 JVM。
 */
class SkyCameraBoundsTest {

    @Test
    fun `距离下界夹紧到 6 上界夹紧到 10`() {
        assertEquals(6.0, SkyCameraBounds.clamp(2.0), 1e-9)
        assertEquals(10.0, SkyCameraBounds.clamp(99.0), 1e-9)
        assertEquals(8.0, SkyCameraBounds.clamp(8.0), 1e-9)
    }

    @Test
    fun `交互八态齐备`() {
        assertEquals(8, SkyState.entries.size)
        assertTrue(SkyState.entries.containsAll(listOf(
            SkyState.NORMAL, SkyState.SELECTED, SkyState.HOVER, SkyState.DISABLED,
            SkyState.HIGHLIGHTED, SkyState.PRESSED, SkyState.MASKED, SkyState.DEGRADED,
        )))
    }

    @Test
    fun `bench 阈值单源登记`() {
        assertEquals(700, SkyBench.PROJECTION_STARS)
        assertEquals(4L, SkyBench.PROJECTION_MS)
        assertEquals(16L, SkyBench.FRAME_MS)
        assertEquals(24L, SkyBench.DUAL_VIEW_SWITCH_MS)
        assertEquals(5L, SkyBench.PICK_MS)
    }
}
