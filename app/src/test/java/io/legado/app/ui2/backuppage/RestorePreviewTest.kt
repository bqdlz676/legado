package io.legado.app.ui2.backuppage

import io.legado.app.ui2.backuppage.state.RestorePreviewUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 预览字段暴露与版本比对：一致 / 不一致 / 缺版本三类分支。
 */
class RestorePreviewTest {

    private fun preview(version: String = "1.0.0") = RestorePreviewUi(
        createdAt = "2026-12-06 20:00",
        itemCount = 18,
        totalBytes = 2_048_000L,
        appVersion = version,
    )

    @Test
    fun `fields expose`() {
        val p = preview()
        assertEquals("2026-12-06 20:00", p.createdAt)
        assertEquals(18, p.itemCount)
        assertEquals(2_048_000L, p.totalBytes)
        assertEquals("1.0.0", p.appVersion)
    }

    @Test
    fun `equal version returns null warning`() {
        assertNull(preview("1.0.0").mismatchWarning("1.0.0"))
    }

    @Test
    fun `different version returns warning`() {
        assertNotNull(preview("1.0.0").mismatchWarning("2.0.0"))
    }

    @Test
    fun `warning carries backup version`() {
        val warning = preview("1.0.0").mismatchWarning("2.0.0")
        assertTrue(requireNotNull(warning).contains("1.0.0"))
    }

    @Test
    fun `warning carries current version`() {
        val warning = preview("1.0.0").mismatchWarning("2.0.0")
        assertTrue(requireNotNull(warning).contains("2.0.0"))
    }

    @Test
    fun `blank backup version returns null`() {
        assertNull(preview("").mismatchWarning("1.0.0"))
    }

    @Test
    fun `blank current version returns null`() {
        assertNull(preview("1.0.0").mismatchWarning(""))
    }

    @Test
    fun `both blank returns null`() {
        assertNull(preview("").mismatchWarning(""))
    }

    @Test
    fun `same patch branch different build warns`() {
        assertNotNull(preview("1.0.0").mismatchWarning("1.0.1"))
    }

    @Test
    fun `zero item count and bytes expose`() {
        val p = RestorePreviewUi("未命名", 0, 0L, "1.0.0")
        assertEquals(0, p.itemCount)
        assertEquals(0L, p.totalBytes)
    }

    @Test
    fun `warning mentions incompatibility`() {
        val warning = preview("1.0.0").mismatchWarning("2.0.0")
        assertTrue(requireNotNull(warning).contains("不兼容"))
    }

    @Test
    fun `version string strict equality avoids false mismatch`() {
        assertNull(preview("1.2.3").mismatchWarning("1.2.3"))
    }
}
