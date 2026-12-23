package io.legado.app.core.fallback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SceneFallbackController] 轻提示 + 手动恢复 + 用户自选水墨区分单测（纯 JVM，无平台依赖）。
 *
 * 断言回源 MAP-FALLBACK-01：GL 丢失自动兜底出 2D 水墨并挂轻提示；GL 恢复后回 3D、提示清零；
 * 重试耗尽仍水墨可读、提示保留；用户主动选水墨不挂提示、不重试；手动恢复只在自动兜底且有
 * 资格时清冷却放行，其余状态幂等 false 不抛；配置缺失回落标志不影响提示。
 */
class SceneFallbackHintRecoveryTest {

    private fun snapshot(
        pack: Boolean = true,
        gl: Boolean = true,
        config: Boolean = true,
        text: Boolean = true,
        ink2d: Boolean = true,
        inkChosen: Boolean = false,
    ) = SceneAvailabilitySnapshot(
        packAvailable = pack,
        glAvailable = gl,
        configAvailable = config,
        textReadable = text,
        ink2dAvailable = ink2d,
        inkModeUserChosen = inkChosen,
    )

    @Test
    fun `GL丢失自动兜底出水墨且挂自动提示`() {
        // 断言：GL 丢失场景 2D 可见 + 提示出现。红点：仍出 3D、提示为 null 或文案不符。
        val controller = SceneFallbackController()
        val decision = controller.evaluate(snapshot(gl = false))
        assertEquals(SceneMode.INK_2D, decision.mode)
        assertEquals(SceneDecision.HINT_GL_AUTO_FALLBACK, decision.hint)
        assertTrue(decision.shouldRetry3D)
        assertTrue(decision.reasons.contains(FallbackReason.GL_LOST))
    }

    @Test
    fun `GL恢复evaluate回到3D且提示清零`() {
        // 断言：恢复后回 3D。红点：恢复后仍挂水墨或提示未清。
        val controller = SceneFallbackController()
        controller.evaluate(snapshot(gl = false))
        val restored = controller.evaluate(snapshot(gl = true))
        assertEquals(SceneMode.NORMAL_3D, restored.mode)
        assertNull(restored.hint)
        assertFalse(restored.shouldRetry3D)
        assertFalse(restored.retryState.retrying)
    }

    @Test
    fun `探针上报恢复后回到3D且提示清零`() {
        // 断言：reportProbeResult(true) 路径同样回 3D、提示清零。
        val controller = SceneFallbackController()
        controller.evaluate(snapshot(gl = false))
        controller.reportProbeResult(restored = true)
        val decision = controller.evaluate(snapshot(gl = true))
        assertEquals(SceneMode.NORMAL_3D, decision.mode)
        assertNull(decision.hint)
        assertFalse(decision.retryState.retrying)
    }

    @Test
    fun `重试耗尽仍水墨可读且提示保留`() {
        // kill switch：重试失败保持 2D 可读，提示仍在；不再发起后台探针。
        val controller = SceneFallbackController(RetryPolicy(maxAttempts = 1, cooldownTicks = 1))
        controller.evaluate(snapshot(gl = false))
        controller.reportProbeResult(restored = false)
        val decision = controller.evaluate(snapshot(gl = false))
        assertEquals(SceneMode.INK_2D, decision.mode)
        assertEquals(SceneDecision.HINT_GL_AUTO_FALLBACK, decision.hint)
        assertFalse(decision.shouldRetry3D)
        assertEquals(1, decision.retryState.attempts)
    }

    @Test
    fun `控制器方法主动选水墨不出提示且不重试`() {
        // 区分自动兜底与用户选择：自选水墨即便 GL 可用也停留水墨，不重试、不挂自动提示。
        val controller = SceneFallbackController()
        controller.chooseUserInkMode()
        val decision = controller.evaluate(snapshot(gl = true))
        assertEquals(SceneMode.INK_2D, decision.mode)
        assertNull(decision.hint)
        assertFalse(decision.shouldRetry3D)
        assertFalse(decision.retryState.retrying)
    }

