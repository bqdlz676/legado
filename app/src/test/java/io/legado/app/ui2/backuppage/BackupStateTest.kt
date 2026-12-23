package io.legado.app.ui2.backuppage

import io.legado.app.ui2.backuppage.state.BackupProgressModel
import io.legado.app.ui2.backuppage.state.BackupReport
import io.legado.app.ui2.backuppage.state.BackupUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 四态构造、headline 兜底文案、canRetry 分派、报告字段与进度模型夹取。
 */
class BackupStateTest {

    private fun sampleReport() = BackupReport(
        createdAt = "2026-12-06 20:00",
        itemCount = 18,
        totalBytes = 2_048_000L,
    )

    @Test
    fun `idle state is bare`() {
        val state: BackupUiState = BackupUiState.Idle
        assertTrue(state is BackupUiState.Idle)
    }

    @Test
    fun `running state carries stage and percent`() {
        val state = BackupUiState.Running("打包书籍", 37)
        assertEquals("打包书籍", state.stage)
        assertEquals(37, state.percent)
    }

    @Test
    fun `done state carries report`() {
        val state = BackupUiState.Done(sampleReport())
        assertEquals(18, state.report?.itemCount)
        assertEquals(2_048_000L, state.report?.totalBytes)
    }

    @Test
    fun `done state allows null report`() {
        val state = BackupUiState.Done(null)
        assertNull(state.report)
    }

    @Test
    fun `failed state carries msg`() {
        val state = BackupUiState.Failed("断网")
        assertEquals("断网", state.msg)
    }

    @Test
    fun `headline idle`() {
        assertEquals("备份与恢复", BackupUiState.Idle.headline())
    }

    @Test
    fun `headline running nonblank stage`() {
        assertEquals("写入封面", BackupUiState.Running("写入封面", 60).headline())
    }

    @Test
    fun `headline running blank stage falls back`() {
        assertEquals("备份进行中…", BackupUiState.Running("", 20).headline())
    }

    @Test
    fun `headline done`() {
        assertEquals("备份完成", BackupUiState.Done(sampleReport()).headline())
    }

    @Test
    fun `headline failed`() {
        assertEquals("备份失败", BackupUiState.Failed("空间不足").headline())
    }

    @Test
    fun `idle can retry`() {
        assertTrue(BackupUiState.Idle.canRetry())
    }

    @Test
    fun `running cannot retry`() {
        assertFalse(BackupUiState.Running("打包", 10).canRetry())
    }

    @Test
    fun `done cannot retry`() {
        assertFalse(BackupUiState.Done(sampleReport()).canRetry())
    }

    @Test
    fun `failed can retry`() {
        assertTrue(BackupUiState.Failed("校验失败").canRetry())
    }

    @Test
    fun `report fields expose`() {
        val report = sampleReport()
        assertEquals("2026-12-06 20:00", report.createdAt)
        assertEquals(18, report.itemCount)
        assertEquals(2_048_000L, report.totalBytes)
    }

    @Test
    fun `progress percent below zero clamps to zero`() {
        val model = BackupProgressModel("打包", -5, 12).clamped()
        assertEquals(0, model.clampedPercent)
    }

    @Test
    fun `progress percent above hundred clamps to hundred`() {
        val model = BackupProgressModel("写入", 130, 9).clamped()
        assertEquals(100, model.clampedPercent)
    }

    @Test
    fun `progress eta negative clamps to zero`() {
        val model = BackupProgressModel("打包", 40, -3).clamped()
        assertEquals(0, model.clampedEta)
    }

    @Test
    fun `progress clamped copy keeps step`() {
        val model = BackupProgressModel("写入封面", 77, 20).clamped()
        assertEquals("写入封面", model.step)
        assertEquals(77, model.clampedPercent)
        assertEquals(20, model.clampedEta)
    }
}
