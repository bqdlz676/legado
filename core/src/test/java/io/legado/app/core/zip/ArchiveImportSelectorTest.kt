package io.legado.app.core.zip

import io.legado.app.core.zip.ArchiveImportSelector.ArchiveEntry
import io.legado.app.core.zip.ArchiveImportSelector.SelectResult.ContainsUnsafe
import io.legado.app.core.zip.ArchiveImportSelector.SelectResult.EmptyPackage
import io.legado.app.core.zip.ArchiveImportSelector.SelectResult.Importable
import io.legado.app.core.zip.ArchiveImportSelector.SelectResult.MissingName
import io.legado.app.core.zip.ArchiveImportSelector.SelectResult.NoImportable
import io.legado.app.core.zip.ArchiveImportSelector.SelectResult.OverflowRejected
import io.legado.app.core.zip.ArchiveImportSelector.SelectResult
import io.legado.app.core.zip.ArchiveImportSelector.UnsafeReason
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [ArchiveImportSelector] 压缩包导入选择单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：六种白名单扩展名全命中；其余类型计数并截断列名；绝对路径 /
 * 盘符 / `..` 段 / 超深 / 疑似炸弹四类安全规则逐一拦下；同名忽略大小写取最大、被顶留痕；
 * 空包 / 超量 / 名缺失 / 含不安全仍返子集 / 无可导入各有封闭分支；次序保持、同输入两次
 * 结论一致。每条用例标注「改坏哪条生产规则会让它红」。
 */
class ArchiveImportSelectorTest {

    /** 夹具快捷构造：默认解压 1000 字节、压缩 100 字节、非目录、无校验和。 */
    private fun entry(
        name: String,
        uncompressed: Long = 1_000L,
        compressed: Long = 100L,
        isDirectory: Boolean = false,
        checksum: String? = null,
    ): ArchiveEntry = ArchiveEntry(
        name = name,
        uncompressedSize = uncompressed,
        compressedSize = compressed,
        isDirectory = isDirectory,
        checksum = checksum,
    )

    @Test
    fun `白名单六种扩展名全部命中入选`() {
        // 红点：任一扩展名被漏判为不支持，books 数量或书名断言会红。
        val result = ArchiveImportSelector.select(
            listOf(
                entry("书一.txt"),
                entry("书二.epub"),
                entry("书三.pdf"),
                entry("书四.mobi"),
                entry("书五.azw3"),
                entry("书六.docx"),
            ),
        )
        val imported = result as Importable
        assertEquals(6, imported.books.size)
        assertEquals("书一.txt", imported.books[0].displayName)
        assertEquals("书二.epub", imported.books[1].displayName)
        assertEquals("书三.pdf", imported.books[2].displayName)
        assertEquals("书四.mobi", imported.books[3].displayName)
        assertEquals("书五.azw3", imported.books[4].displayName)
        assertEquals("书六.docx", imported.books[5].displayName)
        assertEquals(0, imported.summary.unsafe)
        assertEquals(0, imported.summary.unsupported)
    }

    @Test
    fun `不支持类型计数并按次序列名最多十个`() {
        // 红点：不支持计数漏算、列名超过 10 个或次序错乱，断言会红。
        val names = (1..12).map { "杂项$it.unknown" }
        val result = ArchiveImportSelector.select(names.map { entry(it) })
        val none = result as NoImportable
        assertEquals(12, none.summary.unsupported)
        assertEquals(10, none.unsupportedNames.size)
        assertEquals("杂项1.unknown", none.unsupportedNames[0])
        assertEquals("杂项10.unknown", none.unsupportedNames[9])
    }

    @Test
    fun `目录条目归不支持不计入可导入`() {
        // 红点：目录被当成书籍入选，books 数量断言会红。
        val result = ArchiveImportSelector.select(
            listOf(
                entry("章节目录/", isDirectory = true),
                entry("正文.txt"),
            ),
        )
        val imported = result as Importable
        assertEquals(1, imported.books.size)
        assertEquals("正文.txt", imported.books[0].displayName)
        assertEquals(1, imported.summary.unsupported)
    }

    @Test
    fun `前导斜杠绝对路径被拦截`() {
        // 红点：绝对路径未命中 AbsolutePath，unsafe 为空或原因断言会红。
        val result = ArchiveImportSelector.select(listOf(entry("/etc/book.txt")))
        val unsafe = (result as ContainsUnsafe).unsafe
        assertEquals(1, unsafe.size)
        assertEquals("/etc/book.txt", unsafe[0].name)
        assertEquals(listOf(UnsafeReason.AbsolutePath), unsafe[0].reasons)
    }