    @Test
    fun `快照自选水墨不出提示且不重试`() {
        // 等价入口：快照位 inkModeUserChosen=true 同样走自选规则，不伪装成自动兜底。
        val controller = SceneFallbackController()
        val decision = controller.evaluate(snapshot(gl = false, inkChosen = true))
        assertEquals(SceneMode.INK_2D, decision.mode)
        assertNull(decision.hint)
        assertFalse(decision.shouldRetry3D)
        assertFalse(decision.retryState.retrying)
    }

    @Test
    fun `手动恢复在自动兜底态清冷却立即可再探`() {
        // 断言：自动兜底且有资格时 requestManualRecovery=true，冷却清零，下一拍允许探针；GL 恢复即回 3D。
        val controller = SceneFallbackController(RetryPolicy(maxAttempts = 3, cooldownTicks = 1))
        controller.evaluate(snapshot(gl = false))
        controller.reportProbeResult(restored = false)
        val cooled = controller.evaluate(snapshot(gl = false))
        assertEquals(1, cooled.retryState.ticksRemaining)

        assertTrue(controller.requestManualRecovery())

        val warmed = controller.evaluate(snapshot(gl = false))
        assertEquals(0, warmed.retryState.ticksRemaining)
        assertTrue(warmed.shouldRetry3D)

        val restored = controller.evaluate(snapshot(gl = true))
        assertEquals(SceneMode.NORMAL_3D, restored.mode)
        assertNull(restored.hint)
    }

    @Test
    fun `手动恢复在非兜底态幂等返回false不抛`() {
        // 边界：正常 3D、缺包兜底、自选水墨、已恢复态调用均幂等 false，不抛、不改状态。
        val controller = SceneFallbackController()

        assertFalse(controller.requestManualRecovery())

        controller.evaluate(snapshot(pack = false))
        assertFalse(controller.requestManualRecovery())

        controller.chooseUserInkMode()
        controller.evaluate(snapshot(gl = true))
        assertFalse(controller.requestManualRecovery())

        controller.leaveUserInkMode()
        controller.evaluate(snapshot(gl = true))
        assertFalse(controller.requestManualRecovery())
    }

    @Test
    fun `耗尽后手动恢复无资格返回false`() {
        // 边界：重试已耗尽不再具备手动恢复资格，返回 false 且不回滚轮次。
        val controller = SceneFallbackController(RetryPolicy(maxAttempts = 1, cooldownTicks = 1))
        controller.evaluate(snapshot(gl = false))
        controller.reportProbeResult(restored = false)
        controller.evaluate(snapshot(gl = false))
        assertFalse(controller.requestManualRecovery())
        assertEquals(1, controller.currentDecision?.retryState?.attempts)
    }

    @Test
    fun `配置缺失回落标志不影响提示`() {
        // 配置缺失只置回落标志，不出图兜底、不挂 GL 提示。
        val controller = SceneFallbackController()
        val decision = controller.evaluate(snapshot(config = false))
        assertEquals(SceneMode.NORMAL_3D, decision.mode)
        assertTrue(decision.configFellBackToDefaults)
        assertNull(decision.hint)
        assertFalse(decision.shouldRetry3D)
    }

    @Test
    fun `退出自选水墨后回到自动兜底重试规则`() {
        // 二阶影响：leaveUserInkMode 后再次 evaluate，GL 丢失按自动兜底进入重试并挂提示。
        val controller = SceneFallbackController()
        controller.chooseUserInkMode()
        controller.evaluate(snapshot(gl = false))
        controller.leaveUserInkMode()

        val decision = controller.evaluate(snapshot(gl = false))
        assertEquals(SceneMode.INK_2D, decision.mode)
        assertEquals(SceneDecision.HINT_GL_AUTO_FALLBACK, decision.hint)
        assertTrue(decision.shouldRetry3D)
        assertTrue(decision.retryState.retrying)
    }
}
