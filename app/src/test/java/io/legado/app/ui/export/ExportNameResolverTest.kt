package io.legado.app.ui.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 导出文件名去重与后缀序号裁决器单测（纯 JVM，零平台依赖）。
 *
 * 覆盖：空闲名直出、精确重名加序、最小可用序号（跳过被占中段）、大小写不敏感全名 /
 * 主干判重、无扩展名与多段扩展名切分、点文件与尾点边界、空名 / 纯空白拒绝、非法字符与
 * 控制符拒绝、扩展名超长拒绝、序号到顶拒绝、占用表含空串 / 空白拒绝、主干前缀占用避让、
 * 幂等重复裁决；断言落到全名、主干、扩展名、序号与拒绝分支，均可失败。
 */
class ExportNameResolverTest {

    /** 取成功结论助手；非成功态由调用方先用分支断言锁定。 */
    private fun asAvailable(verdict: ExportNameVerdict): ExportNameVerdict.Available =
        verdict as ExportNameVerdict.Available

    // ---------- 主路径：空闲与加序 ----------

    @Test
    fun `free name keeps desired full name and suffix one`() {
        val verdict = ExportNameResolver.resolve(setOf<String>(), "导出名.txt")

        val available = asAvailable(verdict)
        assertEquals("导出名.txt", available.fullName)
        assertEquals("导出名", available.parts.stem)
        assertEquals("txt", available.parts.extension)
        assertEquals(1, available.suffixNo)
    }

    @Test
    fun `exact duplicate appends second suffix`() {
        val occupied = setOf<String>("导出名.txt")

        val verdict = ExportNameResolver.resolve(occupied, "导出名.txt")

        val available = asAvailable(verdict)
        assertEquals("导出名(2).txt", available.fullName)
        assertEquals(2, available.suffixNo)
    }

    @Test
    fun `picks smallest available suffix when second is taken`() {
        val occupied = setOf<String>("导出名.txt", "导出名(2).txt")

        val verdict = ExportNameResolver.resolve(occupied, "导出名.txt")

        val available = asAvailable(verdict)
        assertEquals("导出名(3).txt", available.fullName)
        assertEquals(3, available.suffixNo)
    }

    @Test
    fun `skips taken middle suffix and picks lowest free`() {
        val occupied = setOf<String>("导出名.txt", "导出名(3).txt")

        val verdict = ExportNameResolver.resolve(occupied, "导出名.txt")

        val available = asAvailable(verdict)
        assertEquals("导出名(2).txt", available.fullName)
        assertEquals(2, available.suffixNo)
    }

    @Test
    fun `suffix candidate compared case insensitively`() {
        val occupied = setOf<String>("name.txt", "NAME(2).txt")

        val verdict = ExportNameResolver.resolve(occupied, "name.txt")

        val available = asAvailable(verdict)
        assertEquals("name(3).txt", available.fullName)
        assertEquals(3, available.suffixNo)
    }

    // ---------- 大小写不敏感判重 ----------

    @Test
    fun `case insensitive full name collision triggers suffix`() {
        val occupied = setOf<String>("报告.TXT")

        val verdict = ExportNameResolver.resolve(occupied, "报告.txt")

        val available = asAvailable(verdict)
        assertEquals("报告(2).txt", available.fullName)
    }

    @Test
    fun `case insensitive stem collision triggers suffix`() {
        val occupied = setOf<String>("FOO.txt")

        val verdict = ExportNameResolver.resolve(occupied, "foo.docx")

        val available = asAvailable(verdict)
        assertEquals("foo(2).docx", available.fullName)
    }

    // ---------- 扩展名切分 ----------

    @Test
    fun `name without extension dedupes on stem`() {
        val occupied = setOf<String>("报告")

        val verdict = ExportNameResolver.resolve(occupied, "报告")

        val available = asAvailable(verdict)
        assertEquals("报告(2)", available.fullName)
        assertEquals("", available.parts.extension)
    }

    @Test
    fun `multi segment extension splits last segment`() {
        val occupied = setOf<String>("archive.tar.gz")

        val verdict = ExportNameResolver.resolve(occupied, "archive.tar.gz")

        val available = asAvailable(verdict)
        assertEquals("archive.tar(2).gz", available.fullName)
        assertEquals("archive.tar", available.parts.stem)
        assertEquals("gz", available.parts.extension)
    }

    @Test
    fun `leading dot file keeps no extension`() {
        val verdict = ExportNameResolver.resolve(setOf<String>(), ".gitignore")

        val available = asAvailable(verdict)
        assertEquals(".gitignore", available.fullName)
        assertEquals("", available.parts.extension)
    }

