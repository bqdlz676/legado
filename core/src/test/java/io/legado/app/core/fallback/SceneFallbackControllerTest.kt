package io.legado.app.core.fallback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SceneFallbackController] 单一兜底控制器单测（纯 JVM，无平台依赖）。
 *
 * 断言回源生产件 KDoc 规则：全部正常出 3D；缺包按原文可读位伴随原文；GL 丢失切水墨并后台重试；
 * 配置缺失只回落默认值不改模式；重试推进 / 恢复 / 耗尽；非法迁移安全忽略；触发计数按新进入累加；
 * 穷举可用性组合模式恒非空。不锁私有字段与内部集合顺序。
 */
class SceneFallbackControllerTest {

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
    fun `全部可用决策为正常3D且无回落标志`() {
        // 红点：正常路径被误判兜底，模式 / 回落标志 / 重试标志任一断言会红。
        val decision = SceneFallbackController().evaluate(snapshot())
        assertEquals(SceneMode.NORMAL_3D, decision.mode)
        assertFalse(decision.configFellBackToDefaults)
        assertFalse(decision.shouldRetry3D)
        assertTrue(decision.reasons.isEmpty())
    }

    @Test
    fun `缺包原文可读决策水墨伴随原文`() {
        // 红点：缺包未走水墨兜底，或原文伴随位写反，模式 / 伴随断言会红。
        val decision = SceneFallbackController().evaluate(snapshot(pack = false, text = true))
        assertEquals(SceneMode.INK_2D, decision.mode)
        assertTrue(decision.textAccompanies)
        assertTrue(decision.reasons.contains(FallbackReason.PACK_MISSING))
    }

    @Test
    fun `缺包原文不可读仍出水墨模式不空白`() {
        // 边界：原文不可读也不允许出空白模式，水墨仍是正式出图模式。
        val decision = SceneFallbackController().evaluate(snapshot(pack = false, text = false))
        assertEquals(SceneMode.INK_2D, decision.mode)
        assertFalse(decision.textAccompanies)
    }

    @Test
    fun `GL丢失切水墨并进入后台重试`() {
        // 红点：GL 丢失仍出 3D，或未进入重试态 / 未置后台重试标志。
        val controller = SceneFallbackController()
        val decision = controller.evaluate(snapshot(gl = false))
        assertEquals(SceneMode.INK_2D, decision.mode)
        assertTrue(decision.shouldRetry3D)
        assertTrue(decision.retryState.retrying)
        assertEquals(0, decision.retryState.attempts)
        assertTrue(decision.reasons.contains(FallbackReason.GL_LOST))
    }

    @Test
    fun `配置缺失回落内置默认且不改出图模式`() {
        // 红点：配置缺失被误判成出图兜底；其余正常时仍应出 3D，仅回落标志为真。
        val decision = SceneFallbackController().evaluate(snapshot(config = false))
        assertEquals(SceneMode.NORMAL_3D, decision.mode)
        assertTrue(decision.configFellBackToDefaults)
        assertTrue(decision.reasons.contains(FallbackReason.CONFIG_MISSING))
    }

    @Test
    fun `GL恢复退出重试回到3D`() {
        // 红点：GL 恢复后重试态未退出，或模式未回 3D。
        val controller = SceneFallbackController()
        controller.evaluate(snapshot(gl = false))
        val restored = controller.evaluate(snapshot(gl = true))
        assertEquals(SceneMode.NORMAL_3D, restored.mode)
        assertFalse(restored.retryState.retrying)
        assertEquals(0, restored.retryState.attempts)
        assertFalse(restored.shouldRetry3D)
    }

    @Test
    fun `探针失败累加轮次并进入冷却`() {
        // 红点：失败未累加轮次，或冷却 tick 未置位。
        val controller = SceneFallbackController(RetryPolicy(maxAttempts = 3, cooldownTicks = 1))
        controller.evaluate(snapshot(gl = false))
        controller.reportProbeResult(restored = false)
        val decision = controller.evaluate(snapshot(gl = false))
        assertEquals(1, decision.retryState.attempts)
        assertEquals(1, decision.retryState.ticksRemaining)
        assertFalse(decision.shouldRetry3D)
    }

    @Test
    fun `冷却推进后允许再次探针`() {
        // 红点：tick 推进未递减冷却，冷却到点仍禁止重试。
        val controller = SceneFallbackController(RetryPolicy(cooldownTicks = 1))
        controller.evaluate(snapshot(gl = false))
        controller.reportProbeResult(restored = false)
        controller.advanceTick()
        val decision = controller.evaluate(snapshot(gl = false))
        assertEquals(0, decision.retryState.ticksRemaining)
        assertTrue(decision.shouldRetry3D)
    }

    @Test
    fun `重试耗尽不再发起后台重试`() {
        // 红点：耗尽后仍报 shouldRetry，违背最多探针次数约束。
        val controller = SceneFallbackController(RetryPolicy(maxAttempts = 1, cooldownTicks = 1))
        controller.evaluate(snapshot(gl = false))
        controller.reportProbeResult(restored = false)
        val decision = controller.evaluate(snapshot(gl = false))
        assertFalse(decision.shouldRetry3D)
        assertEquals(1, decision.retryState.attempts)
    }

