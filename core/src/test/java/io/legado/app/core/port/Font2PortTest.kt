package io.legado.app.core.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [Font2Port] 契约单测（纯 JVM，零平台依赖）。
 *
 * 用测试内私有内存桩实现接口，钉住字体端口的句柄取出 / 回落兜底与命名口径；不锁生产实现。
 * 断言分组：正常 5 条 / 边界 5 条 / 单位与参数顺序 5 条。
 */
class Font2PortTest {

    /** 内存桩：登记表 + 加载调用记录；不接触 Typeface / 资产句柄。 */
    private class FakeFontPort : Font2Port {
        val registry = LinkedHashMap<String, FontHandle>()
        val loads = mutableListOf<String>()

        override fun load(name: String): FontHandle? {
            loads += name
            return registry[name]
        }

        override fun fallback(): FontHandle =
            FontHandle(FontFallbackChain.SYSTEM_FALLBACK)
    }

    // ---- 正常口径 ----

    @Test
    fun `load registered name returns handle`() {
        val port = FakeFontPort()
        port.registry["body-serif"] = FontHandle("body-serif")
        assertNotNull(port.load("body-serif"))
    }

    @Test
    fun `fallback returns non null handle`() {
        val port = FakeFontPort()
        assertNotNull(port.fallback())
    }

    @Test
    fun `fallback identity is system serif`() {
        val port = FakeFontPort()
        assertEquals(FontFallbackChain.SYSTEM_FALLBACK, port.fallback().identity)
    }

    @Test
    fun `repeated load returns same handle identity`() {
        val port = FakeFontPort()
        port.registry["mono"] = FontHandle("mono", tag = "number")
        assertEquals(port.load("mono")!!.identity, port.load("mono")!!.identity)
    }

    @Test
    fun `fallback works without any registered font`() {
        val port = FakeFontPort()
        val handle: FontHandle = port.fallback()
        assertNotNull(handle)
        assertEquals(FontFallbackChain.SYSTEM_FALLBACK, handle.identity)
    }

    // ---- 边界口径 ----

    @Test
    fun `unknown name load returns null`() {
        val port = FakeFontPort()
        assertNull(port.load("ghost-font"))
    }

    @Test
    fun `blank name returns null`() {
        val port = FakeFontPort()
        assertNull(port.load("  "))
    }

    @Test
    fun `load unknown does not throw`() {
        val port = FakeFontPort()
        var threw = false
        try {
            port.load("never-registered")
        } catch (e: Throwable) {
            threw = true
        }
        assertFalse(threw)
    }

    @Test
    fun `duplicate registration overwrites handle`() {
        val port = FakeFontPort()
        port.registry["title-serif"] = FontHandle("title-serif", tag = "v1")
        port.registry["title-serif"] = FontHandle("title-serif", tag = "v2")
        assertEquals("v2", port.load("title-serif")!!.tag)
    }

    @Test
    fun `fallback handle never null after empty registry`() {
        val port = FakeFontPort()
        assertTrue(port.registry.isEmpty())
        assertNotNull(port.fallback())
    }

    // ---- 单位与参数顺序 ----

    @Test
    fun `load takes only the name argument`() {
        val port = FakeFontPort()
        port.registry["label-sans"] = FontHandle("label-sans")
        port.load("label-sans")
        // 契约：入参只有字体标识，不带字重 / 样式 / 目录。
        assertEquals(1, port.loads.size)
        assertEquals("label-sans", port.loads.first())
    }

    @Test
    fun `fallback takes no arguments`() {
        val port = FakeFontPort()
        val handle = port.fallback()
        // 契约：回落不传入参；链序由端口内 FontFallbackChain 定义。
        assertNotNull(handle)
        assertTrue(handle is FontHandle)
    }

    @Test
    fun `load result is nullable while fallback is non nullable`() {
        val port = FakeFontPort()
        val missing: FontHandle? = port.load("missing")
        val fallback: FontHandle = port.fallback()
        assertNull(missing)
        assertNotNull(fallback)
    }

    @Test
    fun `handle identity is a stable string`() {
        val port = FakeFontPort()
        port.registry["number-tabular"] = FontHandle("number-tabular")
        val handle = port.load("number-tabular")!!
        assertTrue(handle.identity is String)
        assertEquals("number-tabular", handle.identity)
    }

    @Test
    fun `fallback chain tail is system fallback`() {
        assertEquals(FontFallbackChain.SYSTEM_FALLBACK, FontFallbackChain.ordered.last())
        assertTrue(FontFallbackChain.ordered.size >= 2)
    }
}
