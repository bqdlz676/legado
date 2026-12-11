package io.legado.app.audio.sfx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * [SfxRingerMode] 码值映射单测（纯 JVM，不触达 AudioManager）。
 *
 * 把守口径：0/1/2 对齐 AudioManager.RINGER_MODE_SILENT/VIBRATE/NORMAL；
 * 其余码值落 UNKNOWN，由策略层保守降级。
 */
class SfxRingerModeTest {

    @Test
    fun `码值 0 映射静音模式`() {
        assertEquals(SfxRingerMode.SILENT, SfxRingerMode.fromAudioMode(0))
        assertEquals(0, SfxRingerMode.AUDIO_RINGER_SILENT)
    }

    @Test
    fun `码值 1 映射振动模式`() {
        assertEquals(SfxRingerMode.VIBRATE, SfxRingerMode.fromAudioMode(1))
        assertEquals(1, SfxRingerMode.AUDIO_RINGER_VIBRATE)
    }

    @Test
    fun `码值 2 映射正常响铃模式`() {
        assertEquals(SfxRingerMode.NORMAL, SfxRingerMode.fromAudioMode(2))
        assertEquals(2, SfxRingerMode.AUDIO_RINGER_NORMAL)
    }

    @Test
    fun `未知与越界码值回落未知态`() {
        assertSame(SfxRingerMode.UNKNOWN, SfxRingerMode.fromAudioMode(-1))
        assertSame(SfxRingerMode.UNKNOWN, SfxRingerMode.fromAudioMode(99))
        assertSame(SfxRingerMode.UNKNOWN, SfxRingerMode.fromAudioMode(Int.MAX_VALUE))
    }
}
