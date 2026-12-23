package io.legado.app.audio.sfx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SfxVolume] 钳制与增益换算单测（纯 JVM）。
 *
 * 把守口径：档位 0–100；增益 [0,1]；越界回落边界，不抛异常；零档不可听。
 */
class SfxVolumeTest {

    @Test
    fun `档位下限钳制到零`() {
        assertEquals(0, SfxVolume.clampLevel(-5))
        assertEquals(0, SfxVolume.clampLevel(SfxVolume.MIN_LEVEL))
    }

    @Test
    fun `档位上限钳制到一百`() {
        assertEquals(100, SfxVolume.clampLevel(150))
        assertEquals(100, SfxVolume.clampLevel(SfxVolume.MAX_LEVEL))
    }

    @Test
    fun `区间内档位原样保留`() {
        assertEquals(50, SfxVolume.clampLevel(50))
        assertEquals(1, SfxVolume.clampLevel(1))
    }

    @Test
    fun `档位换算增益满档与零档`() {
        assertEquals(0f, SfxVolume.levelToGain(0), 0.0001f)
        assertEquals(1f, SfxVolume.levelToGain(100), 0.0001f)
    }

    @Test
    fun `半档增益为零点五`() {
        assertEquals(0.5f, SfxVolume.levelToGain(50), 0.0001f)
    }

    @Test
    fun `越界档位换算增益先钳制再除百`() {
        assertEquals(0f, SfxVolume.levelToGain(-20), 0.0001f)
        assertEquals(1f, SfxVolume.levelToGain(120), 0.0001f)
    }

    @Test
    fun `增益钳制到零一区间`() {
        assertEquals(0f, SfxVolume.clampGain(-0.4f), 0.0001f)
        assertEquals(1f, SfxVolume.clampGain(1.6f), 0.0001f)
        assertEquals(0.7f, SfxVolume.clampGain(0.7f), 0.0001f)
    }

    @Test
    fun `零档不可听正档可听`() {
        assertFalse(SfxVolume.isAudible(0))
        assertFalse(SfxVolume.isAudible(-8))
        assertTrue(SfxVolume.isAudible(1))
        assertTrue(SfxVolume.isAudible(100))
    }

    @Test
    fun `缺省档位为满档`() {
        assertEquals(SfxVolume.MAX_LEVEL, SfxVolume.DEFAULT_LEVEL)
    }
}
