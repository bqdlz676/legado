package io.legado.app.ui.map.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-237 [CosmosRegistryPort] 契约语义与 [InMemoryCosmosRegistryPort] 索引口径单测。
 *
 * 纯 JVM：未知 id 返回 `null`，不抛异常、不造占位条目。每条断言给具体期望值。
 */
class CosmosRegistryPortTest {

    private fun entry(id: String, title: String, era: String, summary: String) =
        CosmosEntry(id = id, title = title, era = era, summary = summary)

    private val catalog = InMemoryCosmosRegistryPort(
        listOf(
            entry("cosmos-yu", "盖天说", "上古", "天圆地方"),
            entry("cosmos-hun", "浑天说", "西汉", "浑天如鸡子"),
            entry("cosmos-xuan", "宣夜说", "东汉", "天了无质"),
        ),
    )

    @Test
    fun `byId resolves known entry with all fields preserved`() {
        val result = catalog.byId("cosmos-yu")
        requireNotNull(result)
        assertEquals("cosmos-yu", result.id)
        assertEquals("盖天说", result.title)
        assertEquals("上古", result.era)
        assertEquals("天圆地方", result.summary)
    }

    @Test
    fun `unknown id returns null`() {
        assertNull(catalog.byId("cosmos-nope"))
    }

    @Test
    fun `empty registry returns null for any id`() {
        val empty = InMemoryCosmosRegistryPort(emptyList())
        assertNull(empty.byId("cosmos-yu"))
    }

    @Test
    fun `blank id returns null`() {
        assertNull(catalog.byId(""))
    }

    @Test
    fun `whitespace padded id does not match`() {
        assertNull(catalog.byId(" cosmos-yu "))
    }

    @Test
    fun `unknown lookup does not throw`() {
        val outcome = runCatching { catalog.byId("cosmos-missing") }
        assertTrue(outcome.isSuccess)
        assertNull(outcome.getOrNull())
    }

    @Test
    fun `duplicate id keeps first entry`() {
        val doubled = InMemoryCosmosRegistryPort(
            listOf(
                entry("dup", "甲", "初代", "首条登记"),
                entry("dup", "乙", "次代", "后条重复"),
            ),
        )
        val result = doubled.byId("dup")
        requireNotNull(result)
        assertEquals("甲", result.title)
        assertEquals("首条登记", result.summary)
    }

    @Test
    fun `lookup is case sensitive`() {
        assertNull(catalog.byId("COSMOS-YU"))
    }

    @Test
    fun `entry era reads back as registered`() {
        assertEquals("西汉", catalog.byId("cosmos-hun")?.era)
    }

    @Test
    fun `entry summary reads back as registered`() {
        assertEquals("天了无质", catalog.byId("cosmos-xuan")?.summary)
    }

    @Test
    fun `two known ids resolve independently`() {
        val hun = catalog.byId("cosmos-hun")
        val xuan = catalog.byId("cosmos-xuan")
        requireNotNull(hun)
        requireNotNull(xuan)
        assertEquals("浑天说", hun.title)
        assertEquals("宣夜说", xuan.title)
    }

    @Test
    fun `single entry registry misses other ids`() {
        val single = InMemoryCosmosRegistryPort(listOf(entry("only", "孤条", "上古", "独存")))
        requireNotNull(single.byId("only"))
        assertNull(single.byId("cosmos-hun"))
    }

    @Test
    fun `repeated lookup returns same instance`() {
        assertSame(catalog.byId("cosmos-yu"), catalog.byId("cosmos-yu"))
    }

    @Test
    fun `third entry resolves by its id`() {
        val result = catalog.byId("cosmos-xuan")
        requireNotNull(result)
        assertEquals("宣夜说", result.title)
        assertEquals("东汉", result.era)
    }

    @Test
    fun `empty registry blank id never throws`() {
        val empty = InMemoryCosmosRegistryPort(emptyList())
        val outcome = runCatching { empty.byId("   ") }
        assertTrue(outcome.isSuccess)
        assertNull(outcome.getOrNull())
    }
}
