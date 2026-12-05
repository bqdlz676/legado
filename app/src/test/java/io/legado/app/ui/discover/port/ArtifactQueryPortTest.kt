package io.legado.app.ui.discover.port

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-129 [ArtifactQueryPort] 单测：id / 正名回查、未知 null / 空表兜底、同名多条与顺序口径。
 */
class ArtifactQueryPortTest {

    private val entries = listOf(
        ArtifactEntry(id = "a-001", name = "青铜鼎", kind = "器物"),
        ArtifactEntry(id = "a-002", name = "龙泉剑", kind = "器物"),
        ArtifactEntry(id = "a-003", name = "龙泉剑", kind = "器物"),
        ArtifactEntry(id = "p-010", name = "李白", kind = "人物"),
        ArtifactEntry(id = "j-020", name = "Jade", kind = "玉石"),
    )

    private val port: ArtifactQueryPort = InMemoryArtifactQueryPort(entries)

    @Test
    fun `byId 命中回传条目三元组`() {
        val entry = port.byId("a-001")
        assertEquals("a-001", entry?.id)
        assertEquals("青铜鼎", entry?.name)
        assertEquals("器物", entry?.kind)
    }

    @Test
    fun `byId 未登记返回 null`() {
        assertNull(port.byId("nope-999"))
    }

    @Test
    fun `byId 空串返回 null 不抛穿透`() {
        assertNull(port.byId(""))
    }

    @Test
    fun `byName 单名命中单元素表`() {
        val hits = port.byName("李白")
        assertEquals(1, hits.size)
        assertEquals("p-010", hits.first().id)
    }

    @Test
    fun `byName 同名多条全部回传`() {
        val hits = port.byName("龙泉剑")
        assertEquals(2, hits.size)
        assertEquals(listOf("a-002", "a-003"), hits.map { it.id })
    }

    @Test
    fun `byName 未命中返回空表`() {
        assertTrue(port.byName("不存在的器物").isEmpty())
    }

    @Test
    fun `byName 空串返回空表`() {
        assertTrue(port.byName("").isEmpty())
    }

    @Test
    fun `byName 区分大小写 不做放宽匹配`() {
        assertTrue(port.byName("jade").isEmpty())
        assertEquals(1, port.byName("Jade").size)
    }

    @Test
    fun `byId 命中互不串扰`() {
        val sword = port.byId("a-002")
        val poet = port.byId("p-010")
        assertEquals("龙泉剑", sword?.name)
        assertEquals("器物", sword?.kind)
        assertEquals("李白", poet?.name)
        assertEquals("人物", poet?.kind)
        assertNotEquals(sword?.id, poet?.id)
    }

    @Test
    fun `同名两条类别字段均可回读`() {
        val hits = port.byName("龙泉剑")
        hits.forEach { assertEquals("器物", it.kind) }
    }

    @Test
    fun `空表端口 byId 返回 null byName 返回空表`() {
        val emptyPort = InMemoryArtifactQueryPort(emptyList())
        assertNull(emptyPort.byId("a-001"))
        assertTrue(emptyPort.byName("青铜鼎").isEmpty())
    }

    @Test
    fun `人物类别字段回读`() {
        assertEquals("人物", port.byId("p-010")?.kind)
    }

    @Test
    fun `重复查询结果一致 不写回入库快照`() {
        val first = port.byName("龙泉剑")
        val second = port.byName("龙泉剑")
        assertEquals(first.map { it.id }, second.map { it.id })
        assertEquals(2, port.byName("龙泉剑").size)
    }

    @Test
    fun `数据类同字段相等 异字段不等`() {
        assertEquals(
            ArtifactEntry("a-001", "青铜鼎", "器物"),
            ArtifactEntry("a-001", "青铜鼎", "器物"),
        )
        assertNotEquals(
            ArtifactEntry("a-001", "青铜鼎", "器物"),
            ArtifactEntry("a-001", "青铜鼎", "玉石"),
        )
    }

    @Test
    fun `同名条目按注入顺序回传`() {
        val hits = port.byName("龙泉剑")
        assertEquals("a-002", hits[0].id)
        assertEquals("a-003", hits[1].id)
    }
}
