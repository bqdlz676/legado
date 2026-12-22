package io.legado.app.core.fallback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * [SceneFallbackRuntime] core 侧入口门面单测（纯 JVM，无平台依赖）。
 *
 * 断言回源生产件：门面只转发控制器规则，不新增决策；正常路径出 3D；GL 丢失切水墨并挂自动提示、
 * 允许手动恢复；用户自选水墨不重试、不出自动提示；reset 清空决策与计数。不锁私有字段与内部顺序。
 */
class SceneFallbackRuntimeTest {

    @Before
    fun setUp() {
        // 门面是进程内单例，用例间必须复位，避免上一条的重试 / 自选标记污染下一条。
        SceneFallbackRuntime.reset()
    }

    private fun snapshot(
        pack: Boolean = true,
        gl: Boolean = true,
        config: Boolean = true,
        text: Boolean = true,
        ink2d: Boolean = true,
    ) = SceneAvailabilitySnapshot(
        packAvailable = pack,
        glAvailable = gl,
        configAvailable = config,
        textReadable = text,
        ink2dAvailable = ink2d,
    )

    @Test
    fun `全部可用经门面决策正常3D并回读快照`() {
        val decision = SceneFallbackRuntime.evaluate(snapshot())
        assertEquals(SceneMode.NORMAL_3D, decision.mode)
        assertFalse(decision.shouldRetry3D)
        assertNull(decision.hint)
        assertNotNull(SceneFallbackRuntime.currentDecision)
        assertEquals(0, SceneFallbackRuntime.currentCounters.total)
        assertNull(SceneFallbackRuntime.lastTriggerReason)
    }

    @Test
    fun `GL丢失经门面切水墨挂自动提示且手动恢复可用`() {
        val decision = SceneFallbackRuntime.evaluate(snapshot(gl = false))
        assertEquals(SceneMode.INK_2D, decision.mode)
        assertEquals(SceneDecision.HINT_GL_AUTO_FALLBACK, decision.hint)
        assertTrue(SceneFallbackRuntime.currentCounters.countOf(FallbackReason.GL_LOST) > 0)

        // 自动兜底且未耗尽：手动恢复应被受理并清零冷却。
        assertTrue(SceneFallbackRuntime.requestManualRecovery())
        SceneFallbackRuntime.reportProbeResult(false)
        SceneFallbackRuntime.advanceTick()
    }

    @Test
    fun `用户自选水墨不重试不出自动提示`() {
        SceneFallbackRuntime.chooseUserInkMode()
        val decision = SceneFallbackRuntime.evaluate(snapshot(gl = false))
        assertEquals(SceneMode.INK_2D, decision.mode)
        assertFalse(decision.shouldRetry3D)
        assertNull(decision.hint)
        // 自选态不受理手动 3D 恢复。
        assertFalse(SceneFallbackRuntime.requestManualRecovery())
    }

    @Test
    fun `退出自选水墨回到自动兜底规则`() {
        SceneFallbackRuntime.chooseUserInkMode()
        SceneFallbackRuntime.leaveUserInkMode()
        val decision = SceneFallbackRuntime.evaluate(snapshot(gl = false))
        assertEquals(SceneMode.INK_2D, decision.mode)
        assertEquals(SceneDecision.HINT_GL_AUTO_FALLBACK, decision.hint)
    }

    @Test
    fun `复位清空决策与触发计数`() {
        SceneFallbackRuntime.evaluate(snapshot(pack = false))
        assertNotNull(SceneFallbackRuntime.currentDecision)
        assertTrue(SceneFallbackRuntime.currentCounters.total > 0)

        SceneFallbackRuntime.reset()
        assertNull(SceneFallbackRuntime.currentDecision)
        assertNull(SceneFallbackRuntime.lastTriggerReason)
        assertEquals(0, SceneFallbackRuntime.currentCounters.total)
    }
}
