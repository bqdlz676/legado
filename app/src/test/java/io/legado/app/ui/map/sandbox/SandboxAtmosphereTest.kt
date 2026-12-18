package io.legado.app.ui.map.sandbox

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 远景大气衰减单测。
 *
 * 雾是最容易「看着差不多就过」的层：断点取值、封顶、越界夹紧、单调方向全部用数值断言，
 * 不靠渲染目测；深度口径与 SandboxConfig 的起雾 / 最远距离一一对应。
 */
class SandboxAtmosphereTest {

    private val near = SandboxConfig.FOG_START_UNITS
    private val far = SandboxConfig.CAMERA_MAX_DISTANCE

    @Test
    fun `深度0处雾为零`() {
        assertEquals(0f, SandboxAtmosphere.fogFactor(0.0), 1e-6f)
    }

    @Test
    fun `负深度雾为零`() {
        assertEquals(0f, SandboxAtmosphere.fogFactor(-120.0), 1e-6f)
    }

    @Test
    fun `恰为起雾距离雾为零`() {
        assertEquals(0f, SandboxAtmosphere.fogFactor(near), 1e-6f)
    }

    @Test
    fun `最远相机距离雾达上限`() {
        assertEquals(SandboxAtmosphere.MAX_FOG, SandboxAtmosphere.fogFactor(far), 1e-4f)
    }

    @Test
    fun `远超远端雾仍封顶不溢出`() {
        assertEquals(SandboxAtmosphere.MAX_FOG, SandboxAtmosphere.fogFactor(100_000.0), 1e-4f)
    }

    @Test
    fun `NaN深度结果非NaN`() {
        val fog = SandboxAtmosphere.fogFactor(Double.NaN)
        assertTrue(!fog.isNaN() && fog == 0f)
    }

    @Test
    fun `Infinity深度结果非NaN`() {
        val fog = SandboxAtmosphere.fogFactor(Double.POSITIVE_INFINITY)
        assertTrue(!fog.isNaN() && fog == 0f)
    }

    @Test
    fun `远端不大于近端退化为阶跃`() {
        // 等宽区间：近端以内 0，≥near 满雾；零宽 / 反向区间同样不退化成除零异常。
        assertEquals(0f, SandboxAtmosphere.fogFactor(50.0, 100.0, 100.0), 1e-6f)
        assertEquals(SandboxAtmosphere.MAX_FOG, SandboxAtmosphere.fogFactor(150.0, 100.0, 100.0), 1e-4f)
        assertEquals(SandboxAtmosphere.MAX_FOG, SandboxAtmosphere.fogFactor(150.0, 100.0, 50.0), 1e-4f)
    }

    @Test
    fun `中段雾浓度严格单调递增`() {
        val samples = listOf(0.1, 0.3, 0.5, 0.7, 0.9).map {
            SandboxAtmosphere.fogFactor(near + (far - near) * it)
        }
        for (i in 1 until samples.size) {
            assertTrue(samples[i] > samples[i - 1])
        }
    }

    @Test
    fun `混色零雾返回原色`() {
        val color = SandboxTokens.textPrimary
        val haze = SandboxTokens.bgPage
        assertEquals(color, SandboxAtmosphere.blend(color, haze, 0f))
    }

    @Test
    fun `混色满雾返回雾色`() {
        val color = SandboxTokens.textPrimary
        val haze = SandboxTokens.bgPage
        assertEquals(haze, SandboxAtmosphere.blend(color, haze, 1f))
    }

    @Test
    fun `雾值越界被夹紧`() {
        val color = SandboxTokens.textPrimary
        val haze = SandboxTokens.bgPage
        assertEquals(color, SandboxAtmosphere.blend(color, haze, -1f))
        assertEquals(haze, SandboxAtmosphere.blend(color, haze, 2f))
    }

    @Test
    fun `雾色等于绢帛暗底`() {
        assertEquals(SandboxTokens.bgPage, SandboxAtmosphere.hazeColor())
    }

    @Test
    fun `最近处透明度等于基准`() {
        val base = 0.8f
        assertEquals(base, SandboxAtmosphere.depthAlpha(0.0, base), 1e-6f)
    }

    @Test
    fun `最远处透明度不被抹除`() {
        val base = 0.8f
        val alpha = SandboxAtmosphere.depthAlpha(far, base)
        assertTrue(alpha >= base * 0.15f - 1e-4f)
        assertTrue(alpha <= base + 1e-6f)
    }
}
