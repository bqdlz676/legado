package io.legado.app.core.lock

import io.legado.app.core.lock.LockTimeoutArbiterContract.ArbiterInput
import io.legado.app.core.lock.LockTimeoutArbiterContract.ArbiterResult
import io.legado.app.core.lock.LockTimeoutArbiterContract.FailureTier
import io.legado.app.core.lock.LockTimeoutArbiterContract.ForceTrigger
import io.legado.app.core.lock.LockTimeoutArbiterContract.HeavyLoad
import io.legado.app.core.lock.LockTimeoutArbiterContract.LockAction
import io.legado.app.core.lock.LockTimeoutArbiterContract.LockState
import io.legado.app.core.lock.LockTimeoutArbiterContract.LockVerdict
import io.legado.app.core.lock.LockTimeoutArbiterContract.UnlockMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LockTimeoutArbiter] 隐私锁超时裁决单测（纯 JVM，时刻与时长固定注入，不读系统时钟）。
 *
 * 断言回源生产件 KDoc：宽限边界（等号归宽限内 / 超 1ms 重锁）、朗读一次豁免与 2 倍、
 * 3 倍强制重锁、失败四档与重置强制锁、锁定负载清单（3D/粒子/动效必停、音频随朗读
 * 标志）、豁免动作白名单、四类闸门（负次数 / 负时长 / 负宽限 / 生物不可用）、数据不足
 * 三态（未知 / 首启双零 / 时间戳回退）、宽限 0 与极大 86400、确定性。每条标注改坏推演，
 * 集合断言逐项比对，非法态断言理由非空白。
 */
class LockTimeoutArbiterTest {

    /** 缺省夹具：宽限 30s（30_000ms），朗读豁免窗口 60_000ms，强制线 90_000ms。 */
    private val graceMillis = 30_000L

    /** 门面裁决便捷夹具；elapsed 取 background，时刻戳仅用于回退闸门。 */
    private fun arbiter(
        state: LockState = LockState.UNLOCKED,
        background: Long = 5_000L,
        graceSeconds: Int = 30,
        failures: Int = 0,
        method: UnlockMethod = UnlockMethod.PASSWORD,
        reading: Boolean = false,
        biometricAvailable: Boolean = true,
        lastUnlock: Long = 1_000L,
        foreground: Long = 6_000L,
    ): ArbiterResult = LockTimeoutArbiter.evaluate(
        ArbiterInput(
            lockState = state,
            lastUnlockAtMillis = lastUnlock,
            foregroundAtMillis = foreground,
            backgroundMillis = background,
            gracePeriodSeconds = graceSeconds,
            failureCount = failures,
            unlockMethod = method,
            importantForegroundTask = reading,
            biometricAvailable = biometricAvailable,
        ),
    )

    @Test
    fun `未设锁：任何输入都不触发锁逻辑，放行且负载动作全空`() {
        // 红点：未设锁仍被超时或高失败次数拽进锁定分支，类型断言与空集断言先红。
        val result = arbiter(state = LockState.NO_LOCK_SET, background = 120_000L, failures = 10)
        assertTrue(result.verdict is LockVerdict.Allow)
        assertFalse(result.reverifyRequired)
        assertFalse(result.lockImmediately)
        assertEquals(emptySet<HeavyLoad>(), result.heavyLoadsToStop)
        assertEquals(emptySet<LockAction>(), result.allowedActions)
        assertEquals(FailureTier.NORMAL, result.failureTier)
    }

    @Test
    fun `宽限内回前台：放行并回显精确剩余宽限毫秒`() {
        // 红点：剩余宽限算成负或错位，assertEquals 差值先红。
        val result = arbiter(background = 5_000L)
        assertTrue(result.verdict is LockVerdict.Allow)
        assertFalse(result.reverifyRequired)
        assertEquals(graceMillis - 5_000L, result.remainingGraceMillis)
    }

    @Test
    fun `超出宽限 1ms：判重锁，不允许浮点余量放行`() {
        // 红点：超 1ms 仍落放行，Allow 分支命中即红；剩余宽限必须归 0。
        val result = arbiter(background = graceMillis + 1L)
        assertTrue(result.verdict is LockVerdict.Relock)
        assertTrue(result.reverifyRequired)
        assertTrue(result.lockImmediately)
        assertEquals(0L, result.remainingGraceMillis)
    }