    @Test
    fun `盘符开头路径被拦截`() {
        // 红点：盘符正则未命中 DriveLetter，原因列表断言会红。
        val result = ArchiveImportSelector.select(listOf(entry("C:/Users/book.epub")))
        val unsafe = (result as ContainsUnsafe).unsafe
        assertEquals(1, unsafe.size)
        assertEquals("C:/Users/book.epub", unsafe[0].name)
        assertEquals(listOf(UnsafeReason.DriveLetter), unsafe[0].reasons)
    }

    @Test
    fun `含点号穿越段被拦截`() {
        // 红点：`..` 段未被识别，unsafe 为空或原因断言会红。
        val result = ArchiveImportSelector.select(listOf(entry("foo/../bar/book.txt")))
        val unsafe = (result as ContainsUnsafe).unsafe
        assertEquals(1, unsafe.size)
        assertEquals("foo/../bar/book.txt", unsafe[0].name)
        assertEquals(listOf(UnsafeReason.DotDotSegment), unsafe[0].reasons)
    }

    @Test
    fun `深度超过八层目录被拦截`() {
        // 红点：深度计数算错，9 层条目漏判 TooDeep，断言会红。
        val deep = "a/b/c/d/e/f/g/h/i/book.txt"
        val shallow = "a/b/c/d/e/f/g/h/book.txt"
        val result = ArchiveImportSelector.select(listOf(entry(deep), entry(shallow)))
        val unsafe = (result as ContainsUnsafe).unsafe
        assertEquals(1, unsafe.size)
        assertEquals(deep, unsafe[0].name)
        assertEquals(listOf(UnsafeReason.TooDeep), unsafe[0].reasons)
        assertEquals(1, (result as ContainsUnsafe).books.size)
        assertEquals(shallow, (result as ContainsUnsafe).books[0].name)
    }

    @Test
    fun `高压缩比且超六十四兆条目判疑似炸弹`() {
        // 红点：炸弹比值 / 体积下限任一口径放宽，该条目漏拦，unsafe 断言会红。
        val bomb = entry(
            name = "bomb.epub",
            uncompressed = 200L * 1024L * 1024L,
            compressed = 1L * 1024L * 1024L,
        )
        val result = ArchiveImportSelector.select(listOf(bomb))
        val unsafe = (result as ContainsUnsafe).unsafe
        assertEquals(1, unsafe.size)
        assertEquals("bomb.epub", unsafe[0].name)
        assertEquals(listOf(UnsafeReason.SuspectedBomb), unsafe[0].reasons)
    }

    @Test
    fun `高压缩比但不足六十四兆不判炸弹`() {
        // 红点：炸弹体积下限被错误取消，小体积高比条目被误拦，books 断言会红。
        val small = entry(
            name = "small.txt",
            uncompressed = 32L * 1024L * 1024L,
            compressed = 100L,
        )
        val result = ArchiveImportSelector.select(listOf(small))
        val imported = result as Importable
        assertEquals(1, imported.books.size)
        assertEquals("small.txt", imported.books[0].name)
        assertEquals(0, imported.summary.unsafe)
    }

    @Test
    fun `同名忽略大小写保留解压后最大者`() {
        // 红点：取舍选错赢家（保小不保大 / 大小写未归一），赢家书名断言会红。
        val result = ArchiveImportSelector.select(
            listOf(
                entry("A/book.TXT", uncompressed = 200L),
                entry("B/book.txt", uncompressed = 500L),
            ),
        )
        val imported = result as Importable
        assertEquals(1, imported.books.size)
        assertEquals("B/book.txt", imported.books[0].name)
        assertEquals(1, imported.summary.superseded)
    }

    @Test
    fun `同名被顶条目记录赢家原名`() {
        // 红点：被顶列表缺条目或 keptName 指向错误，断言会红。
        val result = ArchiveImportSelector.select(
            listOf(
                entry("A/novel.epub", uncompressed = 80L),
                entry("B/novel.EPUB", uncompressed = 300L),
            ),
        )
        val imported = result as Importable
        assertEquals(1, imported.superseded.size)
        val loser = imported.superseded[0]
        assertEquals("A/novel.epub", loser.name)
        assertEquals("B/novel.EPUB", loser.keptName)
        assertEquals(80L, loser.uncompressedSize)
    }

    @Test
    fun `空包返回空包态`() {
        // 红点：空清单落到其他分支或返回空 books 的普通态，类型断言会红。
        val result = ArchiveImportSelector.select(emptyList())
        assertEquals(EmptyPackage, result)
    }

