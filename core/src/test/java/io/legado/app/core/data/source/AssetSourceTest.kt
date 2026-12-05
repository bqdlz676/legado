package io.legado.app.core.data.source

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * [AssetSource] 两实现单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：MapAssetSource lambda 注入的在场判定 / 字节数 / 读流；FileAssetSource 在场文件
 * 字节数一致、目录穿越拦截；缺件一律 null / -1，不抛穿透。每条用例标注「改坏哪条口径会让它红」。
 */
class AssetSourceTest {

    /** Map 供给：只认一条路径，其余返 null。 */
    private fun mapSource() = MapAssetSource { path ->
        if (path == "entity/measure.tsv") "度量衡样本".toByteArray(Charsets.UTF_8) else null
    }

    @Test
    fun `MapAssetSource 在场文件 打开流与字节数一致`() {
        val source = mapSource()
        assertTrue("在场文件应 exists", source.exists("entity/measure.tsv"))
        assertEquals("字节数应等于数组长度", 15L, source.bytes("entity/measure.tsv"))
        val stream = source.open("entity/measure.tsv")
        assertEquals("流内容长度应等于数组长度", 15, stream?.readBytes()?.size)
        stream?.close()
    }

    @Test
    fun `MapAssetSource 缺件 返回null与负一`() {
        val source = MapAssetSource { null }
        assertFalse("缺件不应 exists", source.exists("nope.txt"))
        assertEquals("缺件字节数应为 -1", -1L, source.bytes("nope.txt"))
        assertNull("缺件流应为 null", source.open("nope.txt"))
    }

    @Test
    fun `FileAssetSource 在场文件 字节数与读流一致`() {
        val dir = Files.createTempDirectory("asset-src").toFile()
        try {
            val child = File(dir, "calendar/ganzhi_years.tsv")
            child.parentFile?.mkdirs()
            Files.write(child.toPath(), "年柱样本".toByteArray(Charsets.UTF_8))
            val source = FileAssetSource(dir)
            assertTrue("在场文件应 exists", source.exists("calendar/ganzhi_years.tsv"))
            assertEquals("字节数应等于文件长度", child.length(), source.bytes("calendar/ganzhi_years.tsv"))
            val stream = source.open("calendar/ganzhi_years.tsv")
            assertEquals("流内容长度应等于文件长度", child.length(), stream?.readBytes()?.size?.toLong())
            stream?.close()
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `FileAssetSource 目录穿越 拦截返回null`() {
        val dir = Files.createTempDirectory("asset-src").toFile()
        try {
            val source = FileAssetSource(dir)
            assertFalse("穿越路径不应 exists", source.exists("../escape.txt"))
            assertEquals("穿越路径字节数应为 -1", -1L, source.bytes("../escape.txt"))
            assertNull("穿越路径流应为 null", source.open("../escape.txt"))
        } finally {
            dir.deleteRecursively()
        }
    }
}