    @Test
    fun `宽限边界相等：停留恰等于宽限归宽限期内，剩余为 0`() {
        // 红点：等号方向写反，30_000ms 会被判重锁，Relock 命中即红。
        val result = arbiter(background = graceMillis)
        assertTrue(result.verdict is LockVerdict.Allow)
        assertEquals(0L, result.remainingGraceMillis)
    }

    @Test
    fun `朗读任务豁免一次：1 倍与 2 倍之间放行，白名单保留暂停朗读`() {
        // 红点：豁免被漏判，45_000ms 会落重锁；豁免期负载必须仍为空（仍是前台态）。
        val result = arbiter(reading = true, background = 45_000L)
        val allow = result.verdict as LockVerdict.Allow
        assertTrue(allow.exemptedOnce)
        assertEquals(setOf(LockAction.PAUSE_READING), result.allowedActions)
        assertEquals(emptySet<HeavyLoad>(), result.heavyLoadsToStop)
        assertEquals(60_000L - 45_000L, result.remainingGraceMillis)
    }

    @Test
    fun `朗读豁免超限：超过 2 倍宽限仍判重锁`() {
        // 红点：豁免窗口被写成常驻放大，60_001ms 仍放行即红。
        val result = arbiter(reading = true, background = 60_001L)
        assertTrue(result.verdict is LockVerdict.Relock)
        assertTrue(result.reverifyRequired)
    }

    @Test
    fun `朗读超时 3 倍：强制重锁，触发原因为超时`() {
        // 红点：3 倍线未拦截，90_001ms 落普通重锁即红。
        val result = arbiter(reading = true, background = 90_001L)
        val forced = result.verdict as LockVerdict.ForceRelock
        assertEquals(ForceTrigger.TIMEOUT_TRIPLE, forced.trigger)
        assertTrue(result.reverifyRequired)
        assertTrue(result.promptNeeded)
    }

    @Test
    fun `已锁回前台：立即上锁并要求重新验证`() {
        // 红点：已锁态被当宽限裁决，可能落放行，类型断言先红。
        val result = arbiter(state = LockState.LOCKED, background = 0L)
        assertTrue(result.verdict is LockVerdict.Relock)
        assertTrue(result.reverifyRequired)
        assertTrue(result.lockImmediately)
    }

    @Test
    fun `锁定非朗读任务：3D 星图粒子动效音频四类重负载全停`() {
        // 红点：负载清单漏项，集合断言逐项比对先红；粒子不许在锁面背后续跑。
        val result = arbiter(state = LockState.LOCKED, reading = false)
        assertEquals(
            setOf(HeavyLoad.STAR_MAP_3D, HeavyLoad.PARTICLES, HeavyLoad.ANIMATION, HeavyLoad.AUDIO),
            result.heavyLoadsToStop,
        )
    }

    @Test
    fun `锁定朗读任务：音频不停，白名单允许暂停朗读`() {
        // 红点：朗读任务音频被误停，AUDIO 出现在清单即红。
        val result = arbiter(state = LockState.LOCKED, reading = true)
        assertFalse(HeavyLoad.AUDIO in result.heavyLoadsToStop)
        assertEquals(setOf(LockAction.PAUSE_READING), result.allowedActions)
    }

    @Test
    fun `失败 2 次：档位正常`() {
        val result = arbiter(failures = 2)
        assertEquals(FailureTier.NORMAL, result.failureTier)
    }

    @Test
    fun `失败 3 次：进冷却档`() {
        val result = arbiter(failures = 3)
        assertEquals(FailureTier.COOLDOWN, result.failureTier)
    }

    @Test
    fun `失败 6 次：进需等待档`() {
        val result = arbiter(failures = 6)
        assertEquals(FailureTier.WAITING, result.failureTier)
    }

    @Test
    fun `失败 10 次：需重置档并强制重锁，即使宽限内也拦截`() {
        // 红点：重置档未压过宽限放行，宽限内 5_000ms 会落 Allow，类型断言先红。
        val result = arbiter(failures = 10, background = 5_000L)
        val forced = result.verdict as LockVerdict.ForceRelock
        assertEquals(ForceTrigger.FAIL_RESET, forced.trigger)
        assertEquals(FailureTier.RESET_REQUIRED, result.failureTier)
        assertTrue(result.promptNeeded)
    }

    @Test
    fun `失败次数为负：不可受理`() {
        val result = arbiter(failures = -1)
        assertTrue(result.verdict is LockVerdict.Unacceptable)
        assertTrue(result.promptNeeded)
        assertFalse(result.reverifyRequired)
    }