    @Test
    fun `条目超五万整包拒绝`() {
        // 红点：上限口径放宽，超量条目被展开分类，状态类型 / 计数断言会红。
        val over = List(ArchiveImportSelector.MAX_ENTRY_COUNT + 1) { entry("书$it.txt") }
        val result = ArchiveImportSelector.select(over)
        val rejected = result as OverflowRejected
        assertEquals(ArchiveImportSelector.MAX_ENTRY_COUNT + 1, rejected.entryCount)
    }

    @Test
    fun `含不安全条目仍返回安全子集`() {
        // 红点：不安全条目连坐删掉安全子集，books 为空或书名断言会红。
        val result = ArchiveImportSelector.select(
            listOf(
                entry("/unsafe/leak.pdf"),
                entry("safe/book.txt"),
                entry("../../escape.epub"),
            ),
        )
        val mixed = result as ContainsUnsafe
        assertEquals(1, mixed.books.size)
        assertEquals("safe/book.txt", mixed.books[0].name)
        assertEquals(2, mixed.unsafe.size)
        assertEquals("/unsafe/leak.pdf", mixed.unsafe[0].name)
        assertEquals("../../escape.epub", mixed.unsafe[1].name)
    }

    @Test
    fun `全为不支持类型返回无可导入态`() {
        // 红点：无可导入落到普通 Importable 空 books，状态类型断言会红。
        val result = ArchiveImportSelector.select(
            listOf(entry("笔记.md"), entry("数据.csv"), entry("图片.png")),
        )
        val none = result as NoImportable
        assertEquals(3, none.summary.unsupported)
        assertEquals("笔记.md", none.unsupportedNames[0])
        assertEquals("数据.csv", none.unsupportedNames[1])
        assertEquals("图片.png", none.unsupportedNames[2])
    }

    @Test
    fun `书名为空进入名缺失态并单列占位`() {
        // 红点：空名条目被静默跳过或混入其他桶，missingNames / 计数断言会红。
        val result = ArchiveImportSelector.select(
            listOf(entry("   "), entry("正常书.txt")),
        )
        val missing = result as MissingName
        assertEquals(1, missing.missingNames.size)
        assertEquals("<空名条目#0>", missing.missingNames[0])
        assertEquals(1, missing.books.size)
        assertEquals("正常书.txt", missing.books[0].name)
        assertEquals(1, missing.summary.missingName)
    }

    @Test
    fun `输出顺序保持包内原始次序`() {
        // 红点：入选列表被按名 / 大小重排，次序断言会红。
        val result = ArchiveImportSelector.select(
            listOf(entry("丙.txt"), entry("甲.epub"), entry("乙.pdf")),
        )
        val imported = result as Importable
        assertEquals(listOf("丙.txt", "甲.epub", "乙.pdf"), imported.books.map { it.name })
    }

    @Test
    fun `同输入两次结论一致`() {
        // 红点：选择过程依赖随机 / 全局状态，两次结果不等，结构性相等断言会红。
        val inputs = listOf(
            entry("a/同名.txt", uncompressed = 100L),
            entry("b/同名.txt", uncompressed = 260L),
            entry("/abs/leak.txt"),
            entry("note.md"),
        )
        val first = ArchiveImportSelector.select(inputs)
        val second = ArchiveImportSelector.select(inputs)
        assertEquals(first, second)
        val imported = first as ContainsUnsafe
        assertEquals(listOf("b/同名.txt"), imported.books.map { it.name })
        assertEquals(listOf("a/同名.txt"), imported.superseded.map { it.name })
    }

    @Test
    fun `校验和透传入选书籍留痕`() {
        // 红点：校验和未透传，books 里 checksum 断言会红。
        val result = ArchiveImportSelector.select(
            listOf(entry("带校验.txt", checksum = "crc32-9f2c")),
        )
        val imported = result as Importable
        assertEquals("crc32-9f2c", imported.books[0].checksum)
    }

    @Test
    fun `空名与不安全并存时优先名缺失态`() {
        // 红点：状态优先级写反，名缺失 + 不安全组合被归到 ContainsUnsafe，类型断言会红。
        val result: SelectResult = ArchiveImportSelector.select(
            listOf(entry("   "), entry("/abs/x.txt"), entry("ok.txt")),
        )
        val missing = result as MissingName
        assertEquals(1, missing.missingNames.size)
        assertEquals(1, missing.unsafe.size)
        assertEquals(1, missing.books.size)
        assertEquals("ok.txt", missing.books[0].name)
    }
}
