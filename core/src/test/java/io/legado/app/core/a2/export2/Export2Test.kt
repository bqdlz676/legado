package io.legado.app.core.a2.export2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * export2 三件（Format / Name / ExportStats）纯 JVM 单测。
 *
 * 断言回源生产件 KDoc 口径：txt/epub/md 三型命中；未知型判 invalid 回落 txt；
 * EPUB 缺元数据标 metaMissing 补默认并留痕；非法字符替换、超长截断、重名追加序号；
 * 统计计数逐项对账。每条用例标注「改坏哪条规则会让它红」。
 */
class Export2Test {

    /** 正常：txt 标识解析为 TXT，非 invalid。 */
    @Test
    fun txtResolvesToTxt() {
        val resolved = FormatResolver.resolve("txt")
        assertEquals(ExportFormat.TXT, resolved.format)
        assertFalse(resolved.invalid)
    }

    /** 正常：epub 标识解析为 EPUB。 */
    @Test
    fun epubResolvesToEpub() {
        val resolved = FormatResolver.resolve("epub")
        assertEquals(ExportFormat.EPUB, resolved.format)
        assertFalse(resolved.invalid)
    }

    /** 正常：md 与 markdown 两种写法都解析为 MD。 */
    @Test
    fun markdownAliasesResolveToMd() {
        assertEquals(ExportFormat.MD, FormatResolver.resolve("md").format)
        assertEquals(ExportFormat.MD, FormatResolver.resolve("markdown").format)
    }

    /** 非法：未知格式判 invalid，回落 TXT，原始串留痕。 */
    @Test
    fun unknownFormatFallsBackToTxt() {
        val resolved = FormatResolver.resolve("docx")
        assertEquals(ExportFormat.TXT, resolved.format)
        assertTrue(resolved.invalid)
        assertEquals("docx", resolved.raw)
    }

    /** 边界：空白格式串判 invalid 回落 TXT。 */
    @Test
    fun blankFormatIsInvalid() {
        val resolved = FormatResolver.resolve("   ")
        assertEquals(ExportFormat.TXT, resolved.format)
        assertTrue(resolved.invalid)
    }

    /** 非法：EPUB 缺标题与作者，标 metaMissing，补默认值并列出兜底字段。 */
    @Test
    fun epubMissingMetaIsFilledAndMarked() {
        val resolution = MetadataFiller.fill(BookMeta(null, null), ExportFormat.EPUB)
        assertTrue(resolution.metaMissing)
        assertEquals(MetadataFiller.DEFAULT_TITLE, resolution.title)
        assertEquals(MetadataFiller.DEFAULT_AUTHOR, resolution.author)
        assertEquals(listOf("title", "author"), resolution.appliedDefaults)
    }

    /** 正常：EPUB 元数据齐全，不标 metaMissing，原值原样保留。 */
    @Test
    fun epubCompleteMetaIsKept() {
        val resolution = MetadataFiller.fill(BookMeta("史记", "司马迁"), ExportFormat.EPUB)
        assertFalse(resolution.metaMissing)
        assertEquals("史记", resolution.title)
        assertEquals("司马迁", resolution.author)
        assertTrue(resolution.appliedDefaults.isEmpty())
    }

    /** 边界：TXT 缺元数据不标 metaMissing，兜底值仍补齐留痕。 */
    @Test
    fun txtMissingMetaIsNotMarked() {
        val resolution = MetadataFiller.fill(BookMeta("", null), ExportFormat.TXT)
        assertFalse(resolution.metaMissing)
        assertEquals(MetadataFiller.DEFAULT_TITLE, resolution.title)
        assertEquals(MetadataFiller.DEFAULT_AUTHOR, resolution.author)
    }

    /** 正常：文件名中非法字符替换为下划线，标 sanitized。 */
    @Test
    fun illegalCharsAreReplaced() {
        val result = FileNameFactory.generate("a/b:c*d?", existing = emptySet())
        assertEquals("a_b_c_d_", result.name)
        assertTrue(result.sanitized)
        assertFalse(result.truncated)
        assertFalse(result.renamed)
    }

    /** 边界：超长文件名截到上限，标 truncated。 */
    @Test
    fun longNameIsTruncated() {
        val raw = "书".repeat(FileNameFactory.MAX_LENGTH + 20)
        val result = FileNameFactory.generate(raw, existing = emptySet())
        assertTrue(result.truncated)
        assertEquals(FileNameFactory.MAX_LENGTH, result.name.length)
    }

    /** 正常：与既有文件名重名，追加序号避让，标 renamed。 */
    @Test
    fun duplicateNameGetsSuffix() {
        val result = FileNameFactory.generate("史记", existing = setOf("史记"))
        assertEquals("史记 (2)", result.name)
        assertTrue(result.renamed)
    }

    /** 边界：清洗后为空的文件名兜底为「未命名」。 */
    @Test
    fun blankNameFallsBackToDefault() {
        val result = FileNameFactory.generate("///", existing = emptySet())
        assertEquals("未命名", result.name)
    }

    /** 对账：格式分布、invalid/metaMissing/truncated/renamed 计数逐项入账。 */
    @Test
    fun statsCountFormatsAndFlags() {
        val recorder = ExportStatsRecorder()
        recorder.recordFormat(FormatResolver.resolve("txt"))
        recorder.recordFormat(FormatResolver.resolve("epub"))
        recorder.recordFormat(FormatResolver.resolve("md"))
        recorder.recordFormat(FormatResolver.resolve("docx"))
        recorder.recordMeta(MetadataFiller.fill(BookMeta(null, null), ExportFormat.EPUB))
        recorder.recordName(FileNameFactory.generate("a/b", existing = setOf("a_b")))
        val stats = recorder.snapshot()
        assertEquals(4L, stats.exportCount)
        assertEquals(1L, stats.txtCount)
        assertEquals(1L, stats.epubCount)
        assertEquals(1L, stats.mdCount)
        assertEquals(1L, stats.invalidCount)
        assertEquals(1L, stats.metaMissingCount)
        assertEquals(1L, stats.renamedCount)
        assertEquals(0L, stats.truncatedCount)
    }

    /** 兜底：无记录时计数全归零。 */
    @Test
    fun emptyRecorderBaselineIsZero() {
        val stats = ExportStatsRecorder().snapshot()
        assertEquals(ExportStats.Empty, stats)
    }
}
