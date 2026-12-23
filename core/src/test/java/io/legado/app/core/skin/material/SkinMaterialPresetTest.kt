package io.legado.app.core.skin.material

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 材质预设层单测：三套预设档位取值、未知 id 回落默认、参数越界钳档、动效场景三档。
 * 纯 JVM，不依赖 Android / Compose 运行时。
 */
class SkinMaterialPresetTest {

    @Test
    fun `绢帛墨金预设 中档玻璃 中档辉光`() {
        val preset = MaterialPreset.byId(MaterialPreset.ID_SILK_INK_GOLD)
        assertEquals(12, preset.glass.blurRadius)
        assertEquals(180, preset.glow.intensity)
    }

    @Test
    fun `青瓷夜雨预设 柔档玻璃`() {
        val preset = MaterialPreset.byId(MaterialPreset.ID_CELADON_NIGHT_RAIN)
        assertEquals(6, preset.glass.blurRadius)
        assertEquals(8, preset.glow.radius)
    }

    @Test
    fun `宣纸素白预设 柔档辉光`() {
        val preset = MaterialPreset.byId(MaterialPreset.ID_RICE_PAPER_PURE)
        assertEquals(160, preset.glass.opacity)
        assertEquals(30, preset.glow.decay)
    }

    @Test
    fun `未知皮肤 id 回落默认绢帛预设`() {
        val preset = MaterialPreset.byId("unknown-skin")
        assertSame(MaterialPreset.DEFAULT, preset)
        assertEquals(12, preset.glass.blurRadius)
    }

    @Test
    fun `null 与空白 id 同样回落默认`() {
        assertSame(MaterialPreset.DEFAULT, MaterialPreset.byId(null))
        assertSame(MaterialPreset.DEFAULT, MaterialPreset.byId(""))
    }

    @Test
    fun `内置预设共三套`() {
        assertEquals(3, MaterialPreset.ALL.size)
    }

    @Test
    fun `byId 取回预设 skinId 与常量一致`() {
        assertEquals(
            MaterialPreset.ID_SILK_INK_GOLD,
            MaterialPreset.byId(MaterialPreset.ID_SILK_INK_GOLD).skinId,
        )
        assertEquals(
            MaterialPreset.ID_CELADON_NIGHT_RAIN,
            MaterialPreset.byId(MaterialPreset.ID_CELADON_NIGHT_RAIN).skinId,
        )
        assertEquals(
            MaterialPreset.ID_RICE_PAPER_PURE,
            MaterialPreset.byId(MaterialPreset.ID_RICE_PAPER_PURE).skinId,
        )
    }

    @Test
    fun `玻璃参数越界钳回合法档`() {
        val normalized = GlassParams(-5, 300, 9).normalized()
        assertEquals(0, normalized.blurRadius)
        assertEquals(255, normalized.opacity)
        assertEquals(4, normalized.strokeWidth)
    }

    @Test
    fun `辉光参数越界钳回合法档`() {
        val normalized = GlowParams(100, 300, 150).normalized()
        assertEquals(64, normalized.radius)
        assertEquals(255, normalized.intensity)
        assertEquals(100, normalized.decay)
    }

    @Test
    fun `动效三档时长 短 中 长 递增`() {
        assertTrue(MotionPreset.TAP.durationMs < MotionPreset.SCROLL.durationMs)
        assertTrue(MotionPreset.SCROLL.durationMs < MotionPreset.PANEL.durationMs)
    }

    @Test
    fun `按场景取档 点按刚度 380`() {
        val tap = MotionPreset.forScene(MotionScene.TAP)
        assertEquals(380f, tap.stiffness, 0.001f)
        assertEquals(150, tap.durationMs)
    }

    @Test
    fun `动效参数负值钳回零`() {
        val normalized = MotionPreset(-0.5f, -100f, -10).normalized()
        assertEquals(0f, normalized.damping, 0.001f)
        assertEquals(0f, normalized.stiffness, 0.001f)
        assertEquals(0, normalized.durationMs)
    }
}
