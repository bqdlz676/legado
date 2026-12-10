package io.legado.app.assembly

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 入参构造口径测试（纯 JVM）。
 * 判据：空数据不产生 0 或负数规模；空白文本被清掉；越界序号被夹住。
 */
class HostInputsTest {

    @Test
    fun `空书架给空文本且规模为一`() {
        val seeds = HostInputs.shelf(emptyList())
        assertEquals("", seeds.text)
        assertEquals(1, seeds.count)
    }

    @Test
    fun `书架过滤空白标题后计数`() {
        val seeds = HostInputs.shelf(listOf("  三体 ", "", "  "))
        assertEquals("三体", seeds.text)
        assertEquals(1, seeds.count)
        assertEquals(1.0, seeds.number, 0.0)
    }

    @Test
    fun `阅读负数序号夹到零`() {
        val seeds = HostInputs.reader(-3, -1)
        assertEquals("chapter-0", seeds.text)
        assertEquals(0.0, seeds.number, 0.0)
        assertEquals(1, seeds.count)
    }

    @Test
    fun `搜索空词与负命中不产生负规模`() {
        val seeds = HostInputs.search("   ", -5)
        assertEquals("", seeds.text)
        assertEquals(1, seeds.count)
    }

    @Test
    fun `笔记正文截断到六十四字`() {
        val seeds = HostInputs.note("字".repeat(200), 200)
        assertEquals(64, seeds.text.length)
        assertEquals(200, seeds.count)
    }
}
