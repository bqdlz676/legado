package io.legado.app.core.port

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [DictLoadPort] 契约单测（纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住字典装载端口的开门态与字节 / 命名口径；不锁生产实现。
 * 断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class DictLoadPortTest {

    /** 内存桩：登记表 + 开门调用记录；不接触 assets / 文件句柄。 */
    private class FakeDictPort : DictLoadPort {
        val registry = LinkedHashMap<String, ByteArray>()
        val opens = mutableListOf<String>()

        override fun openCompact(name: String): SeekableSource? {
            opens += name
            val bytes = registry[name] ?: return null
            return object : SeekableSource {
                override val name: String = name
                override fun size(): Long = bytes.size.toLong()
                override fun readAll(): ByteArray = bytes.copyOf()
            }
        }
    }

    // ---- 正常口径 ----

    @Test
    fun `openCompact registered name returns source`() {
        val port = FakeDictPort()
        port.registry["zh_ci.bin"] = byteArrayOf(1, 2, 3)
        assertNotNull(port.openCompact("zh_ci.bin"))
    }

    @Test
    fun `source name echoes requested name`() {
        val port = FakeDictPort()
        port.registry["zh_ci.bin"] = byteArrayOf(7)
        assertEquals("zh_ci.bin", port.openCompact("zh_ci.bin")!!.name)
    }

    @Test
    fun `readAll returns registered bytes`() {
        val port = FakeDictPort()
        val bytes = byteArrayOf(9, 8, 7, 6)
        port.registry["char_dict.txt"] = bytes
        assertArrayEquals(bytes, port.openCompact("char_dict.txt")!!.readAll())
    }

    @Test
    fun `size equals registered byte length`() {
        val port = FakeDictPort()
        port.registry["ci_pinyin.bin"] = byteArrayOf(1, 2, 3, 4, 5)
        assertEquals(5L, port.openCompact("ci_pinyin.bin")!!.size())
    }

    @Test
    fun `repeated open returns source deterministically`() {
        val port = FakeDictPort()
        port.registry["allusion.txt"] = byteArrayOf(3, 1)
        val first = port.openCompact("allusion.txt")
        val second = port.openCompact("allusion.txt")
        assertNotNull(first)
        assertNotNull(second)
        assertArrayEquals(first!!.readAll(), second!!.readAll())
    }

    // ---- 边界口径 ----

    @Test
    fun `unknown name returns null`() {
        val port = FakeDictPort()
        assertNull(port.openCompact("ghost.bin"))
    }

    @Test
    fun `blank name returns null`() {
        val port = FakeDictPort()
        assertNull(port.openCompact("   "))
    }

    @Test
    fun `missing name does not throw`() {
        val port = FakeDictPort()
        var threw = false
        try {
            port.openCompact("never-registered")
        } catch (e: Throwable) {
            threw = true
        }
        assertFalse(threw)
    }

    @Test
    fun `duplicate registration overwrites earlier bytes`() {
        val port = FakeDictPort()
        port.registry["a.bin"] = byteArrayOf(1, 1)
        port.registry["a.bin"] = byteArrayOf(2, 2, 2)
        assertArrayEquals(byteArrayOf(2, 2, 2), port.openCompact("a.bin")!!.readAll())
    }

    @Test
    fun `empty bytes source reads back empty array`() {
        val port = FakeDictPort()
        port.registry["empty.bin"] = ByteArray(0)
        val source = port.openCompact("empty.bin")!!
        assertEquals(0L, source.size())
        assertArrayEquals(ByteArray(0), source.readAll())
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `openCompact takes only the name argument`() {
        val port = FakeDictPort()
        port.registry["zh_ci.bin"] = byteArrayOf(4)
        port.openCompact("zh_ci.bin")
        // 契约：入参只有字典名，不带目录 / 大小 / 标志位。
        assertEquals(1, port.opens.size)
        assertEquals("zh_ci.bin", port.opens.first())
    }

    @Test
    fun `name is preserved case sensitive`() {
        val port = FakeDictPort()
        port.registry["Zh_Ci.Bin"] = byteArrayOf(5)
        assertNotNull(port.openCompact("Zh_Ci.Bin"))
        assertNull(port.openCompact("zh_ci.bin"))
    }

    @Test
    fun `size reports byte count not entry count`() {
        val port = FakeDictPort()
        // 3 字节登记内容，不得按条目条数 1 上报。
        port.registry["dict.bin"] = byteArrayOf(0x10, 0x20, 0x30)
        assertEquals(3L, port.openCompact("dict.bin")!!.size())
    }

    @Test
    fun `source readAll yields raw byte array`() {
        val port = FakeDictPort()
        port.registry["dict.bin"] = byteArrayOf(1, 2)
        val read = port.openCompact("dict.bin")!!.readAll()
        assertTrue(read is ByteArray)
        assertEquals(2, read.size)
    }

    @Test
    fun `unreadable registry yields null not partial handle`() {
        val port = FakeDictPort()
        val source = port.openCompact("broken.bin")
        // 契约：开门失败返回 null，不返半个可用句柄。
        assertNull(source)
    }
}
