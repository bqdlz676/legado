package io.legado.app.core.downloadstate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DownloadStateMachine] 状态机单测（纯 JVM，时机与进度全部注入）。
 *
 * 覆盖：完整生命周期合法迁移；非法迁移拒绝并给诊断；暂停 / 恢复保进度；
 * 失败三要素齐全；校验失败回滚链路；失败后重试回排队；kill switch 暂停活动任务
 * 并保留已下载字节。
 */
class DownloadStateMachineTest {

    private fun notice(reason: String = "当前网络不可用") = FailureNotice(
        reason = reason,
        nextAction = "检查网络后点击重新下载",
        alternative = "先读已下载章节，或改用仅 WiFi 下载",
    )

    @Test
    fun `完整生命周期 合法迁移到已完成`() {
        val machine = DownloadStateMachine("book-1")
        assertTrue(machine.enqueue() is TransitionOutcome.Accepted)
        assertTrue(machine.start() is TransitionOutcome.Accepted)
        assertTrue(machine.progress(500L, 1000L) is TransitionOutcome.Accepted)
        assertTrue(machine.verify() is TransitionOutcome.Accepted)
        assertTrue(machine.verifyOk() is TransitionOutcome.Accepted)
        assertEquals(DownloadPhase.INSTALLED, machine.phase)
        assertEquals(500L, machine.bytesDone)
        assertEquals(1000L, machine.totalBytes)
    }

    @Test
    fun `非法迁移 拒绝并给诊断不改状态`() {
        val machine = DownloadStateMachine("book-2")
        machine.enqueue()
        machine.start()
        machine.verify()
        machine.verifyOk()

        val rejected = machine.pause()
        assertTrue(rejected is TransitionOutcome.Rejected)
        val r = rejected as TransitionOutcome.Rejected
        assertEquals(DownloadPhase.INSTALLED, r.phase)
        assertTrue(r.diagnostic.contains("INSTALLED"))
        assertTrue(r.allowed.isNotEmpty())
        assertEquals(DownloadPhase.INSTALLED, machine.phase)
    }

    @Test
    fun `暂停恢复 保留已下载进度`() {
        val machine = DownloadStateMachine("book-3")
        machine.enqueue()
        machine.start()
        machine.progress(500L, 1000L)
        assertTrue(machine.pause() is TransitionOutcome.Accepted)
        assertEquals(DownloadPhase.PAUSED, machine.phase)
        assertEquals(500L, machine.bytesDone)
        assertTrue(machine.resume() is TransitionOutcome.Accepted)
        assertEquals(DownloadPhase.DOWNLOADING, machine.phase)
        assertEquals(500L, machine.bytesDone)
        machine.progress(800L, 1000L)
        assertEquals(800L, machine.bytesDone)
    }

    @Test
    fun `失败 挂三要素通知`() {
        val machine = DownloadStateMachine("book-4")
        machine.enqueue()
        machine.start()
        val result = machine.fail(notice("存储空间不足"))
        assertTrue(result is TransitionOutcome.Accepted)
        assertEquals(DownloadPhase.FAILED, machine.phase)

        val failure = machine.failure
        assertTrue(failure!!.reason.isNotBlank())
        assertTrue(failure.nextAction.isNotBlank())
        assertTrue(failure.alternative.isNotBlank())
        assertTrue(failure.message().contains("；"))
    }

    @Test
    fun `校验失败 回滚后复位空闲`() {
        val machine = DownloadStateMachine("book-5")
        machine.enqueue()
        machine.start()
        machine.progress(700L, 1000L)
        machine.verify()
        val rollback = machine.verifyFail(notice("摘要校验失败"))
        assertTrue(rollback is TransitionOutcome.Accepted)
        assertEquals(DownloadPhase.ROLLBACK, machine.phase)
        assertTrue(machine.rollbackDone() is TransitionOutcome.Accepted)
        assertEquals(DownloadPhase.IDLE, machine.phase)
    }

    @Test
    fun `失败后重试 重新排队`() {
        val machine = DownloadStateMachine("book-6")
        machine.enqueue()
        machine.start()
        machine.fail(notice())
        assertEquals(DownloadPhase.FAILED, machine.phase)
        val retry = machine.retry()
        assertTrue(retry is TransitionOutcome.Accepted)
        assertEquals(DownloadPhase.QUEUED, machine.phase)
    }

    @Test
    fun `kill switch 暂停活动任务并保留已下载字节`() {
        val machine = DownloadStateMachine("book-7")
        machine.enqueue()
        machine.start()
        machine.progress(640L, 1000L)
        val result = machine.onMalfunction(notice("状态机异常"))
        assertTrue(result is TransitionOutcome.Accepted)
        assertEquals(DownloadPhase.PAUSED, machine.phase)
        assertEquals(640L, machine.protectedBytes)
        assertEquals(640L, machine.bytesDone)
        assertTrue(machine.failure!!.reason.isNotBlank())
    }

    @Test
    fun `复位 清空进度与失败记录`() {
        val machine = DownloadStateMachine("book-8")
        machine.enqueue()
        machine.start()
        machine.progress(300L, 900L)
        machine.fail(notice())
        machine.reset()
        assertEquals(DownloadPhase.IDLE, machine.phase)
        assertEquals(0L, machine.bytesDone)
        assertEquals(0L, machine.totalBytes)
        assertNull(machine.failure)
        assertFalse(machine.protectedBytes != 0L)
    }
}
