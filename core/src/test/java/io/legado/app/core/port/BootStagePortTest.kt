package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [BootStagePort] 契约单测（FU-207，纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住启动阶段四态穷尽、失败必进 DEGRADED 且壳仍可用的
 * 契约；不锁生产实现。断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class BootStagePortTest {

    /** 内存桩：阶段可读写，登记每次推进的步骤与成败；成功递进口径与契约对齐。 */
    private class FakeBootStagePort : BootStagePort {
        var stage: BootStage = BootStage.SPLASH
        var calls = 0
        val advanced = mutableListOf<Pair<BootStep, Boolean>>()

        override fun currentStage(): BootStage = stage

        override fun advance(step: BootStep, succeeded: Boolean): BootStage {
            calls += 1
            advanced += step to succeeded
            stage = when {
                !succeeded -> BootStage.DEGRADED
                stage == BootStage.DEGRADED -> BootStage.DEGRADED
                else -> successNext(step)
            }
            return stage
        }

        private fun successNext(step: BootStep): BootStage = when (step) {
            BootStep.SPLASH_ANIM -> BootStage.LOAD_SHELF
            BootStep.FONT_PRELOAD, BootStep.SELF_CHECK -> stage
            BootStep.SHELF_LOAD -> BootStage.READY
        }
    }

    // ---- 正常口径 ----

    @Test
    fun `splash anim success advances to load shelf`() {
        val port = FakeBootStagePort()
        assertEquals(BootStage.LOAD_SHELF, port.advance(BootStep.SPLASH_ANIM, true))
    }

    @Test
    fun `shelf load success advances to ready`() {
        val port = FakeBootStagePort()
        port.advance(BootStep.SPLASH_ANIM, true)
        assertEquals(BootStage.READY, port.advance(BootStep.SHELF_LOAD, true))
    }

    @Test
    fun `current stage replays registered stage verbatim`() {
        val port = FakeBootStagePort()
        port.advance(BootStep.SPLASH_ANIM, true)
        assertEquals(BootStage.LOAD_SHELF, port.currentStage())
    }

    @Test
    fun `advance records step identity and success flag`() {
        val port = FakeBootStagePort()
        port.advance(BootStep.FONT_PRELOAD, true)
        assertEquals(BootStep.FONT_PRELOAD, port.advanced.first().first)
        assertTrue(port.advanced.first().second)
    }

    @Test
    fun `repeated successful progression is deterministic`() {
        val first = FakeBootStagePort()
        val second = FakeBootStagePort()
        listOf(BootStep.SPLASH_ANIM, BootStep.SHELF_LOAD).forEach { first.advance(it, true) }
        listOf(BootStep.SPLASH_ANIM, BootStep.SHELF_LOAD).forEach { second.advance(it, true) }
        assertEquals(first.currentStage(), second.currentStage())
    }

    // ---- 边界口径 ----

    @Test
    fun `any failed step converges to degraded`() {
        BootStep.entries.forEach { step ->
            val port = FakeBootStagePort()
            assertEquals(BootStage.DEGRADED, port.advance(step, false))
        }
    }

    @Test
    fun `degraded stage still readable and later advance accepted`() {
        val port = FakeBootStagePort()
        port.advance(BootStep.SPLASH_ANIM, false)
        assertEquals(BootStage.DEGRADED, port.currentStage())
        // 失败后壳不被卡死：后续步骤仍可登记，端口不抛异常。
        assertEquals(BootStage.DEGRADED, port.advance(BootStep.SHELF_LOAD, true))
    }

    @Test
    fun `four boot stages are exhaustive and frozen in order`() {
        assertEquals(4, BootStage.entries.size)
        assertEquals(
            listOf(BootStage.SPLASH, BootStage.LOAD_SHELF, BootStage.READY, BootStage.DEGRADED),
            BootStage.entries,
        )
    }

    @Test
    fun `degraded latch keeps later success from returning to ready`() {
        val port = FakeBootStagePort()
        port.advance(BootStep.SPLASH_ANIM, false)
        port.advance(BootStep.SHELF_LOAD, true)
        assertEquals(BootStage.DEGRADED, port.currentStage())
    }

    @Test
    fun `failure is recorded as explicit failure not default success`() {
        val port = FakeBootStagePort()
        port.advance(BootStep.SELF_CHECK, false)
        assertFalse(port.advanced.first().second)
        assertEquals(1, port.calls)
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `advance takes step then succeeded boolean`() {
        val port = FakeBootStagePort()
        port.advance(BootStep.SHELF_LOAD, true)
        // 契约：两形参 (BootStep, Boolean)，不存在平台句柄 / 动画时长等形参。
        assertEquals(1, port.calls)
    }

    @Test
    fun `boot stage declaration order splash load shelf ready degraded`() {
        assertEquals(BootStage.SPLASH, BootStage.entries[0])
        assertEquals(BootStage.LOAD_SHELF, BootStage.entries[1])
        assertEquals(BootStage.READY, BootStage.entries[2])
        assertEquals(BootStage.DEGRADED, BootStage.entries[3])
    }

    @Test
    fun `boot step enumerates four fixed steps`() {
        assertEquals(
            listOf(
                BootStep.SPLASH_ANIM,
                BootStep.FONT_PRELOAD,
                BootStep.SHELF_LOAD,
                BootStep.SELF_CHECK,
            ),
            BootStep.entries,
        )
    }

    @Test
    fun `report constructor field order step succeeded stageAfter note`() {
        val report = BootStepReport(
            step = BootStep.SHELF_LOAD,
            succeeded = false,
            stageAfter = BootStage.DEGRADED,
            note = "书架装载失败",
        )
        assertEquals(BootStep.SHELF_LOAD, report.step)
        assertFalse(report.succeeded)
        assertEquals(BootStage.DEGRADED, report.stageAfter)
        assertEquals("书架装载失败", report.note)
    }

    @Test
    fun `stage rides on current stage not a list index`() {
        val port = FakeBootStagePort()
        port.advance(BootStep.SPLASH_ANIM, true)
        port.advance(BootStep.SHELF_LOAD, true)
        assertEquals(BootStage.READY, port.currentStage())
        assertTrue(port.advanced.size == 2)
    }
}
