package io.legado.app.core.sync.delta

import io.legado.app.core.sync.delta.resume.ResumeEvent
import io.legado.app.core.sync.delta.resume.ResumeMachine
import io.legado.app.core.sync.delta.resume.ResumeNote
import io.legado.app.core.sync.delta.resume.ResumeResult
import io.legado.app.core.sync.delta.resume.ResumeState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [ResumeMachine] 断点续传状态机单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 断言回源生产件口径：合法转移表逐条覆盖、非法转移不改态留原因、续传从上次偏移继续、
 * 偏移越界回 0 并留痕、负偏移钳 0；每条用例标注「改坏哪条规则会让它红」。
 */
class ResumeTest {

    /** 执行一次转移；默认总长度 100、时间戳 1000，用例只覆盖需要区分的参数。 */
    private fun go(
        state: ResumeState,
        event: ResumeEvent,
        offset: Long = 0L,
        bytes: Long = 0L,
        total: Long = 100L,
        nowMs: Long = 1000L,
    ) = ResumeMachine.transition(state, event, offset, bytes, total, nowMs)

    /** 取 Transitioned 分支；非该态直接红。 */
    private fun transitioned(r: ResumeResult): ResumeResult.Transitioned {
        assertTrue(r is ResumeResult.Transitioned)
        return r as ResumeResult.Transitioned
    }

    /** 取 Rejected 分支；非该态直接红。 */
    private fun rejected(r: ResumeResult): ResumeResult.Rejected {
        assertTrue(r is ResumeResult.Rejected)
        return r as ResumeResult.Rejected
    }

    /** IDLE + Start：进入传输中，断点归零，记全新会话留痕，时间戳取自入参。 */
    @Test
    fun idleStart_partial_zeroOffset() {
        val r = transitioned(go(ResumeState.IDLE, ResumeEvent.Start))
        assertEquals(ResumeState.PARTIAL, r.newState)
        assertEquals(0L, r.offset)
        assertTrue(r.notes.contains(ResumeNote.FreshStart))
        assertEquals(1000L, r.atMs)
    }

    /** PARTIAL + 分片：断点由 10 推进到 30，记偏移推进留痕。 */
    @Test
    fun chunkReceived_offsetAdvanced() {
        val r = transitioned(go(ResumeState.PARTIAL, ResumeEvent.ChunkReceived, offset = 10, bytes = 20))
        assertEquals(30L, r.offset)
        assertTrue(r.notes.contains(ResumeNote.OffsetAdvanced))
    }

    /** 分片后偏移超出总长度：回 0 并记越界留痕。 */
    @Test
    fun offsetOutOfBound_resetZero() {
        val r = transitioned(
            go(ResumeState.PARTIAL, ResumeEvent.ChunkReceived, offset = 90, bytes = 20, total = 100),
        )
        assertEquals(0L, r.offset)
        assertTrue(r.notes.contains(ResumeNote.OffsetOutOfBoundReset))
    }

    /** 分片字节为负导致偏移为负：钳到 0 并记负偏移留痕。 */
    @Test
    fun negativeOffset_clampZero() {
        val r = transitioned(
            go(ResumeState.PARTIAL, ResumeEvent.ChunkReceived, offset = 5, bytes = -20),
        )
        assertEquals(0L, r.offset)
        assertTrue(r.notes.contains(ResumeNote.NegativeOffsetClamped))
    }

    /** PARTIAL + Complete：进入完成态，保留最终偏移。 */
    @Test
    fun partialComplete_done() {
        val r = transitioned(go(ResumeState.PARTIAL, ResumeEvent.Complete, offset = 100))
        assertEquals(ResumeState.DONE, r.newState)
        assertEquals(100L, r.offset)
        assertTrue(r.notes.contains(ResumeNote.Completed))
    }

    /** PARTIAL + Fail：进入失败态，断点偏移原样保留。 */
    @Test
    fun partialFail_failedKeepsOffset() {
        val r = transitioned(go(ResumeState.PARTIAL, ResumeEvent.Fail, offset = 42))
        assertEquals(ResumeState.FAILED, r.newState)
        assertEquals(42L, r.offset)
        assertTrue(r.notes.contains(ResumeNote.Failed))
    }

    /** FAILED + Retry：从上次断点 42 继续续传到传输中，记续传留痕。 */
    @Test
    fun failedRetry_resumesFromOffset() {
        val r = transitioned(go(ResumeState.FAILED, ResumeEvent.Retry, offset = 42))
        assertEquals(ResumeState.PARTIAL, r.newState)
        assertEquals(42L, r.offset)
        assertTrue(r.notes.contains(ResumeNote.ResumedFromOffset))
    }

    /** FAILED + Reset：回未开始态，断点丢弃归零。 */
    @Test
    fun failedReset_idle() {
        val r = transitioned(go(ResumeState.FAILED, ResumeEvent.Reset, offset = 42))
        assertEquals(ResumeState.IDLE, r.newState)
        assertEquals(0L, r.offset)
        assertTrue(r.notes.contains(ResumeNote.ResetToIdle))
    }

    /** DONE + Reset：终态复位回未开始态。 */
    @Test
    fun doneReset_idle() {
        val r = transitioned(go(ResumeState.DONE, ResumeEvent.Reset))
        assertEquals(ResumeState.IDLE, r.newState)
    }

    /** IDLE + Complete：非法转移，状态保持 IDLE，理由非空且点名事件。 */
    @Test
    fun idleComplete_rejected() {
        val r = rejected(go(ResumeState.IDLE, ResumeEvent.Complete))
        assertEquals(ResumeState.IDLE, r.state)
        assertTrue(r.reason.isNotBlank())
        assertTrue(r.reason.contains("Complete"))
    }

    /** FAILED + Complete：非法转移，状态保持 FAILED。 */
    @Test
    fun failedComplete_rejected() {
        val r = rejected(go(ResumeState.FAILED, ResumeEvent.Complete))
        assertEquals(ResumeState.FAILED, r.state)
    }

    /** DONE + 分片：终态不再接收分片，非法转移，状态保持 DONE。 */
    @Test
    fun doneChunk_rejected() {
        val r = rejected(go(ResumeState.DONE, ResumeEvent.ChunkReceived, bytes = 5))
        assertEquals(ResumeState.DONE, r.state)
    }

    /** 重试时断点越界：续传前规范化回 0 并记越界留痕。 */
    @Test
    fun retryOutOfBound_resetZero() {
        val r = transitioned(go(ResumeState.FAILED, ResumeEvent.Retry, offset = 150, total = 100))
        assertEquals(0L, r.offset)
        assertTrue(r.notes.contains(ResumeNote.OffsetOutOfBoundReset))
    }
}
