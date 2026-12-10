package io.legado.app.core.data.source

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.nio.file.Files

/**
 * [AssetSource] 接缝能力单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：精确路径在场判定 / 字节数 / 读流；缺件返 null / -1 不抛；目录穿越前缀不落根目录。
 * 每条用例标注「改坏哪条口径会让它红」；假源与 [FileAssetSource] 两条口径分别钉住。
 */
class AssetSourceListTest {

    /** 内存假源：按路径回字节，不触平台类型。 */
    private class FakeAssetSource(
        private val assets: Map<String, ByteArray>,
    ) : AssetSource {

        override fun open(path: String) =
            assets[path]?.let { ByteArrayInputStream(it) }

        override fun exists(path: String) = assets.containsKey(path)

        override fun bytes(path: String) = assets[path]?.size?.toLong() ?: -1L
    }

    @Test
    fun `在场文件 在场判定 字节数与读流一致`() {
        val source = FakeAssetSource(
            mapOf("reading/notes/nt-a.tsv" to byteArrayOf(1, 2, 3))
        )
        // 改坏：在场判定读成空表键集合 → 在场文件漏掉会红。
        assertTrue(source.exists("reading/notes/nt-a.tsv"))
        assertEquals(3L, source.bytes("reading/notes/nt-a.tsv"))
        val stream = source.open("reading/notes/nt-a.tsv")
        assertArrayEquals(byteArrayOf(1, 2, 3), stream?.readBytes())
        stream?.close()
    }

    @Test
    fun `缺件 返回不在场 负一字节数 空流`() {
        val source = FakeAssetSource(mapOf("reading/notes/nt-a.tsv" to byteArrayOf(1)))
        assertFalse(source.exists("reading/notes/nt-b.tsv"))
        assertEquals(-1L, source.bytes("reading/notes/nt-b.tsv"))
        assertNull(source.open("reading/notes/nt-b.tsv"))
    }

    @Test
    fun `空源 任何路径均不在场且不抛`() {
        val source = FakeAssetSource(emptyMap())
        assertFalse(source.exists("reading/notes/nt-a.tsv"))
        assertEquals(-1L, source.bytes("reading/notes/nt-a.tsv"))
        assertNull(source.open("reading/notes/nt-a.tsv"))
    }

    @Test
    fun `FileAssetSource 在场文件 字节数与读流一致`() {
        val dir = Files.createTempDirectory("asset-list").toFile()
        try {
            val nested = File(dir, "reading/notes/nt-a.tsv")
            nested.parentFile?.mkdirs()
            Files.write(nested.toPath(), "样本".toByteArray(Charsets.UTF_8))
            val source = FileAssetSource(dir)
            assertTrue(source.exists("reading/notes/nt-a.tsv"))
            assertEquals(nested.length(), source.bytes("reading/notes/nt-a.tsv"))
            val stream = source.open("reading/notes/nt-a.tsv")
            assertEquals(nested.length(), stream?.readBytes()?.size?.toLong())
            stream?.close()
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `FileAssetSource 目录穿越 拦截返回缺件`() {
        val dir = Files.createTempDirectory("asset-list").toFile()
        try {
            val source = FileAssetSource(dir)
            assertFalse(source.exists("../escape.txt"))
            assertEquals(-1L, source.bytes("../escape.txt"))
            assertNull(source.open("../escape.txt"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
