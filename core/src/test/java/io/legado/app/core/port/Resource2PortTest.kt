package io.legado.app.core.port

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Resource2Port] 契约单测（纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住只读资源端口的失败口径与参数契约；不锁生产实现。
 * 断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class Resource2PortTest {

    /** 内存桩：路径 → 字节表，目录 → 条目名表；可注入读取失败。 */
    private class FakeResource2Port : Resource2Port {
        val files = LinkedHashMap<String, ByteArray>()
        val dirs = LinkedHashMap<String, List<String>>()
        var failReads = false
        var lastReadPath: String? = null
        var lastListDir: String? = null
        var lastExistsPath: String? = null

        override fun readBytes(path: String): ByteArray? {
            lastReadPath = path
            if (failReads) return null
            return files[path]?.copyOf()
        }

        override fun list(dir: String): List<String> {
            lastListDir = dir
            return dirs[dir].orEmpty()
        }

        override fun exists(path: String): Boolean {
            lastExistsPath = path
            return files.containsKey(path)
        }
    }

    // ---- 正常口径 ----

    @Test
    fun `readBytes returns stored bytes verbatim`() {
        val port = FakeResource2Port()
        port.files["font/title.ttf"] = byteArrayOf(1, 2, 3, 4)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), port.readBytes("font/title.ttf"))
    }

    @Test
    fun `readBytes copy does not leak internal array`() {
        val port = FakeResource2Port()
        port.files["dict/ci.json"] = byteArrayOf(9, 8, 7)
        val out = port.readBytes("dict/ci.json")
        requireNotNull(out)
        out[0] = 0
        assertArrayEquals(byteArrayOf(9, 8, 7), port.files["dict/ci.json"])
    }

    @Test
    fun `list returns direct entry names under directory`() {
        val port = FakeResource2Port()
        port.dirs["map"] = listOf("stars.csv", "events.csv")
        assertEquals(listOf("stars.csv", "events.csv"), port.list("map"))
    }

    @Test
    fun `exists true for stored path`() {
        val port = FakeResource2Port()
        port.files["help/readme.md"] = byteArrayOf(5)
        assertTrue(port.exists("help/readme.md"))
    }

    @Test
    fun `list empty directory yields empty list`() {
        val port = FakeResource2Port()
        port.dirs["empty"] = emptyList()
        assertTrue(port.list("empty").isEmpty())
    }

    // ---- 边界口径 ----

    @Test
    fun `readBytes missing path returns null without throw`() {
        val port = FakeResource2Port()
        assertNull(port.readBytes("nope/missing.bin"))
    }

    @Test
    fun `list missing directory yields empty list`() {
        val port = FakeResource2Port()
        assertTrue(port.list("nope/dir").isEmpty())
    }

    @Test
    fun `exists missing path returns false`() {
        val port = FakeResource2Port()
        assertFalse(port.exists("nope/missing.bin"))
    }

    @Test
    fun `readBytes injected failure returns null`() {
        val port = FakeResource2Port()
        port.failReads = true
        assertNull(port.readBytes("any/path"))
    }

    @Test
    fun `readBytes blank path returns null`() {
        val port = FakeResource2Port()
        assertNull(port.readBytes(""))
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `readBytes takes a single relative path argument`() {
        val port = FakeResource2Port()
        port.files["a/b.txt"] = byteArrayOf(1)
        port.readBytes("a/b.txt")
        // 参数顺序契约：唯一入参即资源相对路径，不带目录句柄 / 页码等平台形参
        assertEquals("a/b.txt", port.lastReadPath)
    }

    @Test
    fun `list argument identifies the directory to enumerate`() {
        val port = FakeResource2Port()
        port.list("books")
        assertEquals("books", port.lastListDir)
    }

    @Test
    fun `exists argument matches the probed path`() {
        val port = FakeResource2Port()
        port.exists("cfg/app.ini")
        assertEquals("cfg/app.ini", port.lastExistsPath)
    }

    @Test
    fun `listed entries are names not full resource paths`() {
        val port = FakeResource2Port()
        port.dirs["astro"] = listOf("star_names.csv")
        val entry = port.list("astro").first()
        assertFalse(entry.contains("/"))
    }

    @Test
    fun `readBytes result carries byte content not a page index`() {
        val port = FakeResource2Port()
        port.files["raw/blob"] = byteArrayOf(0xAB.toByte())
        val bytes = port.readBytes("raw/blob")
        requireNotNull(bytes)
        assertEquals(1, bytes.size)
        // 返回口径是字节序列，而非页码 / 字符偏移之类的标量
        assertEquals(0xAB.toByte(), bytes[0])
    }
}
