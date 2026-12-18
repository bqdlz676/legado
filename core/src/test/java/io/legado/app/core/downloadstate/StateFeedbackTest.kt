package io.legado.app.core.downloadstate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [StateFeedback] 统一反馈层单测（纯 JVM，状态与通知注入）。
 *
 * 覆盖：未知态占位可重试且不空白；失败态三要素成文；状态机快照出反馈，
 * 失败 / 回滚可重试，已完成不可重试。
 */
class StateFeedbackTest {

    @Test
    fun `未知态 占位可重试不空白`() {
        val snapshot = StateFeedback.unknown(FeedbackKind.DOWNLOAD)
        assertTrue(snapshot.canRetry)
        assertTrue(snapshot.placeholder.isNotBlank())
        assertTrue(snapshot.message.isNotBlank())
        assertNotNull(snapshot.notice)
        assertEquals("未知", snapshot.phase)
    }

    @Test
    fun `失败态 三要素成文可重试`() {
        val notice = FailureNotice(
            reason = "移动网络被禁",
            nextAction = "在设置中允许移动网络下载",
            alternative = "切换仅 WiFi 后重试",
        )
        val snapshot = StateFeedback.fromNotice(FeedbackKind.DOWNLOAD, "下载失败", notice)
        assertTrue(snapshot.canRetry)
        assertTrue(snapshot.message.contains("移动网络被禁"))
        assertTrue(snapshot.message.contains("在设置中允许移动网络下载"))
        assertTrue(snapshot.message.contains("切换仅 WiFi 后重试"))
        assertNotNull(snapshot.notice)
    }

    @Test
    fun `状态机快照 失败回滚可重试 已完成不可重试`() {
        val machine = DownloadStateMachine("fb-1")
        machine.enqueue()
        machine.start()
        machine.fail(
            FailureNotice(
                reason = "存储不足",
                nextAction = "清理空间后重试",
                alternative = "先读已下载章节",
            ),
        )
        val failed = StateFeedback.fromMachine(FeedbackKind.DOWNLOAD, machine)
        assertTrue(failed.canRetry)
        assertEquals("下载失败", failed.phase)

        machine.reset()
        machine.enqueue()
        machine.start()
        machine.verify()
        machine.verifyOk()
        val installed = StateFeedback.fromMachine(FeedbackKind.DOWNLOAD, machine)
        assertTrue(!installed.canRetry)
        assertEquals("已完成", installed.phase)
    }

    @Test
    fun `五类状态共用同一反馈结构`() {
        val kinds = FeedbackKind.values()
        assertEquals(5, kinds.size)
        for (kind in kinds) {
            val snapshot = StateFeedback.unknown(kind)
            assertEquals(kind, snapshot.kind)
            assertTrue(snapshot.canRetry)
            assertTrue(snapshot.placeholder.isNotBlank())
        }
    }
}
