package io.legado.app.ui.splash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 启动阶段门控判定器单测（纯 JVM，只用 org.junit + JDK，不引 Android / Compose 类型）。
 *
 * 覆盖口径：配置守卫七序（阈值非正 / 空清单 / 空名 / 重复登记 / 依赖缺失 / 成环 / 拓扑通过）；
 * 上报迁移（完成 / 失败 / 重复上报 / 未登记 / 空名 / 序号越界 / 序号命中）；判定三序
 * （超时兜底 / 必需完成放行 / 阻塞）；可选失败不阻塞；负时基与拒绝态不可用；拓扑序；确定性。
 * 断言全部针对真实结论数值与分支类型，不写恒真断言，不跑编译（禁本地编译，跑留 C 段）。
 */
class SplashGateJudgerTest {

    private fun def(
        id: String,
        role: SplashStageRole = SplashStageRole.REQUIRED,
        vararg deps: String,
    ) = SplashStageDef(id = id, role = role, dependsOn = deps.asList())

    private fun configure(
        vararg defs: SplashStageDef,
        timeout: Long = SplashGateLimits.DEFAULT_TIMEOUT_MILLIS,
    ) = SplashGateJudger.configure(defs.asList(), timeout)

    private fun active(state: SplashGateState) = state as SplashGateState.Active

    private fun rejected(state: SplashGateState) = state as SplashGateState.Rejected

    // —— 配置守卫 ——

    @Test
    fun `configure happy path produces active state with pending reports`() {
        val state = configure(def("r1"), def("o1", SplashStageRole.OPTIONAL))
        val machine = active(state)
        assertEquals(2, machine.registry.size)
        assertEquals(2, machine.order.size)
        assertTrue(machine.reports.values.all { it == SplashStageReport.PENDING })
    }

    @Test
    fun `timeout zero is rejected`() {
        val state = configure(def("r1"), timeout = 0L)
        assertEquals(SplashGateRejectReason.TIMEOUT_NON_POSITIVE, rejected(state).reason)
    }

    @Test
    fun `timeout negative is rejected`() {
        val state = configure(def("r1"), timeout = -5L)
        assertEquals(SplashGateRejectReason.TIMEOUT_NON_POSITIVE, rejected(state).reason)
    }

    @Test
    fun `blank stage name is rejected`() {
        val state = configure(def("   "))
        assertEquals(SplashGateRejectReason.STAGE_NAME_BLANK, rejected(state).reason)
    }

    @Test
    fun `empty stage name is rejected`() {
        val state = configure(def(""))
        assertEquals(SplashGateRejectReason.STAGE_NAME_BLANK, rejected(state).reason)
    }

    @Test
    fun `duplicate stage id registration is rejected`() {
        val state = configure(def("a"), def("a"))
        assertEquals(SplashGateRejectReason.DUPLICATE_REPORT, rejected(state).reason)
    }

    @Test
    fun `unknown dependency is rejected`() {
        val state = configure(def("a", deps = arrayOf("ghost")))
        assertEquals(SplashGateRejectReason.REQUIRED_STAGE_MISSING, rejected(state).reason)
    }

    @Test
    fun `empty registry is rejected`() {
        val state = configure()
        assertEquals(SplashGateRejectReason.REQUIRED_STAGE_MISSING, rejected(state).reason)
    }

    @Test
    fun `two node dependency cycle is rejected`() {
        val state = configure(def("a", deps = arrayOf("b")), def("b", deps = arrayOf("a")))
        assertEquals(SplashGateRejectReason.DEPENDENCY_CYCLE, rejected(state).reason)
    }

    @Test
    fun `self dependency cycle is rejected`() {
        val state = configure(def("a", deps = arrayOf("a")))
        assertEquals(SplashGateRejectReason.DEPENDENCY_CYCLE, rejected(state).reason)
    }

    // —— 上报迁移 ——