    @Test
    fun `未丢GL上报探针结果被安全忽略`() {
        // 非法迁移：未在重试中上报探针，不抛异常、不产生状态与计数。
        val controller = SceneFallbackController()
        controller.reportProbeResult(restored = false)
        controller.reportProbeResult(restored = true)
        assertFalse(controller.currentCounters.total > 0)
        assertEquals(null, controller.currentDecision)
    }

    @Test
    fun `未在重试中推进tick被安全忽略`() {
        // 非法迁移：未在重试中推 tick，不抛异常、不产生计数。
        val controller = SceneFallbackController()
        controller.advanceTick()
        assertEquals(0, controller.currentCounters.total)
    }

    @Test
    fun `反复evaluate同一兜底态不重复计数`() {
        // 红点：同一兜底态每次 evaluate 都累加，触发计数被刷爆。
        val controller = SceneFallbackController()
        controller.evaluate(snapshot(pack = false))
        controller.evaluate(snapshot(pack = false))
        controller.evaluate(snapshot(pack = false))
        assertEquals(1, controller.currentCounters.packMissing)
    }

    @Test
    fun `重新进入兜底原因再次计数`() {
        // 红点：退出兜底后再进入，计数未二次累加。
        val controller = SceneFallbackController()
        controller.evaluate(snapshot(pack = false))
        controller.evaluate(snapshot(pack = true))
        controller.evaluate(snapshot(pack = false))
        assertEquals(2, controller.currentCounters.packMissing)
    }

    @Test
    fun `穷举可用性快照组合模式恒非空`() {
        // 不空白不变量：四个布尔位全组合（16 组）模式恒在枚举内、决策恒非空。
        val controller = SceneFallbackController()
        for (pack in listOf(true, false)) {
            for (gl in listOf(true, false)) {
                for (config in listOf(true, false)) {
                    for (text in listOf(true, false)) {
                        val decision = controller.evaluate(snapshot(pack, gl, config, text))
                        assertNotNull(decision.mode)
                        assertTrue(SceneMode.values().contains(decision.mode))
                        assertEquals(text, decision.textAccompanies)
                        assertNotNull(decision.reasons)
                    }
                }
            }
        }
    }

    @Test
    fun `水墨资源不可用退纯原文兜底`() {
        // 边界：2D 水墨资源也不可用时退最差兜底 TEXT_ONLY，模式仍非空。
        val packMissing = SceneFallbackController().evaluate(snapshot(pack = false, ink2d = false))
        assertEquals(SceneMode.TEXT_ONLY, packMissing.mode)
        val glLost = SceneFallbackController().evaluate(snapshot(gl = false, ink2d = false))
        assertEquals(SceneMode.TEXT_ONLY, glLost.mode)
    }

    @Test
    fun `缺包与GL同时丢失两类原因都登记`() {
        // 红点：两类互斥误并，或重试标志被缺包抑制。
        val decision = SceneFallbackController().evaluate(snapshot(pack = false, gl = false))
        assertTrue(decision.reasons.contains(FallbackReason.PACK_MISSING))
        assertTrue(decision.reasons.contains(FallbackReason.GL_LOST))
        assertEquals(SceneMode.INK_2D, decision.mode)
        assertTrue(decision.shouldRetry3D)
    }

    @Test
    fun `最后触发原因按新进入记录`() {
        // 红点：最后原因停留在旧值，失败被静默吞掉。
        val controller = SceneFallbackController()
        controller.evaluate(snapshot(config = false))
        assertEquals(FallbackReason.CONFIG_MISSING, controller.lastTriggerReason)
        controller.evaluate(snapshot(gl = false))
        assertEquals(FallbackReason.GL_LOST, controller.lastTriggerReason)
    }

    @Test
    fun `计数器分类与总和一致`() {
        val controller = SceneFallbackController()
        controller.evaluate(snapshot(pack = false, gl = false, config = false))
        val counters = controller.currentCounters
        assertEquals(1, counters.packMissing)
        assertEquals(1, counters.glLost)
        assertEquals(1, counters.configMissing)
        assertEquals(3, counters.total)
        assertEquals(1, counters.countOf(FallbackReason.PACK_MISSING))
        assertEquals(3, counters.byReason().size)
    }

    @Test
    fun `重试成功后再次丢GL轮次归零重新进入`() {
        // 红点：恢复后重试轮次未归零，再次丢 GL 从旧轮次继续。
        val controller = SceneFallbackController()
        controller.evaluate(snapshot(gl = false))
        controller.reportProbeResult(restored = true)
        controller.evaluate(snapshot(gl = true))
        controller.evaluate(snapshot(gl = false))
        val decision = controller.evaluate(snapshot(gl = false))
        assertTrue(decision.retryState.retrying)
        assertEquals(0, decision.retryState.attempts)
        assertTrue(decision.shouldRetry3D)
    }
}
