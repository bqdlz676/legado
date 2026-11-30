package io.legado.app.core.provider

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * [EntityProvider] 契约语义单测（纯 JVM，零 Android / ui 依赖）。
 *
 * [NoopEntityProvider] 是生产内自带的占位实现，直接测其「永远返回 null」口径；
 * [InMemoryProvider] 是接契约的测试缝 Fake，不是生产件。每条断言上方回源
 * EntityProvider.kt 的真实文件:行号。
 */
class EntityProviderTest {

    /** 测试缝 Fake：内存登记一份条目表，未登记名按留空态返回 null。 */
    private class InMemoryProvider(private val entries: Map<String, EntityContent>) : EntityProvider {
        override fun query(name: String): EntityContent? = entries[name]
    }

    @Test
    fun `unknown name returns null as the empty state`() {
        // 依据：EntityProvider.kt:11 ——「按名称查询名物条目；查不到返回 null（留空态）」
        val provider: EntityProvider = InMemoryProvider(emptyMap())
        assertNull(provider.query("大观园"))
    }

    @Test
    fun `registered name returns the content with fields preserved`() {
        // 依据：EntityProvider.kt:11 ——「按名称查询名物条目」；EntityProvider.kt:16 —— DTO 含 name/summary
        val content = EntityContent(name = "大观园", summary = "贾府省亲别墅")
        val provider: EntityProvider = InMemoryProvider(mapOf("大观园" to content))
        val hit = provider.query("大观园")
        assertEquals(content, hit)
        assertEquals("大观园", hit?.name)
        assertEquals("贾府省亲别墅", hit?.summary)
        assertSame(content, hit)
    }

    @Test
    fun `noop provider always returns null including blank name`() {
        // 依据：EntityProvider.kt:18 ——「Noop 实现：永远返回 null，供装配缺失时占位」；
        // EntityProvider.kt:20 —— `override fun query(name: String): EntityContent? = null`
        val noop: EntityProvider = NoopEntityProvider()
        assertNull(noop.query("大观园"))
        assertNull(noop.query(""))
    }

    @Test
    fun `entity content is a plain data holder carrying both fields`() {
        // 依据：EntityProvider.kt:15 ——「名物条目 DTO：纯数据，不携带任何平台类型」；
        // EntityProvider.kt:16 —— `data class EntityContent(val name: String, val summary: String)`
        val first = EntityContent(name = "怡红院", summary = "宝玉居所")
        val second = EntityContent(name = "怡红院", summary = "宝玉居所")
        assertEquals(first, second)
        assertEquals("怡红院", first.name)
        assertEquals("宝玉居所", first.summary)
    }

    @Test
    fun `provider is swappable through the interface`() {
        // 依据：EntityProvider.kt:4 ——「可多实现、可留空」
        val provider: EntityProvider = InMemoryProvider(
            mapOf("潇湘馆" to EntityContent("潇湘馆", "黛玉居所")),
        )
        assertEquals("潇湘馆", provider.query("潇湘馆")?.name)
    }
}
