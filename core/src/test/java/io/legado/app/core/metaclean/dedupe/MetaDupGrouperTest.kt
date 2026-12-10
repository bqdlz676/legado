package io.legado.app.core.metaclean.dedupe

import io.legado.app.core.metaclean.field.MetaField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * dedupe 子包验收：稳定键、分组保序、合并策略、冲突阈值。
 */
class MetaDupGrouperTest {

    private fun row(key: String, value: String, origin: String = "src") =
        MetaField(key, value, origin)

    @Test
    fun `dup key is stable across whitespace differences`() {
        assertEquals(MetaDupKey.of("三体", "刘慈欣"), MetaDupKey.of("三体 ", "刘慈欣"))
    }

    @Test
    fun `dup key ignores punctuation`() {
        assertEquals(MetaDupKey.of("三体", "刘"), MetaDupKey.of("三、体", "刘"))
    }

    @Test
    fun `dup key lowercases case`() {
        assertEquals(MetaDupKey.of("title", "author"), MetaDupKey.of("TITLE", "Author"))
    }

    @Test
    fun `dup key keeps title author separator structure`() {
        assertTrue(MetaDupKey.of("书", "人").contains("|"))
    }

    @Test
    fun `group preserves insertion order of keys`() {
        val rows = listOf(row("b", "1"), row("a", "2"), row("b", "3"))
        val groups = MetaDupGrouper.group(rows)
        assertEquals(listOf("b", "a"), groups.keys.toList())
    }

    @Test
    fun `group merges alias rows under canonical key`() {
        val rows = listOf(row("作家", "甲"), row("author", "乙"))
        val groups = MetaDupGrouper.group(rows)
        assertEquals(1, groups.size)
        assertEquals(listOf("author"), groups.keys.toList())
    }

    @Test
    fun `group keeps rows in original order inside group`() {
        val rows = listOf(row("author", "甲"), row("author", "乙"))
        val values = MetaDupGrouper.group(rows)["author"]!!.map { it.rawValue }
        assertEquals(listOf("甲", "乙"), values)
    }

    @Test
    fun `prefer longer picks longest raw value`() {
        val c = listOf(row("author", "短"), row("author", "更长一点"))
        assertEquals("更长一点", MetaMergePolicy.pick(c, MergePolicy.PREFER_LONGER, 0L).rawValue)
    }

    @Test
    fun `prefer longer keeps first on tie`() {
        val c = listOf(row("author", "甲乙"), row("author", "丙丁"))
        assertEquals("甲乙", MetaMergePolicy.pick(c, MergePolicy.PREFER_LONGER, 0L).rawValue)
    }

    @Test
    fun `prefer newer picks last candidate`() {
        val c = listOf(row("author", "旧"), row("author", "新"))
        assertEquals("新", MetaMergePolicy.pick(c, MergePolicy.PREFER_NEWER, 0L).rawValue)
    }

    @Test
    fun `prefer source picks non empty origin`() {
        val c = listOf(row("author", "无来源", ""), row("author", "有来源", "siteA"))
        assertEquals("有来源", MetaMergePolicy.pick(c, MergePolicy.PREFER_SOURCE, 0L).rawValue)
    }

    @Test
    fun `prefer source falls back to first when all origin empty`() {
        val c = listOf(row("author", "首", ""), row("author", "次", ""))
        assertEquals("首", MetaMergePolicy.pick(c, MergePolicy.PREFER_SOURCE, 0L).rawValue)
    }

    @Test
    fun `pick throws on empty candidates`() {
        var caught: IllegalArgumentException? = null
        try {
            MetaMergePolicy.pick(emptyList(), MergePolicy.PREFER_LONGER, 0L)
        } catch (e: IllegalArgumentException) {
            caught = e
        }
        assertNotNull(caught)
    }

    @Test
    fun `collect keeps group with more than one distinct value`() {
        val groups = mapOf("author" to listOf(row("author", "甲"), row("author", "乙")))
        val conflicts = MetaConflictNote.collect(groups)
        assertEquals(1, conflicts.size)
        assertEquals(listOf("甲", "乙"), conflicts.first().values)
    }

    @Test
    fun `collect drops group with single distinct value`() {
        val groups = mapOf("author" to listOf(row("author", "甲"), row("author", "甲")))
        assertTrue(MetaConflictNote.collect(groups).isEmpty())
    }

    @Test
    fun `collect dedupes values preserving first seen order`() {
        val groups = mapOf("category" to listOf(row("category", "文"), row("category", "文"), row("category", "史")))
        val values = MetaConflictNote.collect(groups).first().values
        assertEquals(listOf("文", "史"), values)
    }
}