    @Test
    fun `report completed updates status to completed`() {
        val machine = active(configure(def("r1")))
        val next = SplashGateJudger.report(machine, "r1", SplashReportOutcome.COMPLETED)
        assertEquals(SplashStageReport.COMPLETED, active(next).reports.getValue("r1"))
    }

    @Test
    fun `report failed records failure status`() {
        val machine = active(configure(def("r1")))
        val next = SplashGateJudger.report(machine, "r1", SplashReportOutcome.FAILED)
        assertEquals(SplashStageReport.FAILED, active(next).reports.getValue("r1"))
    }

    @Test
    fun `duplicate report of same stage is rejected`() {
        val machine = active(configure(def("r1")))
        val first = SplashGateJudger.report(machine, "r1", SplashReportOutcome.COMPLETED)
        val second = SplashGateJudger.report(first, "r1", SplashReportOutcome.COMPLETED)
        assertEquals(SplashGateRejectReason.DUPLICATE_REPORT, rejected(second).reason)
    }

    @Test
    fun `report unknown id is rejected`() {
        val machine = active(configure(def("r1")))
        val next = SplashGateJudger.report(machine, "ghost", SplashReportOutcome.COMPLETED)
        assertEquals(SplashGateRejectReason.REQUIRED_STAGE_MISSING, rejected(next).reason)
    }

    @Test
    fun `report blank id is rejected`() {
        val machine = active(configure(def("r1")))
        val next = SplashGateJudger.report(machine, "  ", SplashReportOutcome.COMPLETED)
        assertEquals(SplashGateRejectReason.STAGE_NAME_BLANK, rejected(next).reason)
    }

    @Test
    fun `report at negative index is rejected`() {
        val machine = active(configure(def("r1")))
        val next = SplashGateJudger.reportAt(machine, -1, SplashReportOutcome.COMPLETED)
        assertEquals(SplashGateRejectReason.STAGE_INDEX_OUT_OF_BOUNDS, rejected(next).reason)
    }

    @Test
    fun `report at size index is rejected`() {
        val machine = active(configure(def("r1")))
        val next = SplashGateJudger.reportAt(machine, 1, SplashReportOutcome.COMPLETED)
        assertEquals(SplashGateRejectReason.STAGE_INDEX_OUT_OF_BOUNDS, rejected(next).reason)
    }

    @Test
    fun `report at hit index delegates to id report`() {
        val machine = active(configure(def("r1")))
        val next = SplashGateJudger.reportAt(machine, 0, SplashReportOutcome.COMPLETED)
        assertEquals(SplashStageReport.COMPLETED, active(next).reports.getValue("r1"))
    }

    // —— 判定：放行 / 阻塞 / 超时兜底 ——

    @Test
    fun `released when all required completed`() {
        val machine = active(configure(def("r1"), def("o1", SplashStageRole.OPTIONAL)))
        val done = SplashGateJudger.report(machine, "r1", SplashReportOutcome.COMPLETED)
        val withOptionalFailure = SplashGateJudger.report(done, "o1", SplashReportOutcome.FAILED)
        val verdict = SplashGateJudger.decide(active(withOptionalFailure), elapsedMillis = 5000L)
        assertTrue(verdict is SplashGateDecision.Released)
        val released = verdict as SplashGateDecision.Released
        assertTrue(released.completedRequired.contains("r1"))
        assertTrue(released.ignoredOptionalFailures.contains("o1"))
    }

    @Test
    fun `optional stage failure does not block release`() {
        val machine = active(configure(def("r1"), def("o1", SplashStageRole.OPTIONAL)))
        val done = SplashGateJudger.report(machine, "r1", SplashReportOutcome.COMPLETED)
        val failedOptional = SplashGateJudger.report(done, "o1", SplashReportOutcome.FAILED)
        val verdict = SplashGateJudger.decide(active(failedOptional), elapsedMillis = 1000L)
        assertFalse(verdict is SplashGateDecision.Blocked)
        assertTrue(verdict is SplashGateDecision.Released)
    }

