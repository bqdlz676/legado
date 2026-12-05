package io.legado.app.core.lock

import io.legado.app.core.lock.ScreenTimeoutPolicyContract.ScreenTimeoutOutcome
import io.legado.app.core.lock.ScreenTimeoutPolicyContract.Contract.TimeoutConfig
import io.legado.app.core.lock.ScreenTimeoutPolicyContract.TimeoutInput
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ScreenTimeoutPolicy] 阅读锁屏超时调度单测（纯 JVM，静置时长固定注入，不读系统时钟）。
 *
 * 断言回源生产件 KDoc：三态边界（剩余 > 预告窗 / 0 < 剩余 ≤ 预告窗 / 剩余 ≤ 0）、
 * 朗读阈值择档、朗读不锁屏例外、动画宽限一次性叠加、四类数据闸门（阈值 ≤ 0、时长为负、
 * NaN、Inf）、边界等于阈值、剩余毫秒精确、确定性。每条标注改坏推演，固定毫秒夹具下
 * 断言精确剩余毫秒，非法态断言理由非空白。
 */
class ScreenTimeoutPolicyTest {

    /** 缺省夹具：基础 15s、朗读 30s、动画宽限 3s、预告窗 5s；与 [TimeoutConfig] 缺省逐项对齐。 */
    private val base = 15_000.0
    private val reading = 30_000.0
    private val grace = 3_000.0
    private val preview = 5_000.0

    /** 门面判定转发；缺省配置下的便捷夹具。 */
    private fun evaluate(
        idle: Long,
        readingAloud: Boolean = false,
        animationRunning: Boolean = false,
        keepAwakeWhileReading: Boolean = false,
        config: TimeoutConfig = TimeoutConfig(),
    ): ScreenTimeoutOutcome =
        ScreenTimeoutPolicy.evaluate(idle, readingAloud, animationRunning, keepAwakeWhileReading, config)

    @Test
    fun `保持亮屏：剩余超出预告窗并回显精确剩余`() {
        // 红点：把充足剩余误判进预告窗，AboutToDim 分支会命中，下面类型断言先红；剩余差值再核一遍。
        val outcome = evaluate(idle = 2_000L)
        assertTrue(outcome is ScreenTimeoutOutcome.KeepAwake)
        val kept = outcome as ScreenTimeoutOutcome.KeepAwake
        assertEquals(base - 2_000.0, kept.remainingMillis, 0.001)
    }

    @Test
    fun `进入预告窗：剩余在窗内并回显精确剩余`() {
        // 红点：窗内剩余误判为保持亮屏，KeepAwake 分支命中即红。
        val outcome = evaluate(idle = 12_000L)
        assertTrue(outcome is ScreenTimeoutOutcome.AboutToDim)
        val about = outcome as ScreenTimeoutOutcome.AboutToDim
        assertEquals(base - 12_000.0, about.remainingMillis, 0.001)
    }

    @Test
    fun `应变暗：静置超出阈值，剩余为负`() {
        // 红点：超时未判变暗而落到预告窗，类型断言先红；负剩余必须如实回显，不许截成 0。
        val outcome = evaluate(idle = 16_000L)
        assertTrue(outcome is ScreenTimeoutOutcome.ShouldDim)
        val dim = outcome as ScreenTimeoutOutcome.ShouldDim
        assertEquals(base - 16_000.0, dim.remainingMillis, 0.001)
        assertTrue(dim.remainingMillis < 0.0)
    }

    @Test
    fun `朗读阈值生效：超过基础阈值仍按朗读阈值保持亮屏`() {
        // 红点：朗读中错回基础阈值，20s 静置会直接判变暗，ShouldDim 命中即红。
        val outcome = evaluate(idle = 20_000L, readingAloud = true)
        assertTrue(outcome is ScreenTimeoutOutcome.KeepAwake)
        val kept = outcome as ScreenTimeoutOutcome.KeepAwake
        assertEquals(reading - 20_000.0, kept.remainingMillis, 0.001)
    }

    @Test
    fun `朗读不锁屏例外：远超阈值仍归朗读保持`() {
        // 红点：例外被漏判，60s 静置会落 ShouldDim；类型断言与「非变暗」双向核。
        val outcome = evaluate(idle = 60_000L, readingAloud = true, keepAwakeWhileReading = true)
        assertTrue(outcome is ScreenTimeoutOutcome.ReadingHeld)
        val held = outcome as ScreenTimeoutOutcome.ReadingHeld
        assertEquals(reading - 60_000.0, held.remainingMillis, 0.001)
        assertFalse(outcome is ScreenTimeoutOutcome.ShouldDim)
        assertTrue(held.reason.isNotBlank())
    }

