package io.legado.app.ui2.sourcepage

import io.legado.app.ui2.sourcepage.state.SourceFilterMode
import io.legado.app.ui2.sourcepage.state.SourceItemUi
import io.legado.app.ui2.sourcepage.state.UNGROUPED
import io.legado.app.ui2.sourcepage.state.apply
import io.legado.app.ui2.sourcepage.state.groupBy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** 筛选三档与分组归并口径；纯 JVM 单测，不改原列表。 */
class SourceFilterTest {

    private fun source(id: String, enabled: Boolean, group: String = "网文") =
        SourceItemUi(id = id, name = "源$id", url = "https://e.com", group = group, enabled = enabled, lastCheckMs = 0L)

    private fun mixed(): List<SourceItemUi> = listOf(
        source("a", enabled = true, group = "武侠"),
        source("b", enabled = false, group = "网文"),
        source("c", enabled = true, group = "武侠"),
        source("d", enabled = false, group = "网文"),
    )

    @Test
    fun `all mode returns same instance`() {
        val list = mixed()
        assertSame(list, apply(list, SourceFilterMode.All))
    }

    @Test
    fun `enabled mode keeps active only`() {
        val result = apply(mixed(), SourceFilterMode.Enabled)
        assertEquals(2, result.size)
        assertTrue(result.all { it.enabled })
    }

    @Test
    fun `disabled mode keeps inactive only`() {
        val result = apply(mixed(), SourceFilterMode.Disabled)
        assertEquals(2, result.size)
        assertTrue(result.none { it.enabled })
    }

    @Test
    fun `empty list stays empty under all`() {
        assertEquals(emptyList<SourceItemUi>(), apply(emptyList(), SourceFilterMode.All))
    }

    @Test
    fun `empty list stays empty under enabled`() {
        assertEquals(emptyList<SourceItemUi>(), apply(emptyList(), SourceFilterMode.Enabled))
    }

    @Test
    fun `empty list stays empty under disabled`() {
        assertEquals(emptyList<SourceItemUi>(), apply(emptyList(), SourceFilterMode.Disabled))
    }

    @Test
    fun `groupBy empty map`() {
        assertEquals(emptyMap<String, List<SourceItemUi>>(), groupBy(emptyList()))
    }

    @Test
    fun `groupBy keys sorted ascending`() {
        val grouped = groupBy(mixed())
        assertEquals(listOf("网文", "武侠"), grouped.keys.toList())
    }

    @Test
    fun `blank group falls into ungrouped`() {
        val list = listOf(source("x", true, group = "   "))
        val grouped = groupBy(list)
        assertEquals(listOf(UNGROUPED), grouped.keys.toList())
    }

    @Test
    fun `groupBy preserves in group order`() {
        val grouped = groupBy(mixed())
        assertEquals(listOf("a", "c"), assertNotNull(grouped["武侠"]).map { it.id })
    }

    @Test
    fun `groupBy trims whitespace group name`() {
        val list = listOf(source("x", true, group = "  出版  "))
        assertEquals(listOf("出版"), groupBy(list).keys.toList())
    }

    @Test
    fun `filter does not mutate original`() {
        val original = mixed()
        apply(original, SourceFilterMode.Enabled)
        assertEquals(4, original.size)
        assertTrue(original.any { !it.enabled })
    }

    @Test
    fun `disabled filter mixed counts`() {
        val result = apply(mixed(), SourceFilterMode.Disabled)
        assertEquals(listOf("b", "d"), result.map { it.id })
    }

    @Test
    fun `all mode does not copy entries`() {
        val list = mixed()
        assertEquals(list, apply(list, SourceFilterMode.All))
    }
}
