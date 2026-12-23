package io.legado.app.ui2.importpage

import io.legado.app.ui2.importpage.state.ImportItemUi
import io.legado.app.ui2.importpage.state.ImportUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 六态可构造、文案兜底、重试标记与载荷留存。 */
class ImportStateTest {

    private fun sampleItem(name: String) = ImportItemUi(
        path = "/tmp/$name",
        name = name,
        format = "txt",
        sizeBytes = 1024L,
        checked = true,
    )

    @Test
    fun `idle headline is non blank`() {
        assertTrue(ImportUiState.Idle.headline().isNotBlank())
    }

    @Test
    fun `idle is not retryable`() {
        assertFalse(ImportUiState.Idle.canRetry())
    }

    @Test
    fun `picking headline is non blank`() {
        assertTrue(ImportUiState.Picking.headline().isNotBlank())
    }

    @Test
    fun `picking is not retryable`() {
        assertFalse(ImportUiState.Picking.canRetry())
    }

    @Test
    fun `scanning retains candidate tasks`() {
        val tasks = listOf(sampleItem("a.txt"), sampleItem("b.txt"))
        val state = ImportUiState.Scanning(tasks)
        assertTrue(state is ImportUiState.Scanning)
        assertEquals(tasks, (state as ImportUiState.Scanning).tasks)
    }

    @Test
    fun `scanning headline shows candidate count`() {
        val state = ImportUiState.Scanning(listOf(sampleItem("a.txt"), sampleItem("b.txt")))
        assertEquals("已发现 2 个候选", state.headline())
    }

    @Test
    fun `scanning accepts empty task list`() {
        val state = ImportUiState.Scanning(emptyList())
        assertTrue((state as ImportUiState.Scanning).tasks.isEmpty())
        assertEquals("已发现 0 个候选", state.headline())
    }

    @Test
    fun `scanning is not retryable`() {
        assertFalse(ImportUiState.Scanning(emptyList()).canRetry())
    }

    @Test
    fun `running retains done total current`() {
        val state = ImportUiState.Running(done = 3, total = 10, current = "a.txt")
        assertTrue(state is ImportUiState.Running)
        val running = state as ImportUiState.Running
        assertEquals(3, running.done)
        assertEquals(10, running.total)
        assertEquals("a.txt", running.current)
    }

    @Test
    fun `running headline shows progress fraction`() {
        val state = ImportUiState.Running(done = 3, total = 10, current = "a.txt")
        assertEquals("导入中 3/10", state.headline())
    }

    @Test
    fun `running headline without total falls back`() {
        val state = ImportUiState.Running(done = 0, total = 0, current = "")
        assertEquals("正在导入", state.headline())
    }

    @Test
    fun `running is not retryable`() {
        assertFalse(ImportUiState.Running(0, 1, "").canRetry())
    }

    @Test
    fun `done retains report`() {
        val state = ImportUiState.Done("成功 8，跳过 1")
        assertEquals("成功 8，跳过 1", (state as ImportUiState.Done).report)
    }

    @Test
    fun `done blank report falls back to completion`() {
        assertEquals("导入完成", ImportUiState.Done("").headline())
    }

    @Test
    fun `done is not retryable`() {
        assertFalse(ImportUiState.Done("x").canRetry())
    }

    @Test
    fun `failed retains message`() {
        val state = ImportUiState.Failed("文件损坏")
        assertEquals("文件损坏", (state as ImportUiState.Failed).msg)
    }

    @Test
    fun `failed blank message falls back`() {
        assertEquals("导入失败", ImportUiState.Failed("").headline())
    }

    @Test
    fun `failed is retryable`() {
        assertTrue(ImportUiState.Failed("网络断开").canRetry())
    }
}