    @Test
    fun `动画宽限一次性叠加：动画中宽限生效，动画结束后不再续期`() {
        // 红点：宽限被写成常驻延长，动画结束后仍多 3s，第二条 ShouldDim 会变 AboutToDim 即红。
        val animated = evaluate(idle = 16_000L, animationRunning = true)
        assertTrue(animated is ScreenTimeoutOutcome.AboutToDim)
        val about = animated as ScreenTimeoutOutcome.AboutToDim
        assertEquals(base + grace - 16_000.0, about.remainingMillis, 0.001)

        val static = evaluate(idle = 16_000L, animationRunning = false)
        assertTrue(static is ScreenTimeoutOutcome.ShouldDim)
        val dim = static as ScreenTimeoutOutcome.ShouldDim
        assertEquals(base - 16_000.0, dim.remainingMillis, 0.001)
    }

    @Test
    fun `阈值非法：基础阈值为 0 落 InvalidThreshold`() {
        // 红点：≤0 阈值被默认值兜底，会落三态之一而非非法态，类型断言先红。
        val config = TimeoutConfig(baseTimeoutMillis = 0.0)
        val outcome = evaluate(idle = 1_000L, config = config)
        assertTrue(outcome is ScreenTimeoutOutcome.InvalidThreshold)
        assertTrue((outcome as ScreenTimeoutOutcome.InvalidThreshold).reason.isNotBlank())
    }

    @Test
    fun `时长非法：无触摸时长为负落 InvalidIdle`() {
        // 红点：负时长被当成 0 或绝对值，会进三态判定，类型断言先红。
        val outcome = evaluate(idle = -1L)
        assertTrue(outcome is ScreenTimeoutOutcome.InvalidIdle)
        assertTrue((outcome as ScreenTimeoutOutcome.InvalidIdle).reason.isNotBlank())
    }

    @Test
    fun `阈值非法：NaN 基础阈值落 InvalidThreshold`() {
        // 红点：NaN 漏过有限值闸门，相减后剩余仍为 NaN，三态比较全部落空或误判，类型断言先红。
        val config = TimeoutConfig(baseTimeoutMillis = Double.NaN)
        val outcome = evaluate(idle = 1_000L, config = config)
        assertTrue(outcome is ScreenTimeoutOutcome.InvalidThreshold)
        assertTrue((outcome as ScreenTimeoutOutcome.InvalidThreshold).reason.isNotBlank())
    }

    @Test
    fun `阈值非法：正无穷朗读阈值落 InvalidThreshold`() {
        // 红点：Inf 被当成「永不超时」保持亮屏，KeepAwake 命中即红；非法值必须显式落闸门态。
        val config = TimeoutConfig(readingTimeoutMillis = Double.POSITIVE_INFINITY)
        val outcome = evaluate(idle = 1_000L, readingAloud = true, config = config)
        assertTrue(outcome is ScreenTimeoutOutcome.InvalidThreshold)
        assertTrue((outcome as ScreenTimeoutOutcome.InvalidThreshold).reason.isNotBlank())
    }

    @Test
    fun `边界恰等于阈值：剩余为 0 归应变暗而非预告窗`() {
        // 红点：等号边界错划进 AboutToDim，类型断言先红；剩余必须精确等于 0。
        val outcome = evaluate(idle = 15_000L)
        assertTrue(outcome is ScreenTimeoutOutcome.ShouldDim)
        val dim = outcome as ScreenTimeoutOutcome.ShouldDim
        assertEquals(0.0, dim.remainingMillis, 0.001)
    }

    @Test
    fun `剩余毫秒精确：预告窗内按阈值减静置回显差值`() {
        // 红点：剩余被截成整秒或按阈值毛估，差值断言 delta 外即红。
        val outcome = evaluate(idle = 11_000L)
        assertTrue(outcome is ScreenTimeoutOutcome.AboutToDim)
        val about = outcome as ScreenTimeoutOutcome.AboutToDim
        assertEquals(base - 11_000.0, about.remainingMillis, 0.001)
        assertEquals(4_000.0, about.remainingMillis, 0.001)
    }

