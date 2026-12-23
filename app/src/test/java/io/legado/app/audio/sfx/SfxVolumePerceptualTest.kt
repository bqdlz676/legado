package io.legado.app.audio.sfx

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.log10

/**
 * 感知增益曲线守护（判定项 D3，纯 JVM）。
 *
 * 背景：线性幅度映射 `levelToGain` 在高段相邻 10 档只有 0.915 dB，人耳不可辨；
 * 播放层改用 [SfxVolume.levelToPerceptualGain]（档位等距映射到 -40 dB…0 dB）。
 * 本测试把守：0 档真静音、100 档满幅、全域单调不减、相邻 10 档等距 4 dB。
 *
 * 注意：既有的 [SfxVolume.levelToGain] 及其测试一个字都没改，两条口径并存。
 */
class SfxVolumePerceptualTest {

    @Test
    fun `零档真静音，满档满幅`() {
        assertEquals(0f, SfxVolume.levelToPerceptualGain(0), 0f)
        assertEquals(1f, SfxVolume.levelToPerceptualGain(100), 1e-6f)
    }

    @Test
    fun `全域单调不减`() {
        var prev = -1f
        for (level in 0..100) {
            val gain = SfxVolume.levelToPerceptualGain(level)
            assertTrue("档位 $level 增益越界: $gain", gain in 0f..1f)
            assertTrue("档位 $level 增益回退: $prev → $gain", gain >= prev)
            prev = gain
        }
    }

    @Test
    fun `相邻十档等距四 dB，高段不再塌陷`() {
        // 从 20 档起算：0 档是显式 0f（真静音），拿它做除数会得到 Infinity，
        // 断言必然假红。0→10 这一段单独用 dB 绝对值把守（见下一条用例）。
        for (level in 20..100 step 10) {
            val low = SfxVolume.levelToPerceptualGain(level - 10)
            val high = SfxVolume.levelToPerceptualGain(level)
            assertTrue("$level 档前一段增益不应为 0", low > 0f)
            val deltaDb = 20.0 * log10(high.toDouble() / low.toDouble())
            assertEquals("$level 档与前一档应差 4 dB", 4.0, deltaDb, 0.05)
            assertTrue("$level 档间距必须 ≥3 dB（D3）", deltaDb >= 3.0)
        }
    }

    @Test
    fun `十档锚定负三十六 dB`() {
        // 0 档是静音、不能进 dB 比值，所以 10 档的绝对电平单独钉死：
        // 曲线定义域是 100 档 = 0 dB、每 10 档 4 dB ⇒ 10 档必须是 -36 dB。
        val db = 20.0 * log10(SfxVolume.levelToPerceptualGain(10).toDouble())
        assertEquals("10 档应为 -36 dB", -36.0, db, 0.1)
    }
}
