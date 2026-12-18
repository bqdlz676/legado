package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SandboxInkCurve 墨爆生命曲线单测（纯 JVM，不依赖 Android / Robolectric）。
 *
 * 口径：进度由测试逐点传入，断言全部落在数值上 —— 起点/峰顶/衔接/终点 alpha、
 * 101 采样点闭区间与半径单调、抖动可复现与种子差分、分层边界、三层 alpha 共用
 * 而抖动倍率放大、NaN / 无穷 / 负进度兜底、墨雾抖动上限。
 */
class SandboxInkCurveTest {

    private companion object {
        private const val EPS = 1e-4f
        private const val SAMPLES = 101
    }

    @Test
    fun `进度0透明度为0`() {
        assertEquals(0f, SandboxInkCurve.alphaAt(0f), EPS)
    }

    @Test
    fun `进度0点15附近透明度接近0点9`() {
        assertEquals(0.9f, SandboxInkCurve.alphaAt(0.15f), EPS)
    }

    @Test
    fun `进度0点55两侧透明度连续差小于1e-3`() {
        val before = SandboxInkCurve.alphaAt(0.55f - 1e-4f)
        val after = SandboxInkCurve.alphaAt(0.55f + 1e-4f)
        assertTrue(kotlin.math.abs(before - after) < 1e-3f)
    }

    @Test
    fun `进度1透明度为0`() {
        assertEquals(0f, SandboxInkCurve.alphaAt(1f), EPS)
    }

    @Test
    fun `一百采样点透明度落在0到0点9闭区间`() {
        for (i in 0 until SAMPLES) {
            val p = i / (SAMPLES - 1).toFloat()
            val alpha = SandboxInkCurve.alphaAt(p)
            assertTrue("alpha=$alpha at p=$p", alpha >= 0f && alpha <= 0.9f)
        }
    }

    @Test
    fun `一百采样点半径倍率单调非减`() {
        var prev = SandboxInkCurve.radiusScaleAt(0f)
        for (i in 1 until SAMPLES) {
            val p = i / (SAMPLES - 1).toFloat()
            val now = SandboxInkCurve.radiusScaleAt(p)
            assertTrue("radius $prev -> $now at p=$p", now >= prev - 1e-6f)
            prev = now
        }
    }

    @Test
    fun `一百采样点半径倍率不越0点35到1点35`() {
        for (i in 0 until SAMPLES) {
            val p = i / (SAMPLES - 1).toFloat()
            val r = SandboxInkCurve.radiusScaleAt(p)
            assertTrue("radius=$r at p=$p", r >= 0.35f - 1e-6f && r <= 1.35f + 1e-6f)
        }
    }

    @Test
    fun `半径端点取0点35与1点35`() {
        assertEquals(0.35f, SandboxInkCurve.radiusScaleAt(0f), EPS)
        assertEquals(1.35f, SandboxInkCurve.radiusScaleAt(1f), EPS)
    }

    @Test
    fun `同种子同进度抖动可复现两次调用相等`() {
        val first = SandboxInkCurve.sample(0.3f, 42, InkLayer.CORE)
        val second = SandboxInkCurve.sample(0.3f, 42, InkLayer.CORE)
        assertEquals(first.jitter, second.jitter, EPS)
        assertEquals(first.alpha, second.alpha, EPS)
        assertEquals(first.radiusScale, second.radiusScale, EPS)
    }

    @Test
    fun `不同种子同进度抖动不同`() {
        val a = SandboxInkCurve.sample(0.3f, 1, InkLayer.CORE)
        val b = SandboxInkCurve.sample(0.3f, 999, InkLayer.CORE)
        assertTrue(kotlin.math.abs(a.jitter - b.jitter) > 1e-4f)
    }

    @Test
    fun `分层边界0点44为墨芯`() {
        assertEquals(InkLayer.CORE, SandboxInkCurve.layerOf(0.44f))
    }

    @Test
    fun `分层边界0点46为墨晕`() {
        assertEquals(InkLayer.HALO, SandboxInkCurve.layerOf(0.46f))
    }

    @Test
    fun `分层边界0点79为墨晕`() {
        assertEquals(InkLayer.HALO, SandboxInkCurve.layerOf(0.79f))
    }

    @Test
    fun `分层边界0点81为墨雾`() {
        assertEquals(InkLayer.MIST, SandboxInkCurve.layerOf(0.81f))
    }

    @Test
    fun `分层临界点0点45为墨晕0点8为墨雾`() {
        assertEquals(InkLayer.HALO, SandboxInkCurve.layerOf(0.45f))
        assertEquals(InkLayer.MIST, SandboxInkCurve.layerOf(0.8f))
    }

    @Test
    fun `同进度三层透明度相同抖动按1点0比1点8比2点6放大`() {
        val core = SandboxInkCurve.sample(0.3f, 42, InkLayer.CORE)
        val halo = SandboxInkCurve.sample(0.3f, 42, InkLayer.HALO)
        val mist = SandboxInkCurve.sample(0.3f, 42, InkLayer.MIST)
        assertEquals(core.alpha, halo.alpha, EPS)
        assertEquals(core.alpha, mist.alpha, EPS)
        assertEquals(core.radiusScale, halo.radiusScale, EPS)
        assertEquals(core.radiusScale, mist.radiusScale, EPS)
        assertTrue(kotlin.math.abs(core.jitter) > 1e-5f)
        assertEquals(1.8f, kotlin.math.abs(halo.jitter) / kotlin.math.abs(core.jitter), EPS)
        assertEquals(2.6f, kotlin.math.abs(mist.jitter) / kotlin.math.abs(core.jitter), EPS)
    }

    @Test
    fun `NaN进度按0处理`() {
        val sample = SandboxInkCurve.sample(Float.NaN, 7, InkLayer.CORE)
        assertEquals(0f, sample.alpha, EPS)
        assertEquals(0.35f, sample.radiusScale, EPS)
        assertEquals(0f, sample.jitter, EPS)
        assertEquals(InkLayer.CORE, sample.layer)
    }

    @Test
    fun `正无穷按1处理负无穷按0处理`() {
        val plus = SandboxInkCurve.sample(Float.POSITIVE_INFINITY, 7, InkLayer.CORE)
        assertEquals(0f, plus.alpha, EPS)
        assertEquals(1.35f, plus.radiusScale, EPS)
        val minus = SandboxInkCurve.sample(Float.NEGATIVE_INFINITY, 7, InkLayer.CORE)
        assertEquals(0f, minus.alpha, EPS)
        assertEquals(0.35f, minus.radiusScale, EPS)
    }

    @Test
    fun `负进度按0处理`() {
        val sample = SandboxInkCurve.sample(-1f, 7, InkLayer.CORE)
        assertEquals(0f, sample.alpha, EPS)
        assertEquals(0.35f, sample.radiusScale, EPS)
        assertEquals(0f, sample.jitter, EPS)
    }

    @Test
    fun `进度0点5墨雾抖动绝对值不超1点4`() {
        val mist = SandboxInkCurve.sample(0.5f, 123, InkLayer.MIST)
        assertTrue(kotlin.math.abs(mist.jitter) <= 1.4f + 1e-6f)
    }
}
