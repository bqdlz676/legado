package io.legado.app.ui.map.fallback

import io.legado.app.core.fallback.FallbackReason
import io.legado.app.core.fallback.SceneDecision
import io.legado.app.core.fallback.SceneMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * MAP-INK-01 桥接层单测：GL 丢失自动兜底、恢复自动回 3D、自选水墨不重试、
 * 手动恢复资格、最差兜底 TEXT_ONLY。纯 JVM，无 Android 依赖。
 */
class MapSceneFallbackBridgeTest {

    private fun bridge() = MapSceneFallbackBridge()

    @Test
    fun `GL 丢失自动切水墨并挂重试提示`() {
        val b = bridge()
        val d = b.evaluate(packAvailable = true, glAvailable = false, configAvailable = true, textReadable = true)
        assertEquals(SceneMode.INK_2D, d.mode)
        assertEquals(SceneDecision.HINT_GL_AUTO_FALLBACK, d.hint)
        assertTrue(d.shouldRetry3D)
        assertTrue(FallbackReason.GL_LOST in d.reasons)
        assertTrue(b.isAutoGlFallback)
    }

    @Test
    fun `GL 恢复后自动回 3D 提示归零`() {
        val b = bridge()
        b.evaluate(packAvailable = true, glAvailable = false, configAvailable = true, textReadable = true)
        b.reportProbeResult(restored = true)
        val d = b.evaluate(packAvailable = true, glAvailable = true, configAvailable = true, textReadable = true)
        assertEquals(SceneMode.NORMAL_3D, d.mode)
        assertFalse(d.shouldRetry3D)
        assertEquals(null, d.hint)
        assertFalse(b.isAutoGlFallback)
    }

    @Test
    fun `用户自选水墨不重试不出自动提示`() {
        val b = bridge()
        b.chooseUserInkMode()
        val d = b.evaluate(packAvailable = true, glAvailable = false, configAvailable = true, textReadable = true)
        assertEquals(SceneMode.INK_2D, d.mode)
        assertFalse(d.shouldRetry3D)
        assertEquals(null, d.hint)
        assertFalse(b.isAutoGlFallback)
    }

    @Test
    fun `手动恢复仅自动兜底且有资格时成立`() {
        val b = bridge()
        b.evaluate(packAvailable = true, glAvailable = false, configAvailable = true, textReadable = true)
        assertTrue(b.requestManualRecovery())
        // 正常 3D 态手动恢复幂等 false
        val other = bridge()
        other.evaluate(packAvailable = true, glAvailable = true, configAvailable = true, textReadable = true)
        assertFalse(other.requestManualRecovery())
    }

    @Test
    fun `水墨资源也缺失时退纯原文模式`() {
        val b = bridge()
        val d = b.evaluate(
            packAvailable = false,
            glAvailable = false,
            configAvailable = false,
            textReadable = true,
            ink2dAvailable = false,
        )
        assertEquals(SceneMode.TEXT_ONLY, d.mode)
    }

    @Test
    fun `复位后状态与自选标记清空`() {
        val b = bridge()
        b.chooseUserInkMode()
        b.evaluate(packAvailable = true, glAvailable = false, configAvailable = true, textReadable = true)
        b.reset()
        assertEquals(SceneMode.TEXT_ONLY, b.mode)
        assertFalse(b.isAutoGlFallback)
    }
}
