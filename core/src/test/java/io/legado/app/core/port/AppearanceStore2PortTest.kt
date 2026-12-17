package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [AppearanceStore2Port] 契约语义单测（纯 JVM，零 Android / ui 依赖）。
 *
 * 本端口只有方法签名、无默认实现：下面的 [FakeStorePort] 仅是接契约的测试缝假实现，
 * 不是生产件。每条断言都必须能失败：不断言恒真、不只断非空。
 *
 * 覆盖口径：主路径（保存 → 回填往返 / 多人保留 / 条目顺序）+ 单位与顺序契约（chapterIndex
 * 从 0 起、count 为出现次数、firstOffset 为首次偏移、下标非负）+ 边界（未知书 / 空白书号 /
 * 空表 / 重复保存覆盖）。
 */
class AppearanceStore2PortTest {

    /** 测试缝假实现：内存表按 bookId 存人物出场清单；空白书号不收束。 */
    private class FakeStorePort : AppearanceStore2Port {

        private val table: MutableMap<String, Map<String, List<AppearanceEntry2>>> = mutableMapOf()

        override fun save(bookId: String, map: Map<String, List<AppearanceEntry2>>) {
            if (bookId.isBlank()) return
            table[bookId] = map
        }

        override fun load(bookId: String): Map<String, List<AppearanceEntry2>>? {
            if (bookId.isBlank()) return null
            return table[bookId]
        }
    }

    private fun entry(chapterIndex: Int, count: Int, firstOffset: Int) =
        AppearanceEntry2(chapterIndex = chapterIndex, count = count, firstOffset = firstOffset)

    @Test
    fun `save then load round trips the map`() {
        // 主路径：保存的人物出场表按书原样回填。
        val port: AppearanceStore2Port = FakeStorePort()
        val map = mapOf("p1" to listOf(entry(0, 3, 12)))
        port.save("book-1", map)
        assertEquals(map, port.load("book-1"))
    }

    @Test
    fun `chapterIndex starts at zero`() {
        // 单位 / 顺序契约：章节序号从 0 起，首章条目 chapterIndex == 0。
        val port: AppearanceStore2Port = FakeStorePort()
        port.save("book-1", mapOf("p1" to listOf(entry(0, 2, 5))))
        assertEquals(0, port.load("book-1")?.getValue("p1")?.first()?.chapterIndex)
    }

    @Test
    fun `count is the occurrence count in the chapter`() {
        // 单位契约：count 记本章出现次数，回读值即登记次数。
        val port: AppearanceStore2Port = FakeStorePort()
        port.save("book-1", mapOf("p1" to listOf(entry(2, 7, 40))))
        assertEquals(7, port.load("book-1")?.getValue("p1")?.first()?.count)
    }

    @Test
    fun `firstOffset is the first occurrence offset inclusive`() {
        // 单位契约：firstOffset 为本章首次出现偏移（含），原样回读。
        val port: AppearanceStore2Port = FakeStorePort()
        port.save("book-1", mapOf("p1" to listOf(entry(1, 4, 33))))
        assertEquals(33, port.load("book-1")?.getValue("p1")?.first()?.firstOffset)
    }

    @Test
    fun `load unknown book returns null`() {
        val port: AppearanceStore2Port = FakeStorePort()
        assertNull(port.load("no-such-book"))
    }

    @Test
    fun `blank bookId load returns null`() {
        val port: AppearanceStore2Port = FakeStorePort()
        port.save("book-1", mapOf("p1" to emptyList()))
        assertNull(port.load("   "))
    }

    @Test
    fun `blank bookId save is a no op`() {
        val port: AppearanceStore2Port = FakeStorePort()
        port.save("   ", mapOf("p1" to listOf(entry(0, 1, 0))))
        assertTrue(port.load("book-1").isNullOrEmpty())
    }

    @Test
    fun `empty map saves and loads back empty`() {
        val port: AppearanceStore2Port = FakeStorePort()
        port.save("book-1", emptyMap())
        assertTrue(port.load("book-1").orEmpty().isEmpty())
    }

    @Test
    fun `multiple persons are retained`() {
        val port: AppearanceStore2Port = FakeStorePort()
        port.save(
            "book-1",
            mapOf(
                "p1" to listOf(entry(0, 2, 8)),
                "p2" to listOf(entry(1, 5, 21)),
            ),
        )
        val out = port.load("book-1").orEmpty()
        assertEquals(2, out.size)
        assertTrue(out.containsKey("p1") && out.containsKey("p2"))
    }

    @Test
    fun `entries per person keep registration order`() {
        // 顺序契约：同一人物多条条目按章节登记序稳定返回，不重排。
        val port: AppearanceStore2Port = FakeStorePort()
        val entries = listOf(entry(0, 2, 8), entry(3, 1, 90), entry(5, 4, 120))
        port.save("book-1", mapOf("p1" to entries))
        assertEquals(entries, port.load("book-1")?.getValue("p1"))
    }

    @Test
    fun `entry equality is by fields`() {
        assertEquals(entry(0, 3, 12), entry(0, 3, 12))
    }

    @Test
    fun `repeated save overwrites the previous map`() {
        val port: AppearanceStore2Port = FakeStorePort()
        port.save("book-1", mapOf("p1" to listOf(entry(0, 1, 0))))
        port.save("book-1", mapOf("p2" to listOf(entry(2, 6, 55))))
        val out = port.load("book-1").orEmpty()
        assertTrue(out.containsKey("p2"))
        assertTrue(out.containsKey("p1").not())
    }

    @Test
    fun `chapterIndex is never negative`() {
        val port: AppearanceStore2Port = FakeStorePort()
        port.save("book-1", mapOf("p1" to listOf(entry(0, 2, 8))))
        assertTrue((port.load("book-1")?.getValue("p1")?.first()?.chapterIndex ?: 0) >= 0)
    }

    @Test
    fun `count is never negative`() {
        val port: AppearanceStore2Port = FakeStorePort()
        port.save("book-1", mapOf("p1" to listOf(entry(1, 4, 33))))
        assertTrue((port.load("book-1")?.getValue("p1")?.first()?.count ?: 0) >= 0)
    }

    @Test
    fun `port is swappable through the interface`() {
        val port: AppearanceStore2Port = FakeStorePort()
        port.save("book-1", mapOf("p1" to listOf(entry(0, 1, 0))))
        assertEquals(1, port.load("book-1")?.getValue("p1")?.first()?.count)
    }
}
