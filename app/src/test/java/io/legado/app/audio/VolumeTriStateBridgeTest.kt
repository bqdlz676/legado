package io.legado.app.audio

import io.legado.app.core.host.volumetristate.VolumeMode
import io.legado.app.core.host.volumetristate.VolumeStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [VolumeTriStateBridge] 桥层等价断言（纯 JVM）。
 *
 * 断言分组：
 * ① 行为不变：三态循环序与 app 既有枚举口径一致；落盘 Int code 口径不变。
 * ② 确实走 core：切态经桥进入 core Host，mode / 增益 / stats 可观测。
 * ③ 差异边界：枚举双向翻译正确；增益满足 bgm ≤ sfx 且 ∈ [0,1]；持久化往返一致。
 */
class VolumeTriStateBridgeTest {

    private fun bridge() = VolumeTriStateBridge()

    @Test
    fun `三态循环序对齐 app 既有枚举`() {
        val b = bridge()
        assertEquals(SfxMode.SFX_ONLY, b.toggle())
        assertEquals(SfxMode.MUTED, b.toggle())
        assertEquals(SfxMode.ALL, b.toggle())
        assertEquals(SfxMode.SFX_ONLY, b.toggle())
        assertEquals(VolumeStage.Ready, b.stage())
        assertTrue(b.stats().successCount >= 4)
    }

    @Test
    fun `枚举双向翻译与增益约束对齐 core 口径`() {
        val b = bridge()
        b.setMode(SfxMode.SFX_ONLY)
        assertEquals(VolumeMode.SFX_ONLY, b.state().mode)
        assertEquals(1.0f, b.state().sfxGain, 0.0001f)
        assertEquals(0f, b.state().bgmGain, 0.0001f)
        assertTrue(b.state().bgmGain <= b.state().sfxGain)
    }

    @Test
    fun `持久化快照往返一致`() {
        val b = bridge()
        b.setMode(SfxMode.MUTED)
        val persisted = b.toPersist()
        val restored = bridge()
        restored.fromPersist(persisted)
        assertEquals(VolumeMode.MUTED, restored.state().mode)
    }

    @Test
    fun `用户音乐激活时配乐增益压零且不变量成立`() {
        val b = bridge()
        b.userMusic(true)
        assertEquals(0f, b.state().bgmGain, 0.0001f)
        assertTrue(b.state().bgmGain >= 0f && b.state().bgmGain <= 1f)
        assertTrue(b.state().sfxGain >= 0f && b.state().sfxGain <= 1f)
        assertTrue(b.state().bgmGain <= b.state().sfxGain)
    }
}
