// 分组验收：空组丢弃、排序降序与同数字典序、双上限不裁；仅用 JUnit
package io.legado.app.core.hitsegment

import io.legado.app.core.hitsegment.context.ContextWindow
import io.legado.app.core.hitsegment.find.HitRange
import io.legado.app.core.hitsegment.list.GroupBuilder
import io.legado.app.core.hitsegment.list.GroupQuota
import io.legado.app.core.hitsegment.list.GroupSorter
import io.legado.app.core.hitsegment.list.HitGroup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GroupSorterTest {

    private fun w() = ContextWindow(HitRange(0, 1), "", "x", "")
    private fun group(title: String, n: Int) = HitGroup(title, List(n) { w() })

    @Test fun `空命中章节被丢弃`() {
        val pairs = listOf("A" to listOf(w()), "B" to emptyList(), "C" to listOf(w()))
        val g = GroupBuilder.group(pairs)
        assertEquals(2, g.size)
        assertEquals("A", g[0].chapterTitle)
    }

    @Test fun `组装保持传入顺序`() {
        val pairs = listOf("Z" to listOf(w()), "A" to listOf(w()))
        val g = GroupBuilder.group(pairs)
        assertEquals("Z", g[0].chapterTitle)
        assertEquals("A", g[1].chapterTitle)
    }

    @Test fun `按命中数降序`() {
        val s = GroupSorter.sort(listOf(group("low", 1), group("high", 3), group("mid", 2)))
        assertEquals("high", s[0].chapterTitle)
        assertEquals(3, s[0].hits.size)
    }

    @Test fun `同数按标题字典序`() {
        val s = GroupSorter.sort(listOf(group("b", 2), group("a", 2), group("c", 2)))
        assertEquals("a", s[0].chapterTitle)
        assertEquals("c", s[2].chapterTitle)
    }

    @Test fun `同数标题次序确定`() {
        val s = GroupSorter.sort(listOf(group("a2", 1), group("a1", 1)))
        assertEquals("a1", s[0].chapterTitle)
    }

    @Test fun `双上限 0 不裁不丢内容`() {
        val g = listOf(group("a", 3), group("b", 4))
        val q = GroupQuota.limit(g, 0, 0)
        assertEquals(2, q.size)
        assertEquals(3, q[0].hits.size)
        assertEquals(4, q[1].hits.size)
    }

    @Test fun `maxGroups 截断组数`() {
        val g = listOf(group("a", 2), group("b", 2), group("c", 2))
        assertEquals(2, GroupQuota.limit(g, 2, 0).size)
    }

    @Test fun `maxHitsPerGroup 截断每组命中`() {
        val g = listOf(group("a", 5))
        assertEquals(2, GroupQuota.limit(g, 0, 2)[0].hits.size)
    }

    @Test fun `裁剪保持组内顺序`() {
        val g = listOf(group("a", 4))
        val q = GroupQuota.limit(g, 1, 3)
        assertEquals(1, q.size)
        assertEquals(3, q[0].hits.size)
    }

    @Test fun `空输入排序返回空`() {
        assertTrue(GroupSorter.sort(emptyList()).isEmpty())
    }

    @Test fun `空输入配额原样返回`() {
        assertTrue(GroupQuota.limit(emptyList(), 5, 5).isEmpty())
    }

    @Test fun `分组标题与命中保留`() {
        val g = GroupBuilder.group(listOf("章一" to listOf(w(), w())))
        assertEquals("章一", g[0].chapterTitle)
        assertEquals(2, g[0].hits.size)
    }
}