    @Test
    fun `trailing dot yields empty extension`() {
        val verdict = ExportNameResolver.resolve(setOf<String>(), "report.")

        val available = asAvailable(verdict)
        assertEquals("report", available.fullName)
        assertEquals("", available.parts.extension)
    }

    @Test
    fun `legal dots and dashes kept in stem`() {
        val verdict = ExportNameResolver.resolve(setOf<String>(), "my.book-v2.txt")

        val available = asAvailable(verdict)
        assertEquals("my.book-v2", available.parts.stem)
        assertEquals("txt", available.parts.extension)
    }

    // ---------- 拒绝边界 ----------

    @Test
    fun `empty desired name rejected as empty`() {
        val verdict = ExportNameResolver.resolve(setOf<String>(), "")

        assertTrue(verdict is ExportNameVerdict.EmptyName)
    }

    @Test
    fun `whitespace desired name rejected as empty`() {
        val verdict = ExportNameResolver.resolve(setOf<String>(), "   ")

        assertTrue(verdict is ExportNameVerdict.EmptyName)
    }

    @Test
    fun `illegal slash character rejected`() {
        val verdict = ExportNameResolver.resolve(setOf<String>(), "a/b.txt")

        assertTrue(verdict is ExportNameVerdict.IllegalCharacter)
    }

    @Test
    fun `illegal question mark rejected`() {
        val verdict = ExportNameResolver.resolve(setOf<String>(), "what?.txt")

        assertTrue(verdict is ExportNameVerdict.IllegalCharacter)
    }

    @Test
    fun `control character rejected`() {
        val verdict = ExportNameResolver.resolve(setOf<String>(), "name\u0001.txt")

        assertTrue(verdict is ExportNameVerdict.IllegalCharacter)
    }

    @Test
    fun `extension too long rejected`() {
        val longExtension = "x".repeat(ExportNameResolver.MAX_EXTENSION_LENGTH + 1)

        val verdict = ExportNameResolver.resolve(setOf<String>(), "name.$longExtension")

        assertTrue(verdict is ExportNameVerdict.ExtensionTooLong)
    }

    @Test
    fun `suffix exhausted rejects when every suffix number occupied`() {
        val occupied = buildSet<String> {
            add("n.txt")
            for (no in 2..ExportNameResolver.MAX_SUFFIX) {
                add("n($no).txt")
            }
        }

        val verdict = ExportNameResolver.resolve(occupied, "n.txt")

        assertTrue(verdict is ExportNameVerdict.SuffixExhausted)
    }

    @Test
    fun `occupied set containing empty string rejected`() {
        val occupied = setOf<String>("", "other.txt")

        val verdict = ExportNameResolver.resolve(occupied, "n.txt")

        assertTrue(verdict is ExportNameVerdict.OccupiedInvalid)
    }

    @Test
    fun `occupied set containing blank entry rejected`() {
        val occupied = setOf<String>("   ", "other.txt")

        val verdict = ExportNameResolver.resolve(occupied, "n.txt")

        assertTrue(verdict is ExportNameVerdict.OccupiedInvalid)
    }

    // ---------- 主干前缀占用 ----------

    @Test
    fun `occupied stem as prefix blocks different extension`() {
        val occupied = setOf<String>("报告.txt")

        val verdict = ExportNameResolver.resolve(occupied, "报告.docx")

        val available = asAvailable(verdict)
        assertEquals("报告(2).docx", available.fullName)
    }

    @Test
    fun `occupied stem only blocks suffixed candidate`() {
        val occupied = setOf<String>("报告")

        val verdict = ExportNameResolver.resolve(occupied, "报告.txt")

        val available = asAvailable(verdict)
        assertEquals("报告(2).txt", available.fullName)
    }

    // ---------- 幂等 ----------

    @Test
    fun `resolution is idempotent across repeated calls`() {
        val occupied = setOf<String>("a.txt", "a(2).txt")

        val first = ExportNameResolver.resolve(occupied, "a.txt")
        val second = ExportNameResolver.resolve(occupied, "a.txt")

        assertEquals(asAvailable(first).fullName, asAvailable(second).fullName)
        assertEquals(asAvailable(first).suffixNo, asAvailable(second).suffixNo)
    }

    @Test
    fun `multi segment duplicate keeps last extension after suffix`() {
        val occupied = setOf<String>("a.tar.gz")

        val verdict = ExportNameResolver.resolve(occupied, "a.tar.gz")

        val available = asAvailable(verdict)
        assertEquals("a.tar(2).gz", available.fullName)
    }
}
