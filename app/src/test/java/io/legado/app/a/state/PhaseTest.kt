package io.legado.app.a.state

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * state 三件（LoadStage / Machine / PhaseStats）纯 JVM 单测。
 *
 * 每条用例标注「正常 / 边界 / 非法」：正常走主迁移路径，边界兜自环与直达，
 * 非法校验驳回路径不抛异常、状态不变。
 */
class PhaseTest {

    /** 正常：Loading → Ready 放行，落到 Ready。 */
    @Test
    fun loadingToReadyAccepted() {
        val r = Machine.transition(LoadStage.Loading, LoadStage.Ready)
        assertTrue(r.accepted)
        assertEquals(LoadStage.Ready, r.state)
        assertFalse(r.rejected)
    }

    /** 正常：Ready → Stale 放行，标记数据陈旧。 */
    @Test
    fun readyToStaleAccepted() {
        val r = Machine.transition(LoadStage.Ready, LoadStage.Stale)
        assertTrue(r.accepted)
        assertEquals(LoadStage.Stale, r.state)
    }

    /** 正常：Empty → Ready 放行，空结果加载出内容。 */
    @Test
    fun emptyToReadyAccepted() {
        val r = Machine.transition(LoadStage.Empty, LoadStage.Ready)
        assertTrue(r.accepted)
        assertEquals(LoadStage.Ready, r.state)
    }

    /** 正常：Stale → Ready 放行，刷新成功回就绪。 */
    @Test
    fun staleToReadyAccepted() {
        val r = Machine.transition(LoadStage.Stale, LoadStage.Ready)
        assertTrue(r.accepted)
        assertEquals(LoadStage.Ready, r.state)
    }

    /** 边界：Loading → Empty 直达合法（首屏即空结果），不放行到 Stale。 */
    @Test
    fun loadingToEmptyDirectIsLegal() {
        val direct = Machine.transition(LoadStage.Loading, LoadStage.Empty)
        assertTrue(direct.accepted)
        assertEquals(LoadStage.Empty, direct.state)
        val skip = Machine.transition(LoadStage.Loading, LoadStage.Stale)
        assertFalse(skip.accepted)
        assertEquals(LoadStage.Loading, skip.state)
    }

    /** 边界：Error → Loading 合法，先重新拉取再谈回就绪。 */
    @Test
    fun errorToLoadingAccepted() {
        val r = Machine.transition(LoadStage.Error, LoadStage.Loading)
        assertTrue(r.accepted)
        assertEquals(LoadStage.Loading, r.state)
    }

    /** 边界：自环不算迁移，驳回且保持原态。 */
    @Test
    fun selfLoopRejectedAndUnchanged() {
        val r = Machine.transition(LoadStage.Ready, LoadStage.Ready)
        assertFalse(r.accepted)
        assertTrue(r.rejected)
        assertEquals(LoadStage.Ready, r.state)
    }

    /** 非法：Error 无显式 retry 直达 Ready 驳回，状态留在 Error。 */
    @Test
    fun errorToReadyWithoutRetryRejected() {
        val r = Machine.transition(LoadStage.Error, LoadStage.Ready)
        assertFalse(r.accepted)
        assertTrue(r.rejected)
        assertEquals(LoadStage.Error, r.state)
    }

    /** 正常：Error 带显式 retry 标记 → Ready 放行。 */
    @Test
    fun errorToReadyWithRetryAccepted() {
        val r = Machine.transition(LoadStage.Error, LoadStage.Ready, retry = true)
        assertTrue(r.accepted)
        assertEquals(LoadStage.Ready, r.state)
    }

    /** 非法：Empty → Stale 不在邻接表，驳回不抛。 */
    @Test
    fun emptyToStaleRejected() {
        val r = Machine.transition(LoadStage.Empty, LoadStage.Stale)
        assertFalse(r.accepted)
        assertEquals(LoadStage.Empty, r.state)
    }

    /** 非法：Ready → Error 虽在表内，但反向 Error → Ready 无 retry 仍被拦。 */
    @Test
    fun readyToErrorAcceptedThenBackBlocked() {
        val forward = Machine.transition(LoadStage.Ready, LoadStage.Error)
        assertTrue(forward.accepted)
        val back = Machine.transition(LoadStage.Error, LoadStage.Ready)
        assertFalse(back.accepted)
        assertEquals(LoadStage.Error, back.state)
    }

    /** 正常：统计累加器对账两次放行、一次驳回，停留计数可拆分。 */
    @Test
    fun statsReconcileAcceptedAndRejected() {
        val rec = PhaseStatsRecorder()
        rec.record(LoadStage.Loading, Machine.transition(LoadStage.Loading, LoadStage.Ready))
        rec.record(LoadStage.Ready, Machine.transition(LoadStage.Ready, LoadStage.Stale))
        rec.record(LoadStage.Error, Machine.transition(LoadStage.Error, LoadStage.Ready))
        val s = rec.snapshot()
        assertEquals(3L, s.migrations)
        assertEquals(1L, s.rejected)
        assertEquals(1L, s.dwell["Error"])
        assertTrue(s.dwell.containsKey("Ready"))
    }

    /** 边界：统计空基线三项归零，停留表为空。 */
    @Test
    fun statsEmptyBaselineZero() {
        val s = PhaseStats.Empty
        assertEquals(0L, s.migrations)
        assertEquals(0L, s.rejected)
        assertEquals(emptyMap<String, Long>(), s.dwell)
    }
}
