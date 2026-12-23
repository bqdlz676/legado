package io.legado.app.core.imports

import io.legado.app.core.imports.path.PathNote
import io.legado.app.core.imports.path.PathNormalizer
import io.legado.app.core.imports.path.PathResult
import io.legado.app.core.imports.path.PathRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PathNormalizer] 路径归一单测（纯 JVM，只用 org.junit，不引平台类型）。
 *
 * 断言回源生产件口径：分隔符统一、多余分隔折叠、`.` 段移除、扩展名小写、非法字符兜底、
 * 超长截断留痕、空输入拒绝；每条用例标注「改坏哪条规则会让它红」。
 */
class PathTest {

    /** 归一便捷入口：时间戳固定入参，避免测试依赖系统钟。 */
    private fun norm(raw: String?, max: Int = PathRules.MAX_PATH_LENGTH) =
        PathNormalizer.normalize(raw, 12345L, max)

    /** 反斜杠统一为正斜杠；改坏分隔符转换会保留 `\`。 */
    @Test
    fun backslash_convertedToSlash() {
        val r = norm("books\\novel\\a.txt")
        assertTrue(r is PathResult.Normalized)
        val n = r as PathResult.Normalized
        assertEquals("books/novel/a.txt", n.clean)
        assertTrue(n.notes.contains(PathNote.BackslashConverted))
    }

    /** 连续分隔符折叠为单个；改坏折叠会留下空段或 `//`。 */
    @Test
    fun separators_collapsed() {
        val n = norm("books//novel///a.txt") as PathResult.Normalized
        assertEquals("books/novel/a.txt", n.clean)
        assertTrue(n.notes.contains(PathNote.SeparatorCollapsed))
    }

    /** 当前目录段 `./` 移除；改坏会在段名里残留 `.`。 */
    @Test
    fun dotSegment_removed() {
        val n = norm("./books/./a.txt") as PathResult.Normalized
        assertEquals("books/a.txt", n.clean)
        assertTrue(n.notes.contains(PathNote.DotSegmentRemoved))
    }

    /** 扩展名转小写；改坏小写会保留大写原扩展名。 */
    @Test
    fun ext_lowercased() {
        val n = norm("a.EPUB") as PathResult.Normalized
        assertEquals("epub", n.ext)
        assertTrue(n.notes.contains(PathNote.ExtLowercased))
    }

    /** 文件名非法字符替换为下划线；改坏兜底会保留 `< > ?`。 */
    @Test
    fun illegalChar_replaced() {
        val n = norm("a<b>c?.txt") as PathResult.Normalized
        assertFalse(n.clean.contains("<"))
        assertFalse(n.clean.contains(">"))
        assertTrue(n.notes.contains(PathNote.IllegalCharReplaced))
    }

    /** 末尾多余分隔符裁掉；改坏裁剪会以 `/` 结尾。 */
    @Test
    fun trailingSlash_trimmed() {
        val n = norm("books/a.txt/") as PathResult.Normalized
        assertFalse(n.clean.endsWith("/"))
        assertTrue(n.notes.contains(PathNote.TrailingSeparatorTrimmed))
    }

    /** null 输入拒绝归一；改坏空值兜底会抛 NPE 或产出空串路径。 */
    @Test
    fun nullInput_invalid() {
        val r = norm(null)
        assertTrue(r is PathResult.Invalid)
        assertTrue((r as PathResult.Invalid).reason.isNotBlank())
    }

    /** 纯空白输入拒绝归一。 */
    @Test
    fun blankInput_invalid() {
        val r = norm("   ")
        assertTrue(r is PathResult.Invalid)
    }

    /** 超长截断保留扩展名；改坏截断会削掉后缀或超上限。 */
    @Test
    fun overLength_truncatedKeepingExt() {
        val longBody = "x".repeat(200)
        val n = norm("$longBody.txt", max = 60) as PathResult.Normalized
        assertEquals(60, n.clean.length)
        assertEquals("txt", n.ext)
        assertTrue(n.notes.contains(PathNote.Truncated))
    }

    /** `..` 段保留原样：无 FS 不可解析上级；改坏消歧会把上级段吞掉。 */
    @Test
    fun dotDot_preserved() {
        val n = norm("../books/a.txt") as PathResult.Normalized
        assertTrue(n.clean.contains(".."))
    }

    /** 无点文件名扩展名给空串；改坏扩展名拆分可能把隐藏文件误判。 */
    @Test
    fun noExt_emptyExt() {
        val n = norm("README") as PathResult.Normalized
        assertEquals("", n.ext)
    }

    /** 时间戳由入参携带并回挂结果；改坏时钟口径会读系统钟或丢 nowMs。 */
    @Test
    fun nowMs_attached() {
        val r = PathNormalizer.normalize("a.txt", 987654L)
        assertEquals(987654L, (r as PathResult.Normalized).nowMs)
    }

    /** 控制字符（制表符）按非法字符兜底替换；改坏控制字符判定会原样保留。 */
    @Test
    fun controlChar_replaced() {
        val n = norm("a\tb.txt") as PathResult.Normalized
        assertFalse(n.clean.contains("\t"))
        assertTrue(n.notes.contains(PathNote.IllegalCharReplaced))
    }
}
