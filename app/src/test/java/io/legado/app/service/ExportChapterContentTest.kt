package io.legado.app.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 导出章节正文的空值归类契约守卫。
 *
 * 守的边界：有正文原样保留；普通章无内容跳过；卷册无内容留空节；已有空正文保留；
 * 字面字符串 "null" 不算空，按正文保留。
 */
class ExportChapterContentTest {

    @Test
    fun keepsAvailableContentUnchanged() {
        assertEquals("chapter body", resolveExportChapterContent("chapter body", false))
    }

    @Test
    fun skipsOrdinaryChapterWithoutContent() {
        assertNull(resolveExportChapterContent(null, false))
    }

    @Test
    fun keepsVolumeWithoutContentAsEmptySection() {
        assertEquals("", resolveExportChapterContent(null, true))
    }

    @Test
    fun keepsAvailableEmptyContent() {
        assertEquals("", resolveExportChapterContent("", false))
    }

    @Test
    fun keepsLiteralNullContent() {
        assertEquals("null", resolveExportChapterContent("null", false))
    }
}
