package io.legado.app.help.candlelight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 烛光纯数值模型离线单测：参数钳制、关闭恒等、环境亮度映射、档位名回落。
 * 全部手算对账，不依赖 Android / Compose 运行时。
 */
class CandlelightModelTest {

    @Test
    fun `开启档缺省参数落在合法区间`() {
        val params = CandlelightParams.normalize(
            enabled = true,
            brightness = CandlelightParams.DEFAULT_BRIGHTNESS,
            warmth = CandlelightParams.DEFAULT_WARMTH,
            vignette = CandlelightParams.DEFAULT_VIGNETTE,
            grain = CandlelightParams.DEFAULT_GRAIN,
        )
        assertTrue(params.enabled)
        assertEquals(CandlelightParams.DEFAULT_BRIGHTNESS, params.brightness, 1e-6f)
        assertEquals(CandlelightParams.DEFAULT_WARMTH, params.warmth, 1e-6f)
        assertEquals(CandlelightParams.DEFAULT_VIGNETTE, params.vignette, 1e-6f)
        assertEquals(CandlelightParams.DEFAULT_GRAIN, params.grain, 1e-6f)
    }

    @Test
    fun `NaN 与无穷参数回落缺省档`() {
        val params = CandlelightParams.normalize(
            enabled = true,
            brightness = Float.NaN,
            warmth = Float.POSITIVE_INFINITY,
            vignette = Float.NEGATIVE_INFINITY,
            grain = Float.NaN,
        )
        assertTrue(params.enabled)
        assertEquals(CandlelightParams.DEFAULT_BRIGHTNESS, params.brightness, 1e-6f)
        assertEquals(CandlelightParams.DEFAULT_WARMTH, params.warmth, 1e-6f)
        assertEquals(CandlelightParams.DEFAULT_VIGNETTE, params.vignette, 1e-6f)
        assertEquals(CandlelightParams.DEFAULT_GRAIN, params.grain, 1e-6f)
    }

    @Test
    fun `越界强度就地夹回零到一`() {
        val params = CandlelightParams.normalize(
            enabled = true,
            brightness = 2f,
            warmth = -1f,
            vignette = 4f,
            grain = -3f,
        )
        assertEquals(1f, params.brightness, 1e-6f)
        assertEquals(0f, params.warmth, 1e-6f)
        assertEquals(1f, params.vignette, 1e-6f)
        assertEquals(0f, params.grain, 1e-6f)
    }

    @Test
    fun `关闭档返回恒等参数忽略非法入参`() {
        val params = CandlelightParams.normalize(
            enabled = false,
            brightness = Float.NaN,
            warmth = Float.NaN,
            vignette = Float.POSITIVE_INFINITY,
            grain = -9f,
        )
        assertFalse(params.enabled)
        assertEquals(CandlelightParams.disabled(), params)
        assertEquals(0f, params.brightness, 1e-6f)
        assertEquals(0f, params.vignette, 1e-6f)
        assertEquals(0f, params.grain, 1e-6f)
    }

    @Test
    fun `固定模式下环境亮度不改变暖光强度`() {
        assertEquals(0.8f, CandlelightAmbience.adapt(0.8f, CandlelightAmbience.FIXED, 0f), 1e-6f)
        assertEquals(0.8f, CandlelightAmbience.adapt(0.8f, CandlelightAmbience.FIXED, 1f), 1e-6f)
        assertEquals(0.8f, CandlelightAmbience.adapt(0.8f, CandlelightAmbience.FIXED, 0.5f), 1e-6f)
    }

    @Test
    fun `自适应模式按环境亮度反向衰减暖光`() {
    // 暗环境 level=0：全量保留
        assertEquals(0.8f, CandlelightAmbience.adapt(0.8f, CandlelightAmbience.ADAPTIVE, 0f), 1e-6f)
        // 半亮 level=0.5：系数 1 - 0.5*0.5 = 0.75
        assertEquals(0.6f, CandlelightAmbience.adapt(0.8f, CandlelightAmbience.ADAPTIVE, 0.5f), 1e-6f)
        // 亮光 level=1：系数 1 - 0.5 = 0.5
        assertEquals(0.4f, CandlelightAmbience.adapt(0.8f, CandlelightAmbience.ADAPTIVE, 1f), 1e-6f)
        // 满强度亮光压到半数
        assertEquals(0.5f, CandlelightAmbience.adapt(1f, CandlelightAmbience.ADAPTIVE, 1f), 1e-6f)
    }

    @Test
    fun `自适应非法环境值回落暗环境全量保留`() {
        assertEquals(CandlelightParams.DEFAULT_BRIGHTNESS,
            CandlelightAmbience.adapt(Float.NaN, CandlelightAmbience.ADAPTIVE, Float.NaN), 1e-6f)
        assertEquals(0.8f, CandlelightAmbience.adapt(0.8f, CandlelightAmbience.ADAPTIVE, Float.NEGATIVE_INFINITY), 1e-6f)
    }

    @Test
    fun `环境映射结果恒在零到一区间`() {
        for (base in listOf(0f, 0.3f, 0.6f, 1f)) {
            for (level in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                for (mode in CandlelightAmbience.values()) {
                    val out = CandlelightAmbience.adapt(base, mode, level)
                    assertTrue("结果越界: $out", out >= CandlelightParams.MIN && out <= CandlelightParams.MAX)
                }
            }
        }
    }

    @Test
    fun `自动亮度开关映射环境模式`() {
        assertEquals(CandlelightAmbience.ADAPTIVE, CandlelightAmbience.fromAuto(true))
        assertEquals(CandlelightAmbience.FIXED, CandlelightAmbience.fromAuto(false))
    }

    @Test
    fun `档位名空白或未知名回落缺省`() {
        val candidates = setOf("纸白", "暗色", "烛光")
        assertEquals("纸白", CandlelightLabels.resolve(null, candidates, "纸白"))
        assertEquals("纸白", CandlelightLabels.resolve("   ", candidates, "纸白"))
        assertEquals("纸白", CandlelightLabels.resolve("不存在", candidates, "纸白"))
        assertEquals("烛光", CandlelightLabels.resolve("烛光", candidates, "纸白"))
        assertEquals("暗色", CandlelightLabels.resolve("  暗色 ", candidates, "纸白"))
    }
}
