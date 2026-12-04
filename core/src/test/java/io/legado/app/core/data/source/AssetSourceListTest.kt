package io.legado.app.core.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files

/**
 * [AssetSource.list] 列举能力单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖四类：前缀命中、无前缀落空、嵌套前缀逐层命中、空源 / 非法前缀返空不抛。
 * 每条用例标注「改坏哪条口径会让它红」；假源与 [FileAssetSource] 两条口径分别钉住。
 */
class AssetSourceListTest {

    /** 内存假源：按路径回字节，list 按前缀过滤键集合；不触平台类型。 */
    private class FakeAssetSource(
        private val assets: Map<String, ByteArray>,
    ) : AssetSource {

        override fun open(path: String) =
            assets[path]?.let { ByteArrayInputStream(it) }

        override fun exists(path: String) = assets.containsKey(path)

        override fun bytes(path: String) = assets[path]?.size?.toLong() ?: -1L

        override fun list(prefix: String): List<String> {
            val safe = prefix.trim().replace('\\', '/').removePrefix("/")
            if (safe.split("/").any { it == ".." }) return emptyList()
            return assets.keys.filter { safe.isEmpty() || it.startsWith(safe) }.sorted()
        }
    }

    @Test
    fun `list 命中指定前缀下两张注疏表`() {
        val source = FakeAssetSource(
            mapOf(
                "reading/notes/nt-a.tsv" to byteArrayOf(1),
                "reading/notes/nt-b.tsv" to byteArrayOf(2),
            )
        )
        // 改坏：前缀匹配写成相等比较 → 两条都漏掉会红。
        assertEquals(
            listOf("reading/notes/nt-a.tsv", "reading/notes/nt-b.tsv"),
            source.list("reading/notes"),
        )
    }

    @Test
    fun `list 无前缀命中返回空表`() {
        val source = FakeAssetSource(
            mapOf("reading/notes/nt-a.tsv" to byteArrayOf(1))
        )
        // 改坏：落空时误返全量 → 这里应空，会红。
        assertTrue(source.list("reading/other").isEmpty())
    }

    @Test
    fun `list 嵌套前缀逐层命中`() {
        val source = FakeAssetSource(
            mapOf("reading/notes/sub/nt-c.tsv" to byteArrayOf(3))
        )
        // 三层前缀都应能落到同一条；改坏：只匹配单层目录 → 深层前缀落空会红。
        assertEquals(listOf("reading/notes/sub/nt-c.tsv"), source.list("reading"))
        assertEquals(listOf("reading/notes/sub/nt-c.tsv"), source.list("reading/notes"))
        assertEquals(listOf("reading/notes/sub/nt-c.tsv"), source.list("reading/notes/sub"))
    }

    @Test
    fun `list 空源与非法前缀返回空表且不抛`() {
        val source = FakeAssetSource(emptyMap())
        // 空源列全部仍为空；非法目录穿越前缀不落根目录。
        assertTrue(source.list("").isEmpty())
        assertTrue(source.list("../etc").isEmpty())
        assertTrue(source.list("../").isEmpty())
    }

    @Test
    fun `FileAssetSource 列举递归收集子目录文件`() {
        val dir = Files.createTempDirectory("asset-list").toFile()
        try {
            val nested = File(dir, "reading/notes/nt-a.tsv")
            nested.parentFile?.mkdirs()
            Files.write(nested.toPath(), "样本".toByteArray(Charsets.UTF_8))
            val sibling = File(dir, "entity/place.tsv")
            sibling.parentFile?.mkdirs()
            Files.write(sibling.toPath(), "样例".toByteArray(Charsets.UTF_8))

            val source = FileAssetSource(dir)
            // 根前缀列全部；前缀只收其下分支。
            assertEquals(
                listOf("entity/place.tsv", "reading/notes/nt-a.tsv"),
                source.list(""),
            )
            assertEquals(listOf("reading/notes/nt-a.tsv"), source.list("reading"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
