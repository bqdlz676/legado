package io.legado.app.core.host.restoreprogress

import io.legado.app.core.host.restoreprogress.RestoreProgressEvent
import io.legado.app.core.host.restoreprogress.RestoreProgressHost
import io.legado.app.core.host.restoreprogress.RestoreProgressMark
import io.legado.app.core.host.restoreprogress.RestoreProgressStats
import io.legado.app.core.host.restoreprogress.RestoreStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 恢复进度状态机单测：逐条对照派单判据；浮点断言一律带容差 1e-4，不用 == 比 Float。
 */
class RestoreProgressHostTest {

    private val eps = 1e-4f

    private fun startedHost(): RestoreProgressHost {
        val h = RestoreProgressHost()
        h.dispatch(RestoreProgressEvent.Begin)
        return h
    }

    @Test
    fun `begin starts at scan with zero percent`() {
        val h = startedHost()
        assertEquals(RestoreStep.SCAN, h.state.step)
        assertEquals(0f, h.state.percent, eps)
        assertNull(h.state.failure)
        assertEquals(0, h.state.retries)
    }

    @Test
    fun `step done advances to next step`() {
        val h = startedHost()
        h.dispatch(RestoreProgressEvent.StepDone)
        assertEquals(RestoreStep.VALIDATE, h.state.step)
    }

    @Test
    fun `step done walks strict order through verify`() {
        val h = startedHost()
        h.dispatch(RestoreProgressEvent.StepDone)
        h.dispatch(RestoreProgressEvent.StepDone)
        h.dispatch(RestoreProgressEvent.StepDone)
        h.dispatch(RestoreProgressEvent.StepDone)
        assertEquals(RestoreStep.VERIFY, h.state.step)
    }

    @Test
    fun `verify step done finishes with percent one`() {
        val h = startedHost()
        repeat(4) { h.dispatch(RestoreProgressEvent.StepDone) }
        h.dispatch(RestoreProgressEvent.StepDone)
        assertEquals(RestoreStep.VERIFY, h.state.step)
        assertEquals(1f, h.state.percent, eps)
        assertEquals(1, h.stats.finishedCount)
        assertEquals(RestoreProgressMark.FINISHED, h.lastMark)
    }

    @Test
    fun `set percent accepts increase`() {
        val h = startedHost()
        h.dispatch(RestoreProgressEvent.SetPercent(0.4f))
        assertEquals(0.4f, h.state.percent, eps)
    }

    @Test
    fun `set percent clamps below zero and above one`() {
        val h = startedHost()
        h.dispatch(RestoreProgressEvent.SetPercent(-0.5f))
        assertEquals(0f, h.state.percent, eps)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(RestoreProgressEvent.SetPercent(2.0f))
        assertEquals(1f, h.state.percent, eps)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `set percent regression rejected`() {
        val h = startedHost()
        h.dispatch(RestoreProgressEvent.SetPercent(0.6f))
        h.dispatch(RestoreProgressEvent.SetPercent(0.3f))
        assertEquals(0.6f, h.state.percent, eps)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(RestoreProgressMark.REJECTED, h.lastMark)
    }

    @Test
    fun `fail records reason and stays at current step`() {
        val h = startedHost()
        h.dispatch(RestoreProgressEvent.StepDone)
        h.dispatch(RestoreProgressEvent.Fail("校验和不符"))
        assertEquals(RestoreStep.VALIDATE, h.state.step)
        assertNotNull(h.state.failure)
        assertEquals("校验和不符", h.state.failure)
    }

    @Test
    fun `step done while failed rejected until retry`() {
        val h = startedHost()
        h.dispatch(RestoreProgressEvent.Fail("压缩包损坏"))
        h.dispatch(RestoreProgressEvent.StepDone)
        assertEquals(RestoreStep.SCAN, h.state.step)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `retry increments count clears failure keeps percent`() {
        val h = startedHost()
        h.dispatch(RestoreProgressEvent.SetPercent(0.25f))
        h.dispatch(RestoreProgressEvent.Fail("解包失败"))
        h.dispatch(RestoreProgressEvent.Retry)
        assertNull(h.state.failure)
        assertEquals(1, h.state.retries)
        assertEquals(0.25f, h.state.percent, eps)
        assertEquals(RestoreStep.SCAN, h.state.step)
    }

    @Test
    fun `third retry allowed fourth exhausted`() {
        val h = startedHost()
        h.dispatch(RestoreProgressEvent.Fail("瞬时抖动"))
        h.dispatch(RestoreProgressEvent.Retry)
        h.dispatch(RestoreProgressEvent.Retry)
        h.dispatch(RestoreProgressEvent.Retry)
        assertEquals(3, h.state.retries)
        h.dispatch(RestoreProgressEvent.Retry)
        assertEquals(3, h.state.retries)
        assertEquals(1, h.stats.exhaustedCount)
        assertEquals(RestoreProgressMark.EXHAUSTED, h.lastMark)
    }

    @Test
    fun `retry without failure rejected`() {
        val h = startedHost()
        h.dispatch(RestoreProgressEvent.Retry)
        assertEquals(0, h.state.retries)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `reset clears retries percent and failure`() {
        val h = startedHost()
        h.dispatch(RestoreProgressEvent.SetPercent(0.7f))
        h.dispatch(RestoreProgressEvent.Fail("掉电"))
        h.dispatch(RestoreProgressEvent.Retry)
        h.dispatch(RestoreProgressEvent.Reset)
        assertEquals(RestoreStep.SCAN, h.state.step)
        assertEquals(0f, h.state.percent, eps)
        assertNull(h.state.failure)
        assertEquals(0, h.state.retries)
        assertFalse(h.degraded)
    }

    @Test
    fun `degraded true while retries above zero`() {
        val h = startedHost()
        h.dispatch(RestoreProgressEvent.Fail("网络闪断"))
        h.dispatch(RestoreProgressEvent.Retry)
        assertTrue(h.degraded)
    }

    @Test
    fun `nan percent rejected as invalid`() {
        val h = startedHost()
        h.dispatch(RestoreProgressEvent.SetPercent(Float.NaN))
        assertEquals(0f, h.state.percent, eps)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `stats snapshot counters and empty baseline all zero`() {
        val h = startedHost()
        h.dispatch(RestoreProgressEvent.StepDone)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        val empty = RestoreProgressStats.Empty.snapshot()
        assertTrue(empty.values.all { it == 0 })
    }

    @Test
    fun `zero percent stays valid at lower bound`() {
        val h = startedHost()
        h.dispatch(RestoreProgressEvent.SetPercent(0f))
        assertEquals(0f, h.state.percent, eps)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(RestoreProgressMark.PLAIN, h.lastMark)
    }

    @Test
    fun `one percent stays valid at upper bound`() {
        val h = startedHost()
        h.dispatch(RestoreProgressEvent.SetPercent(1f))
        assertEquals(1f, h.state.percent, eps)
        assertEquals(0, h.stats.clampedCount)
    }
}
