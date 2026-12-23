package io.legado.app.audio.sfx

import io.legado.app.audio.SfxAssetKeys
import io.legado.app.audio.SfxMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SfxPlaybackPolicy] 决策链单测（纯 JVM）。
 *
 * 把守口径：三态闸门 → 资产登记 → 静音项 → 铃声态降级 → 音量零档 → 放行；
 * 跳过原因单列，shouldPlay 仅对 PLAY 为真。
 */
class SfxPlaybackDecisionTest {

    private val playableKey = SfxAssetKeys.SFX_TAP_BUTTON
    private val silentKey = SfxAssetKeys.SFX_BUBBLE_DISMISS

    @Test
    fun `全响正常响铃有声档位放行播放`() {
        val decision = SfxPlaybackPolicy.evaluate(
            mode = SfxMode.ALL,
            ringer = SfxRingerMode.NORMAL,
            assetKey = playableKey,
            volumeLevel = 100,
        )
        assertEquals(SfxPlaybackDecision.PLAY, decision)
        assertTrue(SfxPlaybackPolicy.shouldPlay(decision))
    }

    @Test
    fun `仅音效态正常响铃半档放行播放`() {
        val decision = SfxPlaybackPolicy.evaluate(
            mode = SfxMode.SFX_ONLY,
            ringer = SfxRingerMode.NORMAL,
            assetKey = playableKey,
            volumeLevel = 50,
        )
        assertEquals(SfxPlaybackDecision.PLAY, decision)
    }

    @Test
    fun `全静态闸门提前返回不触达资产与铃声判定`() {
        val decision = SfxPlaybackPolicy.evaluate(
            mode = SfxMode.MUTED,
            ringer = SfxRingerMode.NORMAL,
            assetKey = playableKey,
            volumeLevel = 100,
        )
        assertEquals(SfxPlaybackDecision.SKIPPED_MUTED, decision)
        assertFalse(SfxPlaybackPolicy.shouldPlay(decision))
    }

    @Test
    fun `未知资产键走未知资产降级`() {
        val decision = SfxPlaybackPolicy.evaluate(
            mode = SfxMode.ALL,
            ringer = SfxRingerMode.NORMAL,
            assetKey = "sfx.not_registered_key",
            volumeLevel = 100,
        )
        assertEquals(SfxPlaybackDecision.SKIPPED_UNKNOWN_ASSET, decision)
    }

    @Test
    fun `明确静音键安全 no-op`() {
        val decision = SfxPlaybackPolicy.evaluate(
            mode = SfxMode.ALL,
            ringer = SfxRingerMode.NORMAL,
            assetKey = silentKey,
            volumeLevel = 100,
        )
        assertEquals(SfxPlaybackDecision.SKIPPED_SILENT_ASSET, decision)
    }

    @Test
    fun `系统静音模式降级不发声`() {
        val decision = SfxPlaybackPolicy.evaluate(
            mode = SfxMode.ALL,
            ringer = SfxRingerMode.SILENT,
            assetKey = playableKey,
            volumeLevel = 100,
        )
        assertEquals(SfxPlaybackDecision.SKIPPED_RINGER_SILENT, decision)
        assertFalse(SfxPlaybackPolicy.shouldPlay(decision))
    }

    @Test
    fun `振动模式兜底降级不发声`() {
        val decision = SfxPlaybackPolicy.evaluate(
            mode = SfxMode.ALL,
            ringer = SfxRingerMode.VIBRATE,
            assetKey = playableKey,
            volumeLevel = 100,
        )
        assertEquals(SfxPlaybackDecision.SKIPPED_RINGER_VIBRATE, decision)
    }

    @Test
    fun `铃声态未知保守降级不发声`() {
        val decision = SfxPlaybackPolicy.evaluate(
            mode = SfxMode.ALL,
            ringer = SfxRingerMode.UNKNOWN,
            assetKey = playableKey,
            volumeLevel = 100,
        )
        assertEquals(SfxPlaybackDecision.SKIPPED_RINGER_UNKNOWN, decision)
    }

    @Test
    fun `零音量档位静音降级`() {
        val decision = SfxPlaybackPolicy.evaluate(
            mode = SfxMode.ALL,
            ringer = SfxRingerMode.NORMAL,
            assetKey = playableKey,
            volumeLevel = 0,
        )
        assertEquals(SfxPlaybackDecision.SKIPPED_VOLUME_ZERO, decision)
    }

    @Test
    fun `越界音量档位钳制后参与零档判定`() {
        val zero = SfxPlaybackPolicy.evaluate(
            mode = SfxMode.ALL,
            ringer = SfxRingerMode.NORMAL,
            assetKey = playableKey,
            volumeLevel = -10,
        )
        assertEquals(SfxPlaybackDecision.SKIPPED_VOLUME_ZERO, zero)
        val full = SfxPlaybackPolicy.evaluate(
            mode = SfxMode.ALL,
            ringer = SfxRingerMode.NORMAL,
            assetKey = playableKey,
            volumeLevel = 160,
        )
        assertEquals(SfxPlaybackDecision.PLAY, full)
    }

    @Test
    fun `仅放行决策为可播`() {
        SfxPlaybackDecision.entries.forEach { decision ->
            assertEquals(decision == SfxPlaybackDecision.PLAY, decision.isPlayable)
        }
    }
}
