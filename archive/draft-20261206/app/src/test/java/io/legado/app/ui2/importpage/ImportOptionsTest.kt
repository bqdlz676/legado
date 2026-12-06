package io.legado.app.ui2.importpage

import io.legado.app.ui2.importpage.state.ImportOptionsUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 导入选项字段留存与单行汇总文案的兜底、回显口径。 */
class ImportOptionsTest {

    private fun options(
        encoding: String = "UTF-8",
        pattern: String = "",
        coverReplace: Boolean = false,
        dedupe: Boolean = true,
    ) = ImportOptionsUi(
        encoding = encoding,
        txtPattern = pattern,
        coverReplace = coverReplace,
        dedupe = dedupe,
    )

    @Test
    fun `summary is single line without newline`() {
        assertFalse(options().summary().contains("\n"))
    }

    @Test
    fun `summary is never blank`() {
        assertTrue(options(encoding = "", pattern = "").summary().isNotBlank())
    }

    @Test
    fun `summary echoes encoding`() {
        assertTrue(options(encoding = "GBK").summary().contains("GBK"))
    }

    @Test
    fun `summary echoes pattern`() {
        assertTrue(options(pattern = "^第.*回").summary().contains("^第.*回"))
    }

    @Test
    fun `summary reflects cover replace on`() {
        assertTrue(options(coverReplace = true).summary().contains("替换封面"))
    }

    @Test
    fun `summary reflects cover replace off`() {
        assertTrue(options(coverReplace = false).summary().contains("保留封面"))
    }

    @Test
    fun `summary reflects dedupe on`() {
        assertTrue(options(dedupe = true).summary().contains("判重跳过"))
    }

    @Test
    fun `summary reflects dedupe off`() {
        assertTrue(options(dedupe = false).summary().contains("不判重"))
    }

    @Test
    fun `blank encoding falls back to default word`() {
        assertTrue(options(encoding = "").summary().contains("默认编码"))
    }

    @Test
    fun `blank pattern falls back to unrestricted word`() {
        assertTrue(options(pattern = "").summary().contains("不限"))
    }

    @Test
    fun `data class equality holds for same fields`() {
        assertEquals(options(), options())
    }

    @Test
    fun `copy toggling flags changes summary`() {
        val on = options(coverReplace = false, dedupe = false)
        val off = on.copy(coverReplace = true, dedupe = true)
        assertTrue(off.summary().contains("替换封面"))
        assertTrue(on.summary().contains("保留封面"))
    }

    @Test
    fun `summary carries four segments`() {
        val summary = options(encoding = "UTF-8", pattern = ".*").summary()
        val segments = summary.split("；")
        assertEquals(4, segments.size)
    }
}