    @Test
    fun `后台停留为负：不可受理`() {
        val result = arbiter(background = -1L)
        assertTrue(result.verdict is LockVerdict.Unacceptable)
    }

    @Test
    fun `宽限期为负：不可受理`() {
        val result = arbiter(graceSeconds = -1)
        assertTrue(result.verdict is LockVerdict.Unacceptable)
    }

    @Test
    fun `生物识别不可用：该手势不可受理并提示换方式`() {
        val result = arbiter(method = UnlockMethod.BIOMETRIC, biometricAvailable = false)
        assertTrue(result.verdict is LockVerdict.Unacceptable)
        assertTrue(result.promptNeeded)
    }

    @Test
    fun `生物识别可用：不拦截在受理闸门，宽限内放行`() {
        val result = arbiter(method = UnlockMethod.BIOMETRIC, biometricAvailable = true)
        assertTrue(result.verdict is LockVerdict.Allow)
    }

    @Test
    fun `锁状态未知：数据不足，不放行也不拦截`() {
        val result = arbiter(state = LockState.UNKNOWN)
        assertTrue(result.verdict is LockVerdict.InsufficientData)
        assertFalse(result.reverifyRequired)
        assertFalse(result.lockImmediately)
    }

    @Test
    fun `首启双零时刻：数据不足`() {
        val result = arbiter(lastUnlock = 0L, foreground = 0L)
        assertTrue(result.verdict is LockVerdict.InsufficientData)
    }

    @Test
    fun `时间戳回退：进入前台早于上次解锁，数据不足`() {
        val result = arbiter(lastUnlock = 9_000L, foreground = 2_000L)
        assertTrue(result.verdict is LockVerdict.InsufficientData)
    }

    @Test
    fun `宽限为 0 且刚回前台：放行，剩余为 0`() {
        val result = arbiter(graceSeconds = 0, background = 0L)
        assertTrue(result.verdict is LockVerdict.Allow)
        assertEquals(0L, result.remainingGraceMillis)
    }

    @Test
    fun `宽限为 0 且有停留：判重锁，零宽限无豁免窗口`() {
        val result = arbiter(graceSeconds = 0, background = 1_000L, reading = true)
        assertTrue(result.verdict is LockVerdict.Relock)
    }

    @Test
    fun `宽限极大 86400 秒：短停留放行且剩余毫秒精确`() {
        val result = arbiter(graceSeconds = 86_400, background = 1_000L)
        assertTrue(result.verdict is LockVerdict.Allow)
        assertEquals(86_400_000L - 1_000L, result.remainingGraceMillis)
    }

    @Test
    fun `朗读中且超时 3 倍：强制重锁并重验`() {
        val result = arbiter(reading = true, background = 120_000L)
        val forced = result.verdict as LockVerdict.ForceRelock
        assertEquals(ForceTrigger.TIMEOUT_TRIPLE, forced.trigger)
        assertTrue(result.reverifyRequired)
    }

    @Test
    fun `确定性：同一输入两次裁决结论与字段逐项相等`() {
        val first = arbiter(reading = true, background = 45_000L, failures = 3)
        val second = arbiter(reading = true, background = 45_000L, failures = 3)
        assertEquals(first.verdict::class, second.verdict::class)
        assertEquals(first.remainingGraceMillis, second.remainingGraceMillis)
        assertEquals(first.heavyLoadsToStop, second.heavyLoadsToStop)
        assertEquals(first.failureTier, second.failureTier)
    }

    @Test
    fun `普通重锁非冷却档不提示，冷却档重锁需提示`() {
        val calm = arbiter(background = graceMillis + 1L, failures = 0)
        assertFalse(calm.promptNeeded)
        val cooling = arbiter(background = graceMillis + 1L, failures = 3)
        assertTrue(cooling.promptNeeded)
        assertEquals(FailureTier.COOLDOWN, cooling.failureTier)
    }

    @Test
    fun `豁免期内重负载清单为空：豁免仍是前台态不停渲染`() {
        val result = arbiter(reading = true, background = 45_000L)
        assertEquals(emptySet<HeavyLoad>(), result.heavyLoadsToStop)
    }

    @Test
    fun `受理闸门先于未设锁放行：负失败次数即使未设锁也落不可受理`() {
        // 红点：闸门顺序写反，未设锁分支先吃掉非法输入，负次数被静默放行即红。
        val result = arbiter(state = LockState.NO_LOCK_SET, failures = -1)
        assertTrue(result.verdict is LockVerdict.Unacceptable)
    }
}
