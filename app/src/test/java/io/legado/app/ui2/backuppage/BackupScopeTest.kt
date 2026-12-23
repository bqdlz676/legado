package io.legado.app.ui2.backuppage

import io.legado.app.ui2.backuppage.state.BackupScopeUi
import io.legado.app.ui2.backuppage.state.formatBackupBytes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 六开关默认态、选中计数与体积估算文案（含边界与负值回落）。
 */
class BackupScopeTest {

    @Test
    fun `defaults books progress marks settings on`() {
        val scope = BackupScopeUi()
        assertTrue(scope.books)
        assertTrue(scope.progress)
        assertTrue(scope.marks)
        assertTrue(scope.settings)
    }

    @Test
    fun `defaults sources covers off`() {
        val scope = BackupScopeUi()
        assertFalse(scope.sources)
        assertFalse(scope.covers)
    }

    @Test
    fun `default selected count is four`() {
        assertEquals(4, BackupScopeUi().selectedCount())
    }

    @Test
    fun `all six on counts six`() {
        val scope = BackupScopeUi(
            books = true,
            progress = true,
            marks = true,
            settings = true,
            sources = true,
            covers = true,
        )
        assertEquals(6, scope.selectedCount())
    }

    @Test
    fun `all off counts zero`() {
        val scope = BackupScopeUi(
            books = false,
            progress = false,
            marks = false,
            settings = false,
            sources = false,
            covers = false,
        )
        assertEquals(0, scope.selectedCount())
    }

    @Test
    fun `one on counts one`() {
        // 默认构造下 progress / marks / settings 为 true；单开用例须显式把其余五项置 false。
        val scope = BackupScopeUi(
            books = true,
            progress = false,
            marks = false,
            settings = false,
            sources = false,
            covers = false,
        )
        assertEquals(1, scope.selectedCount())
    }

    @Test
    fun `estimate zero bytes`() {
        assertEquals("0 B", formatBackupBytes(0))
    }

    @Test
    fun `estimate bytes under kilobyte`() {
        assertEquals("512 B", formatBackupBytes(512))
    }

    @Test
    fun `estimate bytes just under kilobyte`() {
        assertEquals("1023 B", formatBackupBytes(1023))
    }

    @Test
    fun `estimate one kilobyte`() {
        assertEquals("1 KB", formatBackupBytes(1024))
    }

    @Test
    fun `estimate odd kilobyte amount`() {
        assertEquals("1 KB", formatBackupBytes(1536))
    }

    @Test
    fun `estimate bytes just under megabyte`() {
        assertEquals("1023 KB", formatBackupBytes(1048575))
    }

    @Test
    fun `estimate one megabyte`() {
        assertEquals("1 MB", formatBackupBytes(1048576))
    }

    @Test
    fun `estimate two megabytes`() {
        assertEquals("2 MB", formatBackupBytes(2_097_152))
    }

    @Test
    fun `estimate negative bytes falls back to zero`() {
        assertEquals("0 B", formatBackupBytes(-4096))
    }

    @Test
    fun `scope estimate delegates to shared formatter`() {
        val scope = BackupScopeUi()
        assertEquals("2 KB", scope.estimateText(2048))
    }

    @Test
    fun `scope keys are stable`() {
        assertEquals("books", BackupScopeUi.KEY_BOOKS)
        assertEquals("progress", BackupScopeUi.KEY_PROGRESS)
        assertEquals("marks", BackupScopeUi.KEY_MARKS)
        assertEquals("settings", BackupScopeUi.KEY_SETTINGS)
        assertEquals("sources", BackupScopeUi.KEY_SOURCES)
        assertEquals("covers", BackupScopeUi.KEY_COVERS)
    }
}
