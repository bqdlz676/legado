package io.legado.app.help.candlelight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 环境光（固定档 / 自适应档）接入烛光参数后的纯 JVM 单测（零 Compose / Android）。
 *
 * 覆盖：FIXED 原样保留、ADAPTIVE 衰减系数（暗环境全量 / 中点 0.75 / 亮光 0.5）、
 * 随环境变亮单调不增、非法浮点不抛异常且落回合法区间、门禁与环境档组合、自动亮度开关映射。
 *
 * 这组用例只判数值口径，不判像素观感；环境亮度来源由宿主接线层喂入，本件不读传感器。
 */
class CandlelightAmbienceTuningTest {

    private val eps = 1e-4f

    private fun params(b: Float, w: Float, v: Float, g: Float = 0.25f) =
        CandlelightParams.normalize(true, b, w, v, g)

    @Test
    fun `FIXED 档不随环境亮度变，任意 level 亮度原样返回`() {
        val base = params(0.7f, 0.5f, 0.5f)
        listOf(0f, 0.25f, 0.5f, 0.75f, 1f, Float.NaN).forEach { level ->
            assertEquals(
                0.7f,
                CandlelightTuning.effectiveBrightness(base, CandlelightAmbience.FIXED, level),
                eps,
            )
        }
    }

    @Test
    fun `ADAPTIVE 系数：暗环境全量 中点 0.75 亮光 0.5`() {
        val base = params(0.8f, 0.5f, 0.5f)
        assertEquals(0.8f, CandlelightTuning.effectiveBrightness(base, CandlelightAmbience.ADAPTIVE, 0f), eps)
        assertEquals(0.6f, CandlelightTuning.effectiveBrightness(base, CandlelightAmbience.ADAPTIVE, 0.5f), eps)
        assertEquals(0.4f, CandlelightTuning.effectiveBrightness(base, CandlelightAmbience.ADAPTIVE, 1f), eps)
    }

    @Test
    fun `ADAPTIVE 随环境变亮单调不增`() {
        val levels = listOf(0f, 0.25f, 0.5f, 0.75f, 1f)
        val base = params(0.8f, 0.5f, 0.5f)
        var prev = CandlelightTuning.effectiveBrightness(base, CandlelightAmbience.ADAPTIVE, levels[0])
        for (i in 1 until levels.size) {
            val cur = CandlelightTuning.effectiveBrightness(base, CandlelightAmbience.ADAPTIVE, levels[i])
            assertTrue("level ${levels[i]} 不应高于前段（$prev → $cur）", cur <= prev + eps)
            prev = cur
        }
    }

    @Test
    fun `输出永远夹在 0 到 1，非法浮点不抛异常`() {
        listOf(0f, 0.5f, 1f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY).forEach { b ->
            listOf(CandlelightAmbience.FIXED, CandlelightAmbience.ADAPTIVE).forEach { mode ->
                listOf(0f, 0.5f, 1f, Float.NaN).forEach { level ->
                    val out = CandlelightTuning.effectiveBrightness(params(b, 0.5f, 0.5f), mode, level)
                    assertTrue("$b/$mode/$level 越界：$out", out in 0f..1f)
                }
            }
        }
        // 绕过 normalize 直接喂 NaN base：基线模型回落缺省强度，FIXED 下原样取缺省档
        val raw = CandlelightParams(enabled = true, brightness = Float.NaN, warmth = 0.5f, vignette = 0.5f, grain = 0.25f)
        val fallback = CandlelightTuning.effectiveBrightness(raw, CandlelightAmbience.FIXED, 0f)
        assertEquals(CandlelightParams.DEFAULT_BRIGHTNESS, fallback, eps)
        assertTrue(fallback in 0f..1f)
    }

    @Test
    fun `门禁关闭时整层返回 disabled，不算环境亮度`() {
        val out = CandlelightTuning.gateWithAmbience(
            params(1f, 1f, 1f),
            candlelightOn = false,
            vignetteOn = false,
            ambience = CandlelightAmbience.ADAPTIVE,
            ambientLevel = 1f,
        )
        assertFalse(out.enabled)
        assertEquals(0f, out.brightness, eps)
        assertEquals(0f, out.vignette, eps)
        assertEquals(0f, out.grain, eps)
    }

    @Test
    fun `门禁开但无暗角时暗角归零，暖度与颗粒保留`() {
        val out = CandlelightTuning.gateWithAmbience(
            params(0.7f, 0.4f, 0.8f),
            candlelightOn = true,
            vignetteOn = false,
            ambience = CandlelightAmbience.FIXED,
            ambientLevel = 0.3f,
        )
        assertTrue(out.enabled)
        assertEquals(0f, out.vignette, eps)
        assertEquals(0.4f, out.warmth, eps)
        assertEquals(0.7f, out.brightness, eps)
    }

    @Test
    fun `ADAPTIVE 亮环境压亮度，FIXED 同环境不动`() {
        val base = params(0.8f, 0.6f, 0.5f)
        val adaptive = CandlelightTuning.gateWithAmbience(
            base,
            candlelightOn = true,
            vignetteOn = true,
            ambience = CandlelightAmbience.ADAPTIVE,
            ambientLevel = 1f,
        )
        assertTrue(adaptive.brightness < base.brightness - eps)
        assertEquals(base.brightness * 0.5f, adaptive.brightness, eps)

        val fixed = CandlelightTuning.gateWithAmbience(
            base,
            candlelightOn = true,
            vignetteOn = true,
            ambience = CandlelightAmbience.FIXED,
            ambientLevel = 1f,
        )
        assertEquals(base.brightness, fixed.brightness, eps)

        // warmth / vignette / grain 不随环境档变
        assertEquals(base.warmth, adaptive.warmth, eps)
        assertEquals(base.vignette, adaptive.vignette, eps)
        assertEquals(base.grain, adaptive.grain, eps)
    }

    @Test
    fun `ADAPTIVE 暗环境保留全量暖光`() {
        val base = params(0.6f, 0.5f, 0.5f)
        val out = CandlelightTuning.gateWithAmbience(
            base,
            candlelightOn = true,
            vignetteOn = true,
            ambience = CandlelightAmbience.ADAPTIVE,
            ambientLevel = 0f,
        )
        assertEquals(base.brightness, out.brightness, eps)
    }

    @Test
    fun `自动亮度开关映射环境模式`() {
        assertEquals(CandlelightAmbience.ADAPTIVE, CandlelightTuning.ambienceFromAuto(true))
        assertEquals(CandlelightAmbience.FIXED, CandlelightTuning.ambienceFromAuto(false))
    }
}