    @Test
    fun `确定性：同一输入两次调用结论与剩余毫秒完全一致`() {
        // 红点：判定混入时钟或随机量，两次调用不等；data class 相等性连同剩余毫秒一起核。
        val first = evaluate(idle = 9_000L, readingAloud = true, animationRunning = true)
        val second = evaluate(idle = 9_000L, readingAloud = true, animationRunning = true)
        assertEquals(first, second)
        when (first) {
            is ScreenTimeoutOutcome.KeepAwake -> assertEquals(first.remainingMillis, (second as ScreenTimeoutOutcome.KeepAwake).remainingMillis, 0.001)
            is ScreenTimeoutOutcome.AboutToDim -> assertEquals(first.remainingMillis, (second as ScreenTimeoutOutcome.AboutToDim).remainingMillis, 0.001)
            is ScreenTimeoutOutcome.ShouldDim -> assertEquals(first.remainingMillis, (second as ScreenTimeoutOutcome.ShouldDim).remainingMillis, 0.001)
            is ScreenTimeoutOutcome.ReadingHeld -> assertEquals(first.remainingMillis, (second as ScreenTimeoutOutcome.ReadingHeld).remainingMillis, 0.001)
            else -> assertTrue("非法态不应出现在确定性夹具中", false)
        }
    }

    @Test
    fun `边界恰等于预告窗：剩余等于预告窗归将要变暗`() {
        // 红点：预告窗等号边界错划进 KeepAwake，类型断言先红。
        val outcome = evaluate(idle = 10_000L)
        assertTrue(outcome is ScreenTimeoutOutcome.AboutToDim)
        val about = outcome as ScreenTimeoutOutcome.AboutToDim
        assertEquals(preview, about.remainingMillis, 0.001)
    }

    @Test
    fun `超时但朗读保持不归变暗：已超朗读阈值仍 ReadingHeld`() {
        // 红点：保持例外未压过变暗判定，40s 静置会落 ShouldDim；本夹具超出朗读阈值 10s。
        val outcome = evaluate(idle = 40_000L, readingAloud = true, keepAwakeWhileReading = true)
        assertTrue(outcome is ScreenTimeoutOutcome.ReadingHeld)
        assertFalse(outcome is ScreenTimeoutOutcome.ShouldDim)
        val held = outcome as ScreenTimeoutOutcome.ReadingHeld
        assertEquals(reading - 40_000.0, held.remainingMillis, 0.001)
        assertTrue(held.reason.contains("朗读不锁屏"))
    }

    @Test
    fun `动画宽限用尽后变暗：动画中且静置超出宽限有效阈值`() {
        // 红点：宽限被重复叠加或漏算，19s 静置的剩余符号会反，类型断言先红。
        val outcome = evaluate(idle = 19_000L, animationRunning = true)
        assertTrue(outcome is ScreenTimeoutOutcome.ShouldDim)
        val dim = outcome as ScreenTimeoutOutcome.ShouldDim
        assertEquals(base + grace - 19_000.0, dim.remainingMillis, 0.001)
        assertTrue(dim.remainingMillis < 0.0)
    }

    @Test
    fun `朗读中未开启不锁屏：超过朗读阈值仍应变暗`() {
        // 红点：朗读状态被默认当成保持亮屏，31s 静置误落 KeepAwake 即红；未开例外必须走变暗。
        val outcome = evaluate(idle = 31_000L, readingAloud = true, keepAwakeWhileReading = false)
        assertTrue(outcome is ScreenTimeoutOutcome.ShouldDim)
        val dim = outcome as ScreenTimeoutOutcome.ShouldDim
        assertEquals(reading - 31_000.0, dim.remainingMillis, 0.001)
    }

    @Test
    fun `非法阈值闸门先于朗读保持例外：例外不掩盖非法配置`() {
        // 红点：例外分支排在闸门之前，非法 NaN 阈值会被朗读保持吞掉，InvalidThreshold 不命中即红。
        val config = TimeoutConfig(baseTimeoutMillis = Double.NaN)
        val outcome = evaluate(
            idle = 1_000L,
            readingAloud = true,
            keepAwakeWhileReading = true,
            config = config,
        )
        assertTrue(outcome is ScreenTimeoutOutcome.InvalidThreshold)
        assertFalse(outcome is ScreenTimeoutOutcome.ReadingHeld)
        assertTrue((outcome as ScreenTimeoutOutcome.InvalidThreshold).reason.isNotBlank())
    }

    @Test
    fun `快照重载：TimeoutInput 入口与离散参数入口结论及剩余毫秒一致`() {
        // 红点：快照转发漏字段或改走另一套规则，两侧结论不等，assertEquals 先红。
        val input = TimeoutInput(
            idleSinceTouchMillis = 12_000L,
            readingAloud = false,
            pageAnimationRunning = false,
            keepAwakeWhileReading = false,
        )
        val fromSnapshot = ScreenTimeoutPolicy.evaluate(input)
        val fromArgs = evaluate(idle = 12_000L)
        assertEquals(fromSnapshot, fromArgs)
        val about = fromSnapshot as ScreenTimeoutOutcome.AboutToDim
        assertEquals(base - 12_000.0, about.remainingMillis, 0.001)
    }
}