    @Test
    fun `blocked when required stage still pending`() {
        val machine = active(configure(def("r1"), def("r2")))
        val done = SplashGateJudger.report(machine, "r2", SplashReportOutcome.COMPLETED)
        val verdict = SplashGateJudger.decide(active(done), elapsedMillis = 1000L)
        assertTrue(verdict is SplashGateDecision.Blocked)
        val blocked = verdict as SplashGateDecision.Blocked
        assertTrue(blocked.pendingRequired.contains("r1"))
        assertTrue(blocked.failedRequired.isEmpty())
    }

    @Test
    fun `blocked when required stage failed`() {
        val machine = active(configure(def("r1")))
        val failed = SplashGateJudger.report(machine, "r1", SplashReportOutcome.FAILED)
        val verdict = SplashGateJudger.decide(active(failed), elapsedMillis = 1000L)
        assertTrue(verdict is SplashGateDecision.Blocked)
        val blocked = verdict as SplashGateDecision.Blocked
        assertTrue(blocked.failedRequired.contains("r1"))
        assertTrue(blocked.pendingRequired.isEmpty())
    }

    @Test
    fun `timeout fallback releases even with pending required`() {
        val machine = active(configure(def("r1"), timeout = 100L))
        val verdict = SplashGateJudger.decide(machine, elapsedMillis = 100L)
        assertTrue(verdict is SplashGateDecision.ReleasedByTimeout)
        val fallback = verdict as SplashGateDecision.ReleasedByTimeout
        assertTrue(fallback.pending.contains("r1"))
        assertEquals(100L, fallback.timeoutMillis)
    }

    @Test
    fun `elapsed equal to threshold triggers timeout fallback`() {
        val machine = active(configure(def("r1"), def("r2"), timeout = 100L))
        val verdict = SplashGateJudger.decide(machine, elapsedMillis = 100L)
        assertTrue(verdict is SplashGateDecision.ReleasedByTimeout)
    }

    @Test
    fun `below timeout with pending required stays blocked`() {
        val machine = active(configure(def("r1"), timeout = 100L))
        val verdict = SplashGateJudger.decide(machine, elapsedMillis = 99L)
        assertTrue(verdict is SplashGateDecision.Blocked)
    }

    // —— 不可用分支与确定性 ——

    @Test
    fun `decide on rejected state is unavailable`() {
        val rejectedState = configure()
        val verdict = SplashGateJudger.decide(rejectedState, elapsedMillis = 100L)
        assertTrue(verdict is SplashGateDecision.Unavailable)
        assertEquals(
            SplashGateRejectReason.REQUIRED_STAGE_MISSING,
            (verdict as SplashGateDecision.Unavailable).reason,
        )
    }

    @Test
    fun `negative elapsed is unavailable`() {
        val machine = active(configure(def("r1")))
        val verdict = SplashGateJudger.decide(machine, elapsedMillis = -1L)
        assertTrue(verdict is SplashGateDecision.Unavailable)
        assertEquals(
            SplashGateRejectReason.ELAPSED_NEGATIVE,
            (verdict as SplashGateDecision.Unavailable).reason,
        )
    }

    @Test
    fun `topological order places dependency before dependent`() {
        val state = configure(def("b", deps = arrayOf("a")), def("a"))
        val machine = active(state)
        assertEquals("a", machine.order.first())
        assertEquals("b", machine.order.last())
    }

    @Test
    fun `same input decision is deterministic`() {
        val machine = active(configure(def("r1")))
        val done = SplashGateJudger.report(machine, "r1", SplashReportOutcome.COMPLETED)
        val first = SplashGateJudger.decide(active(done), elapsedMillis = 500L)
        val second = SplashGateJudger.decide(active(done), elapsedMillis = 500L)
        assertEquals(first, second)
    }
}
